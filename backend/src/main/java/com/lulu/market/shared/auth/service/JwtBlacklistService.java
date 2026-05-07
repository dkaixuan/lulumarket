package com.lulu.market.shared.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * JWT 黑名单（按 jti 索引）。
 *
 * <p><b>解决的问题：</b>
 * JWT 是无状态的，签发后就没办法在过期前作废。但实际有"主动登出 / 安全事件强制登出 / 账户被封"等场景需要立即作废。</p>
 *
 * <p><b>方案：</b>
 * 把 token 的 {@code jti}（unique id）写进 Redis，{@link com.lulu.market.shared.auth.JwtAuthFilter}
 * 解析 token 后再查一下黑名单。命中黑名单就拒绝，等同于该 token 已失效。</p>
 *
 * <p><b>TTL 优化：</b>
 * 黑名单 key 的 TTL 设成 token 剩余有效期。token 自然过期后 Redis 自动清理，
 * 不会无限累积。</p>
 *
 * <p><b>性能影响：</b>
 * 每个请求都多一次 Redis hasKey 查询。在本地是 sub-millisecond，
 * 高并发下也只是一次 GET 操作，可接受。</p>
 *
 * <p><b>取舍：</b>这种"半状态"模式增加了一次 Redis 调用，但换来主动吊销能力。
 * 完全无状态 JWT 没有这种能力 — token 没过期就有效，只能等过期。</p>
 */
@Service
@RequiredArgsConstructor
public class JwtBlacklistService {

    private static final String KEY_PREFIX = "auth:jwt:blacklist:";

    private final StringRedisTemplate redis;

    /**
     * 把 jti 加入黑名单。TTL = 该 token 的剩余有效期，过期后 Redis 自动清。
     *
     * @param jti       token 的 jti claim
     * @param expiresAt token 的 exp 时刻
     */
    public void revoke(String jti, Instant expiresAt) {
        // 至少 1 秒 — 防止时间漂移导致 ttl 算成 0 或负数（Redis 会拒绝）
        long ttl = Math.max(1, expiresAt.getEpochSecond() - Instant.now().getEpochSecond());
        redis.opsForValue().set(KEY_PREFIX + jti, "1", Duration.ofSeconds(ttl));
    }

    /** 查询是否已吊销。每个请求都会调，要保持快速。 */
    public boolean isRevoked(String jti) {
        return jti != null && Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + jti));
    }
}
