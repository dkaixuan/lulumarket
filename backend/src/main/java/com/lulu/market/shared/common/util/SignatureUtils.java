package com.lulu.market.shared.common.util;

import org.web3j.crypto.Hash;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 以太坊签名工具
 *
 * <p>核心：从签名 (r, s, v) 恢复出签名者地址（ECDSA recover）</p>
 *
 * <p>两种常见签名场景：</p>
 * <ul>
 *   <li>personal_sign：用户在 MetaMask 看到的"普通文字签名"，前面会加 EIP-191 前缀</li>
 *   <li>EIP-712 typed data：结构化数据签名（挂单、Permit 等用这个）</li>
 * </ul>
 */
public final class SignatureUtils {

    private SignatureUtils() {}

    /**
     * 验证 personal_sign 类签名（SIWE 登录用）。
     * 钱包对消息加上 EIP-191 前缀 "\x19Ethereum Signed Message:\n{len}{message}" 后哈希签名。
     *
     * @param message       原始消息
     * @param signatureHex  钱包签名（hex 字符串）
     * @return  恢复出的签名者地址（小写带 0x 前缀）
     */
    public static String ecrecoverPersonalSign(String message, String signatureHex) {
        return ecrecoverFromHash(personalSignHash(message), signatureHex);
    }

    /** Compute the EIP-191 personal_sign hash (also used for EIP-1271 fallback). */
    public static byte[] personalSignHash(String message) {
        byte[] msgBytes = message.getBytes(StandardCharsets.UTF_8);
        byte[] prefix = ("Ethereum Signed Message:\n" + msgBytes.length).getBytes(StandardCharsets.UTF_8);
        return Hash.sha3(concat(prefix, msgBytes));
    }

    /**
     * 已知 hash 的签名恢复（EIP-712 用，EIP-712 自己已经把前缀和结构哈希算好了）。
     */
    public static String ecrecoverFromHash(byte[] hash, String signatureHex) {
        byte[] sig = Numeric.hexStringToByteArray(signatureHex);
        if (sig.length != 65) {
            throw new IllegalArgumentException("Signature must be 65 bytes, got " + sig.length);
        }

        byte[] r = Arrays.copyOfRange(sig, 0, 32);
        byte[] s = Arrays.copyOfRange(sig, 32, 64);
        byte v = sig[64];
        // 处理新旧 v 编码（27/28 vs 0/1）
        if (v < 27) v += 27;

        Sign.SignatureData data = new Sign.SignatureData(v, r, s);

        try {
            BigInteger publicKey = Sign.signedMessageHashToKey(hash, data);
            return "0x" + Keys.getAddress(publicKey);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to recover address from signature", e);
        }
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] result = new byte[a.length + b.length];
        System.arraycopy(a, 0, result, 0, a.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }
}
