package com.lulu.market.shared.auth.service;

import com.lulu.market.shared.common.util.AddressUtils;
import com.lulu.market.shared.config.Web3Config;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * 按 EIP-4361 规范拼装 Sign-In with Ethereum 消息文本。
 *
 * <p><b>规范模板：</b></p>
 * <pre>
 * {domain} wants you to sign in with your Ethereum account:
 * {address}              ← 必须是 EIP-55 校验和地址（混合大小写）
 *
 * {statement}            ← 人类可读说明，提示用户在签什么
 *
 * URI: {uri}
 * Version: 1
 * Chain ID: {chainId}
 * Nonce: {nonce}
 * Issued At: {issuedAt}
 * Expiration Time: {expirationTime}
 * </pre>
 *
 * <p><b>每个字段为什么需要：</b></p>
 * <ul>
 *   <li>{@code domain} + {@code uri}：绑定到具体站点。
 *       防 phishing：在 fake.com 签的名拿不到 real.com 登录</li>
 *   <li>{@code chainId}：明确这条登录消息属于哪条链</li>
 *   <li>{@code nonce}：随机一次性值，防重放</li>
 *   <li>{@code issuedAt} + {@code expirationTime}：限制签名有效窗口</li>
 *   <li>{@code statement}：让用户明白"我在签什么"。
 *       <b>关键文案</b>："This signature does not authorize any transaction and costs no gas"
 *       告知用户签名不会扣钱，否则有人会以为登录要付 gas</li>
 * </ul>
 *
 * <p><b>地址用 EIP-55 校验和的原因：</b>
 * 钱包通常会显示混合大小写地址。如果消息里的地址和钱包显示的不一致，
 * 用户会困惑。统一用 checksum 形式最稳妥。</p>
 *
 * <p><b>消息文本一字不差很重要：</b>
 * 验签时必须用同一份消息原文。只要多/少一个换行/空格，hash 就完全不同。
 * 所以 {@link NonceService} 把消息存了下来，verify 直接拿存好的，避免重新拼出错。</p>
 */
@Service
@RequiredArgsConstructor
public class SiweMessageBuilder {

    /** 给用户看的说明文字。让用户清楚自己在签什么、不会被扣钱。 */
    private static final String STATEMENT =
        "Sign this message to log in to LuLuMarket. This signature does not authorize any transaction and costs no gas.";

    private final Web3Config web3Config;

    @Value("${siwe.domain:localhost:3000}")
    private String domain;

    @Value("${siwe.uri:http://localhost:3000}")
    private String uri;

    @Value("${siwe.expiration-minutes:10}")
    private long expirationMinutes;

    /**
     * 拼接完整 EIP-4361 消息。
     *
     * @param address  用户钱包地址（小写或带校验和均可，内部会归一化）
     * @param nonce    NonceService 生成的随机串
     * @param issuedAt 签发时刻；Expiration Time = issuedAt + expirationMinutes
     */
    public String build(String address, String nonce, Instant issuedAt) {
        // 把地址转成 EIP-55 校验和格式（混合大小写，钱包常见显示形式）
        String checksum = AddressUtils.toChecksum(address);
        Instant expiresAt = issuedAt.plus(Duration.ofMinutes(expirationMinutes));
        // 用 \n 显式分行，与规范严格一致（不要靠平台默认换行符）
        return String.join("\n",
            domain + " wants you to sign in with your Ethereum account:",
            checksum,
            "",
            STATEMENT,
            "",
            "URI: " + uri,
            "Version: 1",
            "Chain ID: " + web3Config.getChainId(),
            "Nonce: " + nonce,
            "Issued At: " + DateTimeFormatter.ISO_INSTANT.format(issuedAt),
            "Expiration Time: " + DateTimeFormatter.ISO_INSTANT.format(expiresAt)
        );
    }

    /** Nonce 表的过期时间用这个。 */
    public Duration messageTtl() {
        return Duration.ofMinutes(expirationMinutes);
    }
}
