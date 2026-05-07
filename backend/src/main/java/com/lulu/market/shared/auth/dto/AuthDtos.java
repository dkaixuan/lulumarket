package com.lulu.market.shared.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class AuthDtos {

    public record NonceResponse(String nonce, String message) {}

    public record VerifyRequest(
        @Pattern(regexp = "^0x[0-9a-fA-F]{40}$") @NotBlank String address,
        @NotBlank String nonce,
        @NotBlank String signature
    ) {}

    public record TokenResponse(String token, String refreshToken, String address, long expiresAt) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}
}
