package com.mall.service;

import com.mall.common.BizException;
import com.mall.dto.PaymentView;
import com.mall.entity.Order;
import com.mall.entity.Payment;
import com.mall.entity.enums.OrderStatus;
import com.mall.entity.enums.PaymentChannel;
import com.mall.entity.enums.PaymentStatus;
import com.mall.repository.OrderRepository;
import com.mall.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 在线支付服务（模拟支付网关）：
 * 1. 下单即生成「待支付」支付单，订单状态为待支付；
 * 2. 客户选择银行卡 / 信用卡 / 支付宝 / 微信支付完成付款，支付单置为成功、订单置为已支付；
 * 3. 订单取消或售后退款时，已成功的支付单置为已退款，保留流水可追溯。
 */
@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;

    /** 下单时为订单创建待支付支付单（已存在待支付单则复用） */
    @Transactional
    public Payment createPending(Order order) {
        Payment exist = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(order.getId()).orElse(null);
        if (exist != null && exist.getStatus() == PaymentStatus.PENDING) {
            return exist;
        }
        if (exist != null && exist.getStatus() == PaymentStatus.SUCCESS) {
            return exist;
        }
        return paymentRepository.save(Payment.builder()
                .paymentNo(generatePaymentNo())
                .orderId(order.getId())
                .orderNo(order.getOrderNo())
                .customerId(order.getCustomerId())
                .amount(order.getTotalAmount())
                .status(PaymentStatus.PENDING)
                .build());
    }

    /** 客户对订单发起支付（演示环境直接返回支付成功） */
    @Transactional
    public PaymentView pay(Long customerId, Long orderId, PaymentChannel channel) {
        if (channel == null) {
            throw new BizException("请选择支付方式");
        }
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new BizException("订单不存在"));
        if (order.getStatus() == OrderStatus.PAID || order.getStatus().paid()) {
            throw new BizException("订单已支付，请勿重复付款");
        }
        if (!order.getStatus().payable()) {
            throw new BizException("订单当前状态不可支付");
        }

        Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseGet(() -> createPending(order));
        LocalDateTime now = LocalDateTime.now();
        payment.setChannel(channel);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTradeNo("TRADE" + now.format(NO_FORMAT)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000)));
        payment.setPaidAt(now);
        paymentRepository.save(payment);

        order.setStatus(OrderStatus.PAID);
        order.setPayChannel(channel.name());
        order.setPaidAt(now);
        orderRepository.save(order);

        return toView(payment);
    }

    /** 客户查看某订单的支付单 */
    public PaymentView getByOrderForCustomer(Long customerId, Long orderId) {
        orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new BizException("订单不存在"));
        return paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .map(this::toView)
                .orElse(null);
    }

    /** 卖家查看某订单的支付流水 */
    public List<PaymentView> listByOrderForSeller(Long orderId) {
        return paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId).stream()
                .map(this::toView)
                .toList();
    }

    /** 卖家查看全部支付流水（可按状态筛选） */
    public Page<PaymentView> listAll(PaymentStatus status, Pageable pageable) {
        Page<Payment> page = status == null
                ? paymentRepository.findAllByOrderByCreatedAtDesc(pageable)
                : paymentRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        return page.map(this::toView);
    }

    /** 退款：订单已支付时把支付单置为已退款（幂等） */
    @Transactional
    public boolean refundIfPaid(Long orderId, String remark) {
        Payment payment = paymentRepository
                .findFirstByOrderIdAndStatusOrderByCreatedAtDesc(orderId, PaymentStatus.SUCCESS)
                .orElse(null);
        if (payment == null) {
            return false;
        }
        payment.setStatus(PaymentStatus.REFUNDED);
        payment.setRefundedAt(LocalDateTime.now());
        payment.setRefundRemark(remark);
        paymentRepository.save(payment);
        return true;
    }

    /** 可选支付渠道（前端下拉数据） */
    public List<Map<String, String>> channels() {
        return Arrays.stream(PaymentChannel.values())
                .map(c -> Map.of("value", c.name(), "label", c.getLabel()))
                .toList();
    }

    private String generatePaymentNo() {
        for (int i = 0; i < 20; i++) {
            String no = "PY" + LocalDateTime.now().format(NO_FORMAT)
                    + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
            if (!paymentRepository.existsByPaymentNo(no)) {
                return no;
            }
        }
        throw new BizException("支付单号生成失败，请重试");
    }

    private PaymentView toView(Payment p) {
        return new PaymentView(
                p.getId(),
                p.getPaymentNo(),
                p.getOrderId(),
                p.getOrderNo(),
                p.getAmount(),
                p.getChannel() == null ? null : p.getChannel().name(),
                p.getChannel() == null ? null : p.getChannel().getLabel(),
                p.getStatus().name(),
                p.getStatus().getLabel(),
                p.getTradeNo(),
                p.getRefundRemark(),
                p.getCreatedAt(),
                p.getPaidAt(),
                p.getRefundedAt()
        );
    }
}
