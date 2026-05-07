package com.lulu.market.shared.auth.service;

import com.lulu.market.shared.auth.entity.AuthNonce;
import com.lulu.market.shared.auth.repository.AuthNonceRepository;
import com.lulu.market.shared.common.exception.ApiException;
import com.lulu.market.shared.common.util.AddressUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * 一次性 nonce 服务（防签名重放攻击的关键组件）。
 *
 * <p><b>为什么需要 nonce：</b>
 * 没有 nonce 时，黑客录到一次合法签名（钱包地址 + 签名值）就能反复用来登录。
 * 加 nonce 后每次登录消息里都有随机字符串，签出来的签名只对那一次有效。</p>
 *
 * <p><b>nonce 的生命周期：</b></p>
 * <ol>
 *   <li>{@link #generate} 生成随机 nonce + 渲染完整 EIP-4361 消息，落库（used=false）</li>
 *   <li>用户用钱包对该消息签名</li>
 *   <li>{@link #consumeOrThrow} 验证：找得到 ∧ 没用过 ∧ 没过期 → 标记 used + 返回原消息</li>
 *   <li>同一 nonce 第二次调用 consume 直接拒绝（"Nonce already used"）</li>
 *   <li>过期未消费的 nonce 由 {@code AuthCleanupScheduler} 定期清理</li>
 * </ol>
 *
 * <p><b>限流（{@link #rateLimit}）：</b>
 * 同一地址每分钟最多生成 5 个 nonce，用 Redis 计数实现。
 * 防止恶意脚本疯狂申请 nonce 把 DB 撑爆。</p>
 *
 * <p><b>为什么 message 也要存：</b>
 * 签名是基于完整消息算的（不是只对 nonce）。后端必须一字不差地拿出当时给前端的消息文本，
 * 才能正确验签。如果只存 nonce，需要 verify 时重新拼消息，万一格式不一致就验签失败。</p>
 */
@Service
@RequiredArgsConstructor
public class NonceService {

    /** SecureRandom 而不是 Random：前者基于操作系统熵源，密码学安全。 */
    private static final SecureRandom RNG = new SecureRandom();

    /** 每分钟每地址最多请求 nonce 次数。超出抛 429。 */
    private static final int RATE_LIMIT_PER_MINUTE = 5;

    private final AuthNonceRepository nonceRepo;
    private final SiweMessageBuilder siweBuilder;
    private final StringRedisTemplate redis;

    /**
     * 接口返回值：nonce + 完整消息。前端拿 message 调钱包 personal_sign，
     * 拿 nonce 在 verify 时回传。
     */
    public record IssuedNonce(String nonce, String message) {}

    /**
     * 生成新 nonce + 完整 SIWE 消息。
     *
     * <p>事务保证：限流计数 + nonce 落库要么都成要么都失败。</p>
     */
    @Transactional
    public IssuedNonce generate(String address) {
        String normalized = AddressUtils.normalize(address);
        rateLimit(normalized);

        // 32 字节随机 = 64 hex 字符。比 EIP-4361 推荐的最少 8 字符更安全
        String nonce = randomHex(32);
        Instant issuedAt = Instant.now();
        // SiweMessageBuilder 按 EIP-4361 规范拼完整消息（含 domain、uri、chainId、issuedAt 等）
        String message = siweBuilder.build(normalized, nonce, issuedAt);

        nonceRepo.save(AuthNonce.builder()
            .address(normalized)
            .nonce(nonce)
            .expiresAt(issuedAt.plus(siweBuilder.messageTtl()))
            .used(false)
            .message(message)        // 存原消息，verify 时按它做 ecrecover
            .build());

        return new IssuedNonce(nonce, message);
    }

    /**
     * 消费 nonce 并返回当初签发的消息原文。
     *
     * <p>三层校验：找得到 / 没用过 / 没过期，任一失败抛 401。</p>
     *
     * <p>幂等性：同一 nonce 调两次 consume，第二次必然失败（used=true）。</p>
     */
    @Transactional
    public String consumeOrThrow(String address, String nonce) {
        String normalized = AddressUtils.normalize(address);
        AuthNonce stored = nonceRepo.findByAddressAndNonce(normalized, nonce)
            .orElseThrow(() -> ApiException.unauthorized("Invalid or expired nonce"));

        if (stored.getUsed()) {
            // 重放攻击的典型信号
            throw ApiException.unauthorized("Nonce already used");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Nonce expired");
        }

        stored.setUsed(true);
        nonceRepo.save(stored);
        return stored.getMessage();
    }

    /**
     * 滑动窗口限流（按"自然分钟"划桶）。
     *
     * <p>实现技巧：key 里嵌 {@code epochSecond / 60}，
     * 让每分钟自动换一个 key，自然过期，无需手动 reset。</p>
     */
    private void rateLimit(String address) {
        String key = "auth:rate:nonce:" + address + ":" + (Instant.now().getEpochSecond() / 60);
        Long count = redis.opsForValue().increment(key);
        // 第一次设值时同时设 TTL，防止 key 永久存在
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofMinutes(2));
        }
        if (count != null && count > RATE_LIMIT_PER_MINUTE) {
            throw ApiException.tooManyRequests("Too many nonce requests, please try again later");
        }
    }

    /** 生成 byteLength 字节的随机十六进制串（结果长度 = byteLength * 2）。 */
    private String randomHex(int byteLength) {
        byte[] bytes = new byte[byteLength];
        RNG.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(byteLength * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
