package com.lulu.market.shared.auth.service;

import com.lulu.market.shared.auth.dto.AuthDtos.TokenResponse;
import com.lulu.market.shared.auth.dto.AuthDtos.VerifyRequest;
import com.lulu.market.shared.common.exception.ApiException;
import com.lulu.market.shared.common.util.AddressUtils;
import com.lulu.market.shared.common.util.SignatureUtils;
import com.lulu.market.shared.user.entity.User;
import com.lulu.market.shared.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * SIWE（Sign-In with Ethereum，EIP-4361）登录服务 — 整套钱包登录流程的核心。
 *
 * <p><b>SIWE 是什么：</b>
 * 一种"用钱包签名代替密码"的登录方案。用户用钱包的私钥签一段服务器给的人类可读消息，
 * 服务器从签名 recover 出地址，确认就是这个钱包持有者。无需密码、无需注册。</p>
 *
 * <p><b>完整两步流程：</b></p>
 * <pre>
 *  ┌── 第 1 步：拿 nonce ──────────────────────────────┐
 *  │                                                  │
 *  │  前端                          后端              │
 *  │  GET /auth/nonce?address=0x..  → NonceService    │
 *  │  ←── { nonce, message }       生成随机 nonce      │
 *  │                                + 构造 EIP-4361   │
 *  │                                完整消息文本       │
 *  │                                落库（防重放）     │
 *  └──────────────────────────────────────────────────┘
 *
 *  ┌── 第 2 步：签名 + verify ────────────────────────┐
 *  │                                                  │
 *  │  钱包.signMessage(message) → signature           │
 *  │  POST /auth/verify { address, nonce, signature } │
 *  │                              → SiweAuthService   │
 *  │                                1. consume nonce  │
 *  │                                   （单次有效）   │
 *  │                                2. ecrecover 验签 │
 *  │                                3. 失败再走 1271  │
 *  │                                4. 找/建 User     │
 *  │                                5. 发 JWT         │
 *  │  ←── { token, refreshToken }                     │
 *  └──────────────────────────────────────────────────┘
 * </pre>
 *
 * <p><b>EOA vs EIP-1271：</b></p>
 * <ul>
 *   <li><b>EOA</b>（普通钱包，MetaMask 等）：私钥 → 公钥 → 地址。可以直接 ecrecover 反推地址</li>
 *   <li><b>合约钱包</b>（Argent / Safe 等）：地址背后是合约，没有传统私钥。
 *       EIP-1271 标准让合约暴露 {@code isValidSignature(hash, sig)} 方法，由合约自己判断签名是否有效。
 *       后端 ecrecover 不出地址时，回退到调合约</li>
 * </ul>
 *
 * <p><b>安全要点：</b></p>
 * <ul>
 *   <li><b>nonce 单次有效</b>：consume 后立即标记 used，防止签名重放</li>
 *   <li><b>nonce 有过期</b>：通常 5~10 分钟，限制泄露窗口</li>
 *   <li><b>消息含 domain / uri</b>：防止"在 A 站点签的名被拿去 B 站点登录"</li>
 *   <li><b>记录审计日志</b>：每次成功/失败都落 audit_logs，便于追查</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SiweAuthService {

    private final NonceService nonceService;          // nonce 生成 / 校验 / 消费
    private final JwtService jwtService;              // 签发 access token
    private final RefreshTokenService refreshService; // 签发 refresh token
    private final UserService userService;            // 用户表 upsert
    private final Eip1271Verifier eip1271;            // 合约钱包验签
    private final AuthAuditService audit;             // 审计日志

    /**
     * 验证签名并签发 JWT。整个登录流程的"扳机"方法。
     *
     * <p>失败路径都会写审计日志，方便后续排查"为什么登不上"。</p>
     */
    public TokenResponse verify(VerifyRequest req, HttpServletRequest http) {
        String address = AddressUtils.normalize(req.address());

        // 第一步：消费 nonce。同一个 nonce 只能用一次，并且要在有效期内
        // consumeOrThrow 内部做：查 → 校验未使用 → 校验未过期 → 标记 used → 返回原始消息
        String message;
        try {
            message = nonceService.consumeOrThrow(address, req.nonce());
        } catch (ApiException e) {
            audit.record(AuthAuditService.LOGIN_FAILED, address, http, "nonce: " + e.getMessage());
            throw e;
        }
        if (message == null) {
            // nonce 表里没存 message，理论上不该发生（一定是 NonceService 写库时漏了）
            audit.record(AuthAuditService.LOGIN_FAILED, address, http, "missing message for nonce");
            throw ApiException.unauthorized("Missing message for nonce");
        }

        // 第二步：验签
        if (!verifySignature(address, message, req.signature())) {
            audit.record(AuthAuditService.LOGIN_FAILED, address, http, "signature mismatch");
            throw ApiException.unauthorized("Signature does not match address");
        }

        // 第三步：用户 upsert（首次登录自动创建 User 记录）
        User user = userService.findOrCreate(address);

        // 第四步：签发 access token + refresh token
        // access：短期（15min），用于业务请求，无状态
        // refresh：长期（7 天），仅用于换新 access，存 Redis 可主动吊销
        JwtService.AccessToken access = jwtService.generateToken(address);
        String refresh = refreshService.issue(address);

        audit.record(AuthAuditService.LOGIN_SUCCESS, address, http, "jti=" + access.jti());
        return new TokenResponse(access.token(), refresh, user.getAddress(), access.expiresAt().getEpochSecond());
    }

    /**
     * 双路径验签：先 ECDSA（EOA），失败回退 EIP-1271（合约钱包）。
     *
     * <p>EOA 路径：personal_sign 的消息会被 wallet 加前缀
     * {@code "\x19Ethereum Signed Message:\n" + len(msg) + msg}（防止把消息当 tx 数据签）。
     * SignatureUtils.ecrecoverPersonalSign 会处理这个前缀。</p>
     *
     * <p>合约钱包路径：拿 personalSign 后的 hash 调合约的 isValidSignature。
     * 注意必须传同样格式的 hash，否则合约验不过。</p>
     */
    private boolean verifySignature(String expectedAddress, String message, String signatureHex) {
        // 路径 1：EOA — 从签名直接 recover 地址
        try {
            String recovered = SignatureUtils.ecrecoverPersonalSign(message, signatureHex);
            if (AddressUtils.equals(recovered, expectedAddress)) return true;
        } catch (Exception e) {
            // recover 抛异常很常见（签名格式不对 / hash 算错），不算致命，继续走 1271 兜底
            log.debug("ECDSA recover failed: {}", e.getMessage());
        }

        // 路径 2：合约钱包 — 调地址背后合约的 isValidSignature
        // 如果该地址不是合约（链上 code 是空），eip1271.isValidSignature 直接返回 false
        byte[] hash = SignatureUtils.personalSignHash(message);
        return eip1271.isValidSignature(expectedAddress, hash, signatureHex);
    }
}
