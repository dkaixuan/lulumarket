package com.lulu.market.shared.auth.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 签发与验证（access token 部分）。
 *
 * <p><b>JWT 是什么：</b>
 * 三段式字符串 {@code header.payload.signature}，每段 base64url 编码。
 * payload 是可解码的 JSON（claims），signature 用密钥（HMAC）或私钥（RSA/EC）签名。</p>
 *
 * <p><b>本项目用法：</b></p>
 * <ul>
 *   <li>{@code subject (sub)} = 钱包地址（小写）。后续 {@code @AuthenticationPrincipal} 拿到的就是它</li>
 *   <li>{@code id (jti)} = 该 token 唯一 ID。用于黑名单（提前吊销）</li>
 *   <li>{@code issuedAt / expiration} = 签发与过期时间</li>
 *   <li>HMAC-SHA 签名：对称密钥（{@code jwt.secret}），同一个进程签发与验证</li>
 * </ul>
 *
 * <p><b>access vs refresh：</b></p>
 * <ul>
 *   <li>access token（这里）：短 TTL（15min），用于业务请求。无状态，不查 DB（除非需要校验黑名单）</li>
 *   <li>refresh token（{@link RefreshTokenService}）：长 TTL（7d），仅用于换新 access。存 Redis 可主动吊销</li>
 * </ul>
 *
 * <p><b>安全启动检查：</b>
 * 构造器会拒绝 "非 dev 环境用默认密钥" — 保护性失败优于"上线后才发现没改密钥"。</p>
 */
@Slf4j
@Service
public class JwtService {

    /**
     * 签发结果包装。jti 单独返回是因为黑名单要按 jti 索引。
     */
    public record AccessToken(String token, String jti, Instant expiresAt) {}

    /** 默认 dev 密钥；生产环境用必须报错拒绝启动。 */
    private static final String DEV_DEFAULT =
        "default-dev-secret-change-in-prod-please-make-it-long-enough-32-chars";

    private final SecretKey key;
    private final long ttlSeconds;

    /**
     * 构造器注入。如果配置里仍是 DEV_DEFAULT 而 profile 不是 dev，直接抛异常拒绝启动。
     * 这是防误配置上线的"门禁"。
     */
    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.ttl-seconds}") long ttlSeconds,
                      @Value("${spring.profiles.active:default}") String profile) {
        if (DEV_DEFAULT.equals(secret) && !"dev".equals(profile)) {
            throw new IllegalStateException(
                "Refusing to start with default JWT secret in profile '" + profile +
                "'. Set JWT_SECRET env var to a strong value.");
        }
        if (DEV_DEFAULT.equals(secret)) {
            log.warn("Using default dev JWT secret — DO NOT deploy to production.");
        }
        // HMAC-SHA 至少 32 字节密钥（256 bit）。Keys.hmacShaKeyFor 会校验长度
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.ttlSeconds = ttlSeconds;
    }

    /**
     * 给登录成功的钱包地址签发 access token。
     */
    public AccessToken generateToken(String address) {
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(ttlSeconds);
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
            .subject(address.toLowerCase())   // sub claim — 后续 SecurityContext 主体
            .id(jti)                           // jti claim — 黑名单 key
            .issuedAt(Date.from(now))
            .expiration(Date.from(exp))
            .signWith(key)                     // HS256 默认
            .compact();                        // 输出最终字符串
        return new AccessToken(token, jti, exp);
    }

    /**
     * 解析并验证 token。
     *
     * <p>{@code parseSignedClaims} 会做：</p>
     * <ul>
     *   <li>结构校验（三段式）</li>
     *   <li>签名校验（用同一 key）</li>
     *   <li>过期校验（exp 已过 → 抛 {@link io.jsonwebtoken.ExpiredJwtException}）</li>
     * </ul>
     *
     * <p>调用方需要 try-catch，验证失败直接拒绝请求。</p>
     */
    public Claims parseClaims(String token) {
        return Jwts.parser()
            .verifyWith(key)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    /** 便捷方法：从 token 直接拿地址（subject）。 */
    public String parseAddress(String token) {
        return parseClaims(token).getSubject();
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }
}
