package com.lulu.market.shared.indexer.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;

/**
 * 已索引区块的 hash 记录。供 reorg 检测使用。
 *
 * <p><b>用法：</b>
 * indexer 每完成一批扫描，记下"这批最后一个区块的 hash"。
 * 后台 ReorgHandler 周期性回查链上同一区块的 hash，不一致就触发回滚。</p>
 *
 * <p><b>JPA 联合主键：</b></p>
 * <ul>
 *   <li>{@code @IdClass(PK.class)}：声明用 PK 这个静态内部类作为复合主键</li>
 *   <li>实体本身字段加 {@code @Id}（chainId + blockNumber 各一）</li>
 *   <li>PK 类要 {@code implements Serializable} 且字段名/类型必须与实体里的 @Id 字段完全一致</li>
 *   <li>另一种写法是 {@code @EmbeddedId}，把主键字段独立成一个 @Embeddable 类。
 *       两种各有取舍：@IdClass 字段在主类直接可见，@EmbeddedId 字段集中</li>
 * </ul>
 *
 * <p><b>为什么不用单一自增 id：</b>
 * 我们查询的 key 就是 (chainId, blockNumber)，做联合主键即天然唯一索引，
 * 又能直接 {@code findById(new PK(...))} 查询。语义清晰。</p>
 */
@Entity
@Table(name = "indexed_blocks")
@IdClass(IndexedBlock.PK.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IndexedBlock {

    @Id
    @Column(name = "chain_id")
    private Integer chainId;

    @Id
    @Column(name = "block_number")
    private Long blockNumber;

    /** 该区块当时看到的 hash。后续比对用。 */
    @Column(name = "block_hash", nullable = false, length = 66)
    private String blockHash;

    @Column(name = "indexed_at")
    private Instant indexedAt;

    @PrePersist
    void onCreate() { this.indexedAt = Instant.now(); }

    /**
     * 复合主键的静态类。必须实现 Serializable + 重写 equals/hashCode（{@code @Data} 帮做了）。
     * 字段名和类型要和外层 @Id 字段对齐。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PK implements Serializable {
        private Integer chainId;
        private Long blockNumber;
    }
}
