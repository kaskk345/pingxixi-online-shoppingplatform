package com.mall.repository;

import com.mall.entity.AfterSaleRequest;
import com.mall.entity.enums.AfterSaleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AfterSaleRequestRepository extends JpaRepository<AfterSaleRequest, Long> {

    List<AfterSaleRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    Optional<AfterSaleRequest> findByIdAndCustomerId(Long id, Long customerId);

    List<AfterSaleRequest> findByOrderIdOrderByCreatedAtDesc(Long orderId);

    Page<AfterSaleRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<AfterSaleRequest> findByStatusOrderByCreatedAtDesc(AfterSaleStatus status, Pageable pageable);

    boolean existsByOrderItemIdAndStatusIn(Long orderItemId, Collection<AfterSaleStatus> statuses);

    boolean existsByRequestNo(String requestNo);
}
