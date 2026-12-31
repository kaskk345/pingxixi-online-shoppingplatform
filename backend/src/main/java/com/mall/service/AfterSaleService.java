package com.mall.service;

import com.mall.common.BizException;
import com.mall.dto.AfterSaleView;
import com.mall.entity.AfterSaleRequest;
import com.mall.entity.Order;
import com.mall.entity.OrderItem;
import com.mall.entity.enums.AfterSaleStatus;
import com.mall.entity.enums.AfterSaleType;
import com.mall.repository.AfterSaleRequestRepository;
import com.mall.repository.OrderItemRepository;
import com.mall.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 售后服务：
 * 1. 客户针对订单中的某一件商品提交售后申请单（类型、数量、标题、描述、图片）；
 * 2. 商家收到申请后在线上回复协商（可多次），状态进入「协商中」；
 * 3. 协商结果由商家登记：退货 / 退款（退款自动把支付单置为已退款）或驳回；
 * 4. 客户可查看进度，并在处理完成前撤销申请。
 */
@Service
@RequiredArgsConstructor
public class AfterSaleService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private static final List<AfterSaleStatus> OPEN_STATUS =
            List.of(AfterSaleStatus.PENDING, AfterSaleStatus.NEGOTIATING);

    private final AfterSaleRequestRepository afterSaleRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final PaymentService paymentService;

    // ===== 客户侧 =====

    @Transactional
    public AfterSaleView create(Long customerId, Long orderId, Long orderItemId, AfterSaleType type,
                                Integer quantity, String title, String description, String images) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new BizException("订单不存在"));
        if (!order.getStatus().afterSaleAllowed()) {
            throw new BizException("订单尚未支付或已取消，无法申请售后");
        }
        if (type == null) {
            throw new BizException("请选择售后类型（退货 / 退款）");
        }
        OrderItem item = orderItemRepository.findById(orderItemId)
                .orElseThrow(() -> new BizException("订单商品不存在"));
        if (!orderId.equals(item.getOrderId())) {
            throw new BizException("该商品不属于所选订单");
        }
        if (afterSaleRepository.existsByOrderItemIdAndStatusIn(orderItemId, OPEN_STATUS)) {
            throw new BizException("该商品已有处理中的售后申请，请等待商家处理");
        }
        int qty = quantity == null ? 1 : quantity;
        if (qty < 1 || qty > item.getQuantity()) {
            throw new BizException("售后数量需在 1 ~ " + item.getQuantity() + " 之间");
        }

        AfterSaleRequest entity = afterSaleRepository.save(AfterSaleRequest.builder()
                .requestNo(generateRequestNo())
                .orderId(order.getId())
                .orderNo(order.getOrderNo())
                .orderItemId(item.getId())
                .productId(item.getProductId())
                .productName(item.getProductName())
                .productImage(item.getProductImage())
                .customerId(customerId)
                .buyerName(order.getBuyerName())
                .buyerPhone(order.getBuyerPhone())
                .type(type)
                .quantity(qty)
                .title(title.trim())
                .description(description)
                .images(images)
                .status(AfterSaleStatus.PENDING)
                .build());
        return toView(entity);
    }

    public List<AfterSaleView> listByCustomer(Long customerId) {
        return afterSaleRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(this::toView)
                .toList();
    }

    public AfterSaleView getForCustomer(Long customerId, Long id) {
        return toView(requireForCustomer(customerId, id));
    }

    /** 客户撤销售后申请（商家已处理完成或驳回后不可撤销） */
    @Transactional
    public AfterSaleView cancelByCustomer(Long customerId, Long id) {
        AfterSaleRequest entity = requireForCustomer(customerId, id);
        if (!entity.getStatus().closable()) {
            throw new BizException("申请已处理完成，无法撤销");
        }
        entity.setStatus(AfterSaleStatus.CANCELED);
        entity.setFinishedAt(LocalDateTime.now());
        afterSaleRepository.save(entity);
        return toView(entity);
    }

    // ===== 卖家侧 =====

    public Page<AfterSaleView> listAll(AfterSaleStatus status, Pageable pageable) {
        Page<AfterSaleRequest> page = status == null
                ? afterSaleRepository.findAllByOrderByCreatedAtDesc(pageable)
                : afterSaleRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        return page.map(this::toView);
    }

    public List<AfterSaleView> listByOrder(Long orderId) {
        return afterSaleRepository.findByOrderIdOrderByCreatedAtDesc(orderId).stream()
                .map(this::toView)
                .toList();
    }

    public AfterSaleView get(Long id) {
        return toView(require(id));
    }

    /** 商家回复协商（线下沟通结果回填，可多次） */
    @Transactional
    public AfterSaleView reply(Long id, String content) {
        if (content == null || content.isBlank()) {
            throw new BizException("请填写协商回复内容");
        }
        AfterSaleRequest entity = require(id);
        if (!entity.getStatus().closable()) {
            throw new BizException("申请已处理完成，无法继续协商");
        }
        LocalDateTime now = LocalDateTime.now();
        String line = "[" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) + "] " + content.trim();
        entity.setSellerReply(entity.getSellerReply() == null
                ? line
                : entity.getSellerReply() + "\n" + line);
        entity.setStatus(AfterSaleStatus.NEGOTIATING);
        entity.setRepliedAt(now);
        afterSaleRepository.save(entity);
        return toView(entity);
    }

    /** 商家登记处理结果：退货或退款（退款自动发起支付退款） */
    @Transactional
    public AfterSaleView resolve(Long id, AfterSaleType resultType, String remark) {
        if (resultType == null) {
            throw new BizException("请选择处理结果（退货 / 退款）");
        }
        AfterSaleRequest entity = require(id);
        if (!entity.getStatus().closable()) {
            throw new BizException("申请已处理完成，无法重复处理");
        }
        entity.setStatus(AfterSaleStatus.RESOLVED);
        entity.setResultType(resultType);
        entity.setResultRemark(remark);
        entity.setFinishedAt(LocalDateTime.now());
        afterSaleRepository.save(entity);

        if (resultType == AfterSaleType.REFUND) {
            paymentService.refundIfPaid(entity.getOrderId(), "售后退款：" + entity.getRequestNo());
        }
        return toView(entity);
    }

    /** 商家驳回申请 */
    @Transactional
    public AfterSaleView reject(Long id, String remark) {
        AfterSaleRequest entity = require(id);
        if (!entity.getStatus().closable()) {
            throw new BizException("申请已处理完成，无法重复处理");
        }
        entity.setStatus(AfterSaleStatus.REJECTED);
        entity.setResultRemark(remark);
        entity.setFinishedAt(LocalDateTime.now());
        afterSaleRepository.save(entity);
        return toView(entity);
    }

    // ===== 内部方法 =====

    private AfterSaleRequest require(Long id) {
        return afterSaleRepository.findById(id)
                .orElseThrow(() -> new BizException("售后申请不存在"));
    }

    private AfterSaleRequest requireForCustomer(Long customerId, Long id) {
        return afterSaleRepository.findByIdAndCustomerId(id, customerId)
                .orElseThrow(() -> new BizException("售后申请不存在"));
    }

    private String generateRequestNo() {
        for (int i = 0; i < 20; i++) {
            String no = "AS" + LocalDateTime.now().format(NO_FORMAT)
                    + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
            if (!afterSaleRepository.existsByRequestNo(no)) {
                return no;
            }
        }
        throw new BizException("售后单号生成失败，请重试");
    }

    private AfterSaleView toView(AfterSaleRequest e) {
        return new AfterSaleView(
                e.getId(),
                e.getRequestNo(),
                e.getOrderId(),
                e.getOrderNo(),
                e.getOrderItemId(),
                e.getProductId(),
                e.getProductName(),
                e.getProductImage(),
                e.getCustomerId(),
                e.getBuyerName(),
                e.getBuyerPhone(),
                e.getType() == null ? null : e.getType().name(),
                e.getType() == null ? null : e.getType().getLabel(),
                e.getQuantity(),
                e.getTitle(),
                e.getDescription(),
                splitImages(e.getImages()),
                e.getStatus().name(),
                e.getStatus().getLabel(),
                e.getResultType() == null ? null : e.getResultType().name(),
                e.getResultType() == null ? null : e.getResultType().getLabel(),
                e.getResultRemark(),
                e.getSellerReply(),
                e.getCreatedAt(),
                e.getUpdatedAt(),
                e.getRepliedAt(),
                e.getFinishedAt(),
                e.getStatus().closable()
        );
    }

    private List<String> splitImages(String images) {
        if (images == null || images.isBlank()) {
            return List.of();
        }
        return Arrays.stream(images.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
