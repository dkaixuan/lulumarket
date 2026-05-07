package com.lulu.market.projects.lulumarket.nft.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

@Entity
@Table(name = "nfts", uniqueConstraints = @UniqueConstraint(columnNames = {"contract", "token_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Nft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 42)
    private String contract;

    @Column(name = "token_id", nullable = false, precision = 78, scale = 0)
    private BigInteger tokenId;

    @Column(nullable = false, length = 42)
    private String owner;

    private String name;
    private String description;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "metadata_uri")
    private String metadataUri;

    @Column(columnDefinition = "jsonb")
    private String attributes;

    @Column(name = "last_updated")
    private Instant lastUpdated;
}
