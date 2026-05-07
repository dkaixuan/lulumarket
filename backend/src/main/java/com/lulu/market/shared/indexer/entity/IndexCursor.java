package com.lulu.market.shared.indexer.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * 索引器游标。记录"每个 chain × 合约 × 任务" 的扫块进度。
 *
 * <p><b>表关键字段：</b></p>
 * <ul>
 *   <li>{@code chainId / contractAddress / cursorName}：联合唯一键，作为业务主键</li>
 *   <li>{@code lastBlock}：已经处理完的最后一个区块号（下次从 lastBlock+1 开始扫）</li>
 *   <li>{@code lastBlockHash}：lastBlock 的 hash，用于 reorg 检测</li>
 * </ul>
 *
 * <p><b>为什么 cursorName 要存：</b>
 * 一个合约可能跑多种扫描任务（事件 A 扫一份、事件 B 扫另一份，进度可以不同），
 * 用 cursorName 在同一合约下区分。</p>
 *
 * <p><b>为什么 contractAddress nullable：</b>
 * 兼容"只按 chain 扫"的场景（不限定合约），不过项目里目前都给具体合约扫。</p>
 *
 * <p><b>{@code @PrePersist / @PreUpdate}：</b>
 * JPA 生命周期钩子。每次 insert / update 前自动更新 updatedAt 时间戳。
 * 类似 Spring Data 的 {@code @LastModifiedDate}，但不需要额外 @EnableJpaAuditing。</p>
 */
@Entity
@Table(name = "index_cursors",
       uniqueConstraints = @UniqueConstraint(columnNames = {"chain_id", "contract_address", "cursor_name"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IndexCursor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chain_id", nullable = false)
    private Integer chainId;

    /** 合约地址（小写存储）。null 表示不区分合约（按 chain 整体扫）。 */
    @Column(name = "contract_address", length = 42)
    private String contractAddress;

    /** 任务名，比如 "marketplace-events" / "erc20-events"，区分同合约的多任务。 */
    @Column(name = "cursor_name", nullable = false, length = 50)
    private String cursorName;

    /** 已处理的最后一个区块号。下次扫从 lastBlock+1 开始。 */
    @Column(name = "last_block", nullable = false)
    private Long lastBlock;

    /** lastBlock 当时看到的 hash；reorg 时用于回查。 */
    @Column(name = "last_block_hash", length = 66)
    private String lastBlockHash;

    @Column(name = "updated_at")
    private Instant updatedAt;

    /** JPA 生命周期钩子：每次写库前自动更新时间戳。 */
    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}
