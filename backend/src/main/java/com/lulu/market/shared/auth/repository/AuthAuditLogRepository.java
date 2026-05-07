package com.lulu.market.shared.auth.repository;

import com.lulu.market.shared.auth.entity.AuthAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthAuditLogRepository extends JpaRepository<AuthAuditLog, Long> {
}
