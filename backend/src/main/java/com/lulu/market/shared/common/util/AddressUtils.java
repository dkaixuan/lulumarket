package com.lulu.market.shared.common.util;

import org.web3j.crypto.Keys;

import java.util.regex.Pattern;

/**
 * 以太坊地址工具类
 */
public final class AddressUtils {

    private static final Pattern ADDRESS_PATTERN = Pattern.compile("^0x[0-9a-fA-F]{40}$");
    private static final Pattern ALL_LOWER = Pattern.compile("^0x[0-9a-f]{40}$");
    private static final Pattern ALL_UPPER = Pattern.compile("^0x[0-9A-F]{40}$");

    private AddressUtils() {}

    public static boolean isValid(String address) {
        return address != null && ADDRESS_PATTERN.matcher(address).matches();
    }

    /**
     * EIP-55 校验：地址必须是 (a) 全小写 (b) 全大写 (c) 合法的混合大小写校验和
     * 真混合大小写但校验和错的地址直接拒。
     */
    public static boolean isValidWithChecksum(String address) {
        if (!isValid(address)) return false;
        if (ALL_LOWER.matcher(address).matches()) return true;
        if (ALL_UPPER.matcher(address).matches()) return true;
        return Keys.toChecksumAddress(address.toLowerCase()).equals(address);
    }

    public static String toChecksum(String address) {
        if (!isValid(address)) throw new IllegalArgumentException("Invalid address: " + address);
        return Keys.toChecksumAddress(address.toLowerCase());
    }

    public static String normalize(String address) {
        if (!isValidWithChecksum(address)) {
            throw new IllegalArgumentException("Invalid address (failed EIP-55 checksum): " + address);
        }
        return address.toLowerCase();
    }

    public static boolean equals(String a, String b) {
        if (a == null || b == null) return false;
        return a.equalsIgnoreCase(b);
    }
}
