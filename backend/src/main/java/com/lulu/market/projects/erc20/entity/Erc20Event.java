package com.lulu.market.projects.erc20.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigInteger;
import java.time.Instant;

/**
 * ERC20 事件历史。
 *
 * <p><b>设计选择：监听 Transfer，而不是自定义 Mint/Burn 事件。</b></p>
 *
 * <p>ERC20 标准的 {@code Transfer(address from, address to, uint256 amount)} 在以下三种情况都会触发：</p>
 * <ul>
 *   <li>{@code from = 0x0000...} → 这一笔是铸造（凭空增发），归类为 MINT</li>
 *   <li>{@code to   = 0x0000...} → 这一笔是销毁，归类为 BURN</li>
 *   <li>其他 → 普通转账，归类为 TRANSFER</li>
 * </ul>
 *
 * <p>这样一个事件订阅就能覆盖三种业务，且不依赖具体合约自定义事件，对任何 ERC20 都通用。
 * （LuLuCoin 合约里另外定义的 {@code Mint(uint256)/Burn(uint256)} 事件被有意忽略，因为信息更少：
 * 没有 from/to 地址，只有金额。）</p>
 *
 * <p><b>幂等保护：</b>{@code (tx_hash, log_index)} 联合唯一索引（见 V4__erc20.sql）。
 * indexer 即使重复扫到同一条 log，第二次 insert 会被 DB 拒绝（{@link org.springframework.dao.DataIntegrityViolationException}），
 * Parser 里 catch 住即可。这是分布式数据系统的"至少一次 + 幂等"经典处理。</p>
 *
 * <p><b>JPA 注解速查（Java 视角）：</b></p>
 * <ul>
 *   <li>{@code @Entity} = 这是个 JPA 实体，对应一张表</li>
 *   <li>{@code @Table(uniqueConstraints=...)} = 表级约束，由 schema 工具创建（这里实际由 Flyway SQL 创建）</li>
 *   <li>{@code @Id} + {@code @GeneratedValue(IDENTITY)} = 主键，DB 自增</li>
 *   <li>{@code @Column(precision=78, scale=0)} = NUMERIC(78,0)，能装下 uint256（2^256-1 = 78 位十进制）</li>
 *   <li>{@code @Enumerated(STRING)} = 枚举存字符串（"MINT"），不是 ordinal int。后者新增枚举会错位</li>
 * </ul>
 */
@Entity
@Table(name = "erc20_events", uniqueConstraints = @UniqueConstraint(columnNames = {"tx_hash", "log_index"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Erc20Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ERC20 合约地址（小写存储，查询时配合 LOWER() 做不区分大小写匹配） */
    @Column(nullable = false, length = 42)
    private String contract;

    /**
     * 事件分类。{@code @Enumerated(STRING)} 关键——存字符串而不是序号。
     * 否则后续在枚举中间插入新值会让历史数据错位。
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 10)
    private Type eventType;

    /** Transfer.from（小写）。MINT 时是 0x0000...，BURN 时是 owner，TRANSFER 时是发送方。 */
    @Column(name = "from_address", nullable = false, length = 42)
    private String fromAddress;

    /** Transfer.to（小写）。MINT 时是接收方，BURN 时是 0x0000...，TRANSFER 时是接收方。 */
    @Column(name = "to_address", nullable = false, length = 42)
    private String toAddress;

    /**
     * 金额，最小单位（wei 等价物）。NUMERIC(78,0) 装得下 uint256 范围。
     * Java 端用 BigInteger，能与 Solidity 的 uint256 一一对应。
     */
    @Column(nullable = false, precision = 78, scale = 0)
    private BigInteger amount;

    /** 交易 hash（66 字符 = 0x + 64 hex），与 logIndex 联合唯一保证幂等。 */
    @Column(name = "tx_hash", nullable = false, length = 66)
    private String txHash;

    /** 该 log 在 tx 内的序号；同一笔 tx 可能 emit 多条事件。 */
    @Column(name = "log_index", nullable = false)
    private Integer logIndex;

    @Column(name = "block_number", nullable = false)
    private Long blockNumber;

    /** 区块时间戳，可空（indexer 可以选择不查每个区块的时间以省 RPC）。 */
    @Column(name = "block_time")
    private Instant blockTime;

    @Column(name = "created_at")
    private Instant createdAt;

    /**
     * Transfer 事件的三种语义分类。
     * 用枚举而不是字符串常量是为了类型安全 + Switch 穷尽性检查。
     */
    public enum Type { MINT, BURN, TRANSFER }
}
