package com.lulu.market.shared.auth;

import com.lulu.market.shared.auth.dto.AuthDtos.NonceResponse;
import com.lulu.market.shared.auth.dto.AuthDtos.RefreshRequest;
import com.lulu.market.shared.auth.dto.AuthDtos.TokenResponse;
import com.lulu.market.shared.auth.dto.AuthDtos.VerifyRequest;
import com.lulu.market.shared.auth.service.AuthAuditService;
import com.lulu.market.shared.auth.service.JwtBlacklistService;
import com.lulu.market.shared.auth.service.JwtService;
import com.lulu.market.shared.auth.service.NonceService;
import com.lulu.market.shared.auth.service.RefreshTokenService;
import com.lulu.market.shared.auth.service.SiweAuthService;
import com.lulu.market.shared.common.exception.ApiException;
import com.lulu.market.shared.common.util.AddressUtils;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

/**
 * SIWE 钱包登录 API 入口。
 *
 * <p><b>四个端点：</b></p>
 * <table>
 *   <tr><th>方法</th><th>路径</th><th>认证</th><th>说明</th></tr>
 *   <tr><td>GET</td><td>/auth/nonce</td><td>公开</td><td>申请 nonce + 拿到完整 SIWE 消息</td></tr>
 *   <tr><td>POST</td><td>/auth/verify</td><td>公开</td><td>提交签名换 JWT</td></tr>
 *   <tr><td>POST</td><td>/auth/refresh</td><td>公开</td><td>用 refresh token 换新 access token</td></tr>
 *   <tr><td>POST</td><td>/auth/logout</td><td>需登录</td><td>把当前 token 加入黑名单</td></tr>
 * </table>
 *
 * <p><b>典型登录流程（前端视角）：</b></p>
 * <ol>
 *   <li>{@code GET /auth/nonce?address=0x...}  → 拿到 message 文本</li>
 *   <li>调钱包 {@code wallet.signMessage(message)} → 拿到 signature</li>
 *   <li>{@code POST /auth/verify { address, nonce, signature }} → 拿到 token + refreshToken</li>
 *   <li>之后所有请求带 {@code Authorization: Bearer <token>}</li>
 *   <li>token 快过期前 → {@code POST /auth/refresh { refreshToken }} 换新</li>
 *   <li>登出 → {@code POST /auth/logout}（吊销 token）</li>
 * </ol>
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final NonceService nonceService;
    private final SiweAuthService authService;
    private final RefreshTokenService refreshService;
    private final JwtService jwtService;
    private final JwtBlacklistService blacklist;
    private final AuthAuditService audit;

    /**
     * 申请 nonce。
     *
     * <p>{@code @Pattern} 是 jakarta.validation 注解 — 在路由前就拒绝格式不对的地址，省服务的事。
     * 之后再调 {@code AddressUtils.isValidWithChecksum} 做更严格的 EIP-55 大小写校验。</p>
     */
    @GetMapping("/nonce")
    public NonceResponse getNonce(
        @RequestParam @Pattern(regexp = "^0x[0-9a-fA-F]{40}$") String address,
        HttpServletRequest http) {
        // EIP-55 校验：混合大小写的地址必须满足校验和算法
        // 防止用户复制错地址（少一位多一位都过不了校验）
        if (!AddressUtils.isValidWithChecksum(address)) {
            throw ApiException.badRequest("Invalid EIP-55 checksum address");
        }
        String normalized = AddressUtils.normalize(address);
        NonceService.IssuedNonce issued = nonceService.generate(normalized);
        audit.record(AuthAuditService.NONCE_ISSUED, normalized, http, null);
        return new NonceResponse(issued.nonce(), issued.message());
    }

    /**
     * 验证签名 + 签发 JWT。
     *
     * <p>{@code @Valid + @RequestBody}：让 jakarta.validation 自动校验 request body 字段
     * （比如 VerifyRequest 上的 @NotBlank 等约束），不通过抛 400。</p>
     */
    @PostMapping("/verify")
    public TokenResponse verify(@Valid @RequestBody VerifyRequest req, HttpServletRequest http) {
        return authService.verify(req, http);
    }

    /**
     * 用 refresh token 换新的 access + refresh token（refresh 也会轮换）。
     *
     * <p><b>refresh 轮换机制：</b>每次 refresh 都生成新 refresh token，旧的立即作废。
     * 防止 refresh token 泄露后被反复使用。</p>
     */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest req, HttpServletRequest http) {
        try {
            RefreshTokenService.Rotation r = refreshService.consumeAndRotate(req.refreshToken());
            JwtService.AccessToken access = jwtService.generateToken(r.address());
            audit.record(AuthAuditService.TOKEN_REFRESHED, r.address(), http, "jti=" + access.jti());
            return new TokenResponse(access.token(), r.newRefreshToken(), r.address(),
                access.expiresAt().getEpochSecond());
        } catch (ApiException e) {
            audit.record(AuthAuditService.TOKEN_REFRESH_FAILED, null, http, e.getMessage());
            throw e;
        }
    }

    /**
     * 登出。
     *
     * <p>JWT 是无状态的，登出"逻辑"通过两步实现：</p>
     * <ol>
     *   <li>把当前 access token 的 jti 加入 Redis 黑名单（TTL = 该 token 剩余有效期）</li>
     *   <li>把 refresh token 在 Redis 里删除</li>
     * </ol>
     *
     * <p>之后该 access token 即使没过期也会被 {@link JwtAuthFilter} 拒绝。</p>
     */
    @PostMapping("/logout")
    public void logout(@AuthenticationPrincipal String address,
                       @RequestHeader(value = "Authorization", required = false) String auth,
                       @RequestBody(required = false) RefreshRequest req,
                       HttpServletRequest http) {
        // 把 access token 的 jti 加入黑名单
        if (auth != null && auth.startsWith("Bearer ")) {
            try {
                Claims c = jwtService.parseClaims(auth.substring(7));
                Instant exp = c.getExpiration().toInstant();
                blacklist.revoke(c.getId(), exp);
            } catch (Exception ignored) {
                // token 已经无效（过期或格式错），无需额外操作
            }
        }
        // 撤销 refresh token（如果客户端把它一起传过来）
        if (req != null) refreshService.revoke(req.refreshToken());
        audit.record(AuthAuditService.LOGOUT, address, http, null);
    }
}
