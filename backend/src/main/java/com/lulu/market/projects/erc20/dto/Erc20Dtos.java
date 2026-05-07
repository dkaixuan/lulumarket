package com.lulu.market.projects.erc20.dto;

import com.lulu.market.projects.erc20.entity.Erc20Event;
import lombok.Builder;
import lombok.Data;

import java.math.BigInteger;
import java.time.Instant;

/**
 * erc20 项目对外暴露的 DTO 集合（用容器类聚类相关 DTO，避免每个一个文件）。
 *
 * <p><b>为什么不直接返回 Entity：</b></p>
 * <ul>
 *   <li>Entity 字段会泄露内部细节（id、createdAt 等）</li>
 *   <li>Entity 在 Hibernate session 之外的 lazy 字段访问会抛 LazyInitializationException</li>
 *   <li>API 想演化时（增减字段）DTO 可以独立改，不影响 DB schema</li>
 * </ul>
 *
 * <p><b>BigInteger → JSON：</b>
 * Jackson 默认会把 BigInteger 序列化成 JSON number，但前端 JS 的 number 精度只有 2^53，
 * 而 uint256 能到 2^256。这里其实应该返回 String 才安全，但本项目本地 demo，
 * 数额小 + 前端用 {@code BigInt(string)} 转回，暂时兼容。生产应该改成 String。</p>
 */
public class Erc20Dtos {

    /** 代币基本信息（合约 view 函数 + 后端汇总）。 */
    @Data
    @Builder
    public static class TokenInfo {
        private String contract;
        private String name;
        private String symbol;
        private Integer decimals;
        private BigInteger totalSupply;
        private String owner;
    }

    /** 单地址余额查询响应。 */
    @Data
    @Builder
    public static class BalanceResponse {
        private String address;
        private BigInteger balance;
        private Integer decimals;
    }

    /**
     * 事件列表项。
     * 提供静态工厂 {@link #from(Erc20Event)} 把 Entity 投影成 DTO，
     * 比在 Controller 里写一堆 setter/builder 调用整洁。
     */
    @Data
    @Builder
    public static class EventItem {
        private Long id;
        private String type;
        private String fromAddress;
        private String toAddress;
        private BigInteger amount;
        private String txHash;
        private Long blockNumber;
        private Instant blockTime;

        public static EventItem from(Erc20Event e) {
            return EventItem.builder()
                .id(e.getId())
                .type(e.getEventType().name())
                .fromAddress(e.getFromAddress())
                .toAddress(e.getToAddress())
                .amount(e.getAmount())
                .txHash(e.getTxHash())
                .blockNumber(e.getBlockNumber())
                .blockTime(e.getBlockTime())
                .build();
        }
    }
}
