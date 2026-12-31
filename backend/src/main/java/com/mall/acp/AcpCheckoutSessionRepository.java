package com.mall.acp;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AcpCheckoutSessionRepository extends JpaRepository<AcpCheckoutSession, String> {
}
