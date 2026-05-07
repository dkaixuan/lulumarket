package com.lulu.market.projects.lulumarket.order.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * 链上成交订单记录（由 Indexer 监听 OrderFilled 事件后入库）
 * 命名为 OrderRecord 避免和 java.util.Order 等概念冲突
 */
@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "listing_id")
    private Long listingId;

    @Column(name = "listing_hash", length = 66)
    private String listingHash;

    @Column(nullable = false, length = 42)
    private String buyer;

    @Column(nullable = false, length = 42)
    private String seller;

    @Column(name = "tx_hash", nullable = false, length = 66)
    private String txHash;

    @Column(name = "log_index", nullable = false)
    private Integer logIndex;

    @Column(name = "block_number", nullable = false)
    private Long blockNumber;

    @Column(name = "nft_contract", nullable = false, length = 42)
    private String nftContract;

    @Column(name = "token_id", nullable = false, precision = 78, scale = 0)
    private BigInteger tokenId;

    @Column(name = "price_token", length = 42)
    private String priceToken;

    @Column(name = "price_amount", nullable = false, precision = 78, scale = 0)
    private BigInteger priceAmount;

    @Column(name = "platform_fee", precision = 78, scale = 0)
    private BigInteger platformFee;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Status status;

    @Column(name = "created_at")
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
        if (this.status == null) this.status = Status.CONFIRMED;
    }

    public enum Status { PENDING, CONFIRMED, REORGED }
}
