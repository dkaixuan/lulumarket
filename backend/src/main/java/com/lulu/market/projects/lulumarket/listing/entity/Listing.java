package com.lulu.market.projects.lulumarket.listing.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

@Entity
@Table(name = "listings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Listing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "listing_hash", nullable = false, unique = true, length = 66)
    private String listingHash;

    @Column(nullable = false, length = 42)
    private String seller;

    @Column(name = "nft_contract", nullable = false, length = 42)
    private String nftContract;

    @Column(name = "token_id", nullable = false, precision = 78, scale = 0)
    private BigInteger tokenId;

    @Column(name = "price_token", nullable = false, length = 42)
    private String priceToken;

    @Column(name = "price_amount", nullable = false, precision = 78, scale = 0)
    private BigInteger priceAmount;

    @Column(nullable = false, length = 66)
    private String salt;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String signature;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Status status;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) this.status = Status.ACTIVE;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public enum Status {
        ACTIVE, FILLED, CANCELLED, EXPIRED
    }
}
