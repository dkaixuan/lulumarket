package com.lulu.market.shared.auth.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.Instant;
import java.io.Serializable;

@Entity
@Table(name = "auth_nonces")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@IdClass(AuthNonce.PK.class)
public class AuthNonce {

    @Id
    @Column(length = 42)
    private String address;

    @Id
    @Column(length = 64)
    private String nonce;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private Boolean used = false;

    @Column(columnDefinition = "TEXT")
    private String message;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PK implements Serializable {
        private String address;
        private String nonce;
    }
}
