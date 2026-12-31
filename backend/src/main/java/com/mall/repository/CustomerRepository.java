package com.mall.repository;

import com.mall.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByUsername(String username);

    boolean existsByUsername(String username);

    /** 按手机号查找客户：智能体下单时以手机号为身份锚 */
    Optional<Customer> findFirstByPhone(String phone);

    boolean existsByPhone(String phone);
}
