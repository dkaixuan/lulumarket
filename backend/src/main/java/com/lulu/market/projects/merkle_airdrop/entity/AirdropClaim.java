package com.lulu.market.projects.merkle_airdrop.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * 链上 LLCAirDrop__Claimed 事件落库后的记录。
 *
 * <p>事件签名：{@code LLCAirDrop__Claimed(address account, uint256 amount)}</p>
 *
 * <p>幂等：(tx_hash, log_index) 唯一索引保证重复扫描不会重复入库。</p>
 */
@Entity
@Table(name = "airdrop_claims",
       uniqueConstraints = @UniqueConstraint(columnNames = {"tx_hash", "log_index"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AirdropClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 42)
    private String contract;

    /** 领取人地址 */
    @Column(nullable = false, length = 42)
    private String account;

    @Column(nullable = false, precision = 78, scale = 0)
    private BigInteger amount;

    @Column(name = "tx_hash", nullable = false, length = 66)
    private String txHash;

    @Column(name = "log_index", nullable = false)
    private Integer logIndex;

    @Column(name = "block_number", nullable = false)
    private Long blockNumber;

    @Column(name = "claimed_at")
    private Instant claimedAt;
}
