package com.lulu.market.projects.lulumarket.indexer.parser;

import org.web3j.crypto.Hash;

import java.nio.charset.StandardCharsets;

/**
 * 常用事件的 topic0（事件签名 keccak256 hash）
 */
public final class EventTopics {

    private EventTopics() {}

    /** ERC721 Transfer(address,address,uint256) */
    public static final String ERC721_TRANSFER =
        toTopic("Transfer(address,address,uint256)");

    /** ERC20 Transfer(address,address,uint256) - 与 ERC721 同 hash */
    public static final String ERC20_TRANSFER = ERC721_TRANSFER;

    /** LuLuMarketplace.ListingFilled(...) */
    public static final String LISTING_FILLED =
        toTopic("ListingFilled(bytes32,address,address,address,uint256,address,uint256,uint256)");

    /** LuLuMarketplace.ListingCancelled(bytes32,address) */
    public static final String LISTING_CANCELLED =
        toTopic("ListingCancelled(bytes32,address)");

    private static String toTopic(String signature) {
        return "0x" + bytesToHex(Hash.sha3(signature.getBytes(StandardCharsets.UTF_8)));
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
