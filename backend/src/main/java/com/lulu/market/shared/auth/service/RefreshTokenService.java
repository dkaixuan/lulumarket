package com.lulu.market.shared.auth.service;

import com.lulu.market.shared.common.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * Refresh token 存储与轮换。
 *
 * <p><b>Refresh token 设计要点：</b></p>
 * <ul>
 *   <li><b>不透明</b>：纯随机字符串（UUID×2），不像 JWT 那样自带 claims。
 *       泄露后无法直接拿来访问业务接口（业务认 access JWT）</li>
 *   <li><b>有状态</b>：存 Redis，可主动吊销。这是 refresh 与 access 的关键区别</li>
 *   <li><b>长 TTL</b>：默认 7 天（{@code jwt.refresh-ttl-seconds: 604800}）。
 *       让用户长时间不用重新登录</li>
 *   <li><b>每次轮换</b>：refresh 一次后旧 token 立即作废，新 token 替换。
 *       这是抗"refresh token 泄露"的关键 — 攻击者用了一次旧的，下次就用不了</li>
 * </ul>
 *
 * <p><b>对比 access token（{@link JwtService}）：</b></p>
 * <table>
 *   <tr><th></th><th>access</th><th>refresh</th></tr>
 *   <tr><td>格式</td><td>JWT（自带 claims）</td><td>不透明 UUID</td></tr>
 *   <tr><td>存储</td><td>无状态（不查 DB）</td><td>有状态（Redis）</td></tr>
 *   <tr><td>TTL</td><td>15 分钟</td><td>7 天</td></tr>
 *   <tr><td>用途</td><td>调业务 API</td><td>仅用于换 access</td></tr>
 *   <tr><td>吊销</td><td>黑名单 jti</td><td>从 Redis 删 key</td></tr>
 * </table>
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    /** Redis key 前缀 */
    private static final String KEY_PREFIX = "auth:refresh:";

    private final StringRedisTemplate redis;

    /** TTL 从配置读，默认 7 天。 */
    @Value("${jwt.refresh-ttl-seconds:604800}")
    private long ttlSeconds;

    /**
     * 签发新 refresh token。
     *
     * <p>用两个 UUID 拼接 = 64 hex 字符 ≈ 256 bit 熵，足够抗暴力。
     * 不用单 UUID 是觉得 128 bit 偏短（虽然实际上也够）。</p>
     *
     * @param address 这个 token 绑定的钱包地址（refresh 验证时返回该地址）
     */
    public String issue(String address) {
        String token = UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "");
        // value 存地址，让 refresh 时不用查 DB 就能拿到 user
        redis.opsForValue().set(KEY_PREFIX + token, address.toLowerCase(),
            Duration.ofSeconds(ttlSeconds));
        return token;
    }

    /**
     * 校验 + 轮换。
     *
     * <p>原子性：删除旧 + 创建新这两步之间如果挂了，下次 refresh 会失败（幂等）。
     * 严格的实现可以用 Redis Lua 脚本保证原子，本项目简化处理。</p>
     *
     * @return 旧 token 绑定的地址 + 新签发的 token
     */
    public Rotation consumeAndRotate(String token) {
        String key = KEY_PREFIX + token;
        String address = redis.opsForValue().get(key);
        if (address == null) {
            // token 不存在或已过期。这也包括"已经被前面的 refresh 轮换掉"的情况
            throw ApiException.unauthorized("Invalid or expired refresh token");
        }
        // 立即删除旧 token，再签发新 token
        // 一个 refresh token 只能用一次
        redis.delete(key);
        String newToken = issue(address);
        return new Rotation(address, newToken);
    }

    /**
     * 主动吊销（用于 logout）。
     *
     * <p>Redis 删 key 是幂等的，重复调或 token 不存在都不会出错。</p>
     */
    public void revoke(String token) {
        if (token != null && !token.isBlank()) {
            redis.delete(KEY_PREFIX + token);
        }
    }

    public long getTtlSeconds() { return ttlSeconds; }

    /**
     * consume 的返回值。结构化返回比双 String 更明确。
     */
    public record Rotation(String address, String newRefreshToken) {}
}
