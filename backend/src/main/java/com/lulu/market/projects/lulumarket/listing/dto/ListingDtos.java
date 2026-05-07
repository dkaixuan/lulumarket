package com.lulu.market.projects.lulumarket.listing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigInteger;
import java.time.Instant;

public class ListingDtos {

    /**
     * 创建挂单请求：用户带着自己签名的 typed data 来
     */
    public record CreateListingRequest(
        @Pattern(regexp = "^0x[0-9a-fA-F]{40}$") @NotBlank String seller,
        @Pattern(regexp = "^0x[0-9a-fA-F]{40}$") @NotBlank String nftContract,
        @NotNull String tokenId,        // BigInteger 用 String 传输
        @Pattern(regexp = "^0x[0-9a-fA-F]{40}$") @NotBlank String priceToken,
        @NotNull String priceAmount,
        @NotBlank String salt,           // bytes32 hex
        @NotNull Instant expiresAt,
        @NotBlank String signature
    ) {
        public BigInteger tokenIdBigInt() { return new BigInteger(tokenId); }
        public BigInteger priceAmountBigInt() { return new BigInteger(priceAmount); }
    }

    public record ListingResponse(
        Long id,
        String listingHash,
        String seller,
        String nftContract,
        String tokenId,
        String priceToken,
        String priceAmount,
        String salt,
        String signature,
        Instant expiresAt,
        String status,
        Instant createdAt
    ) {}
}
