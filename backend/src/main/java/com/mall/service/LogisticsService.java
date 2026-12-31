package com.mall.service;

import com.mall.common.BizException;
import com.mall.dto.LogisticsView;
import com.mall.entity.Order;
import com.mall.entity.enums.LogisticsCompany;
import com.mall.entity.enums.OrderStatus;
import com.mall.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 物流状态查询。
 *
 * 演示环境不接真实快递网关（顺丰丰桥 / 快递100 需要企业资质与密钥），
 * 因此依据「发货时间 + 订单状态」生成模拟轨迹：
 *   发货即刻揽收，1 分钟后进入运输中，2 分钟后派送中，订单完成时签收。
 * 接入真实接口时只需替换 {@link #build(Order)} 内的节点生成逻辑。
 */
@Service
@RequiredArgsConstructor
public class LogisticsService {

    private final OrderRepository orderRepository;

    /** 客户查询自己订单的物流 */
    public LogisticsView viewForCustomer(Long customerId, Long orderId) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new BizException("订单不存在"));
        return build(order);
    }

    /** 卖家查询物流 */
    public LogisticsView viewForSeller(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BizException("订单不存在"));
        return build(order);
    }

    public LogisticsView build(Order order) {
        if (order.getLogisticsCompany() == null || order.getTrackingNo() == null) {
            throw new BizException("订单尚未发货，暂无物流信息");
        }
        LogisticsCompany company = LogisticsCompany.of(order.getLogisticsCompany());
        String companyLabel = company == null ? order.getLogisticsCompany() : company.getLabel();
        LocalDateTime shippedAt = order.getShippedAt() == null ? LocalDateTime.now() : order.getShippedAt();
        LocalDateTime now = LocalDateTime.now();
        boolean completed = order.getStatus() == OrderStatus.COMPLETED;

        List<LogisticsView.Trace> traces = new ArrayList<>();
        traces.add(new LogisticsView.Trace("COLLECTED",
                "快件已由「" + companyLabel + "」揽收，运单号 " + order.getTrackingNo(), shippedAt));
        if (completed || now.isAfter(shippedAt.plusMinutes(1))) {
            traces.add(new LogisticsView.Trace("IN_TRANSIT",
                    "快件已到达转运中心，正在发往收货城市", shippedAt.plusMinutes(1)));
        }
        if (completed || now.isAfter(shippedAt.plusMinutes(2))) {
            traces.add(new LogisticsView.Trace("DELIVERING",
                    "快递员正在派送，请保持电话畅通", shippedAt.plusMinutes(2)));
        }
        String status;
        String statusLabel;
        if (completed) {
            LocalDateTime signedAt = order.getCompletedAt() == null ? now : order.getCompletedAt();
            traces.add(new LogisticsView.Trace("SIGNED", "快件已签收，交易完成", signedAt));
            status = "SIGNED";
            statusLabel = "已签收";
        } else if (now.isAfter(shippedAt.plusMinutes(2))) {
            status = "DELIVERING";
            statusLabel = "派送中";
        } else if (now.isAfter(shippedAt.plusMinutes(1))) {
            status = "IN_TRANSIT";
            statusLabel = "运输中";
        } else {
            status = "COLLECTED";
            statusLabel = "已揽收";
        }

        return new LogisticsView(order.getId(), order.getOrderNo(),
                order.getLogisticsCompany(), companyLabel, order.getTrackingNo(),
                status, statusLabel, traces);
    }
}
