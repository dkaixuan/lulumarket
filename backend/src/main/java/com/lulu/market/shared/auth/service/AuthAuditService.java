package com.lulu.market.shared.auth.service;

import com.lulu.market.shared.auth.entity.AuthAuditLog;
import com.lulu.market.shared.auth.repository.AuthAuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthAuditService {

    public static final String NONCE_ISSUED = "NONCE_ISSUED";
    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String TOKEN_REFRESHED = "TOKEN_REFRESHED";
    public static final String TOKEN_REFRESH_FAILED = "TOKEN_REFRESH_FAILED";
    public static final String LOGOUT = "LOGOUT";

    private final AuthAuditLogRepository repo;

    public void record(String event, String address, HttpServletRequest req, String detail) {
        try {
            repo.save(AuthAuditLog.builder()
                .event(event)
                .address(address == null ? null : address.toLowerCase())
                .ip(clientIp(req))
                .userAgent(req == null ? null : req.getHeader("User-Agent"))
                .detail(detail)
                .build());
        } catch (Exception e) {
            log.warn("Failed to write audit log {}: {}", event, e.getMessage());
        }
    }

    private static String clientIp(HttpServletRequest req) {
        if (req == null) return null;
        String fwd = req.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            int comma = fwd.indexOf(',');
            return comma > 0 ? fwd.substring(0, comma).trim() : fwd.trim();
        }
        return req.getRemoteAddr();
    }
}
