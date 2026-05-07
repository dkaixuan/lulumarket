package com.lulu.market.projects.merkle_airdrop.dto;

import com.lulu.market.projects.merkle_airdrop.entity.AirdropClaim;
import lombok.Builder;
import lombok.Data;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;

public class MerkleAirdropDtos {

    /** 空投池信息（合约地址、root、剩余余额）。 */
    @Data
    @Builder
    public static class AirdropInfo {
        private String airdropContract;
        private String tokenContract;
        private String merkleRoot;        // 后端本地计算的 root
        private String onChainRoot;       // 链上读到的 root（用于自检）
        private BigInteger poolBalance;   // 空投池剩余 LLC
        private Integer allowlistSize;
    }

    /**
     * 单地址分配查询结果（用户连钱包后查自己能领多少）。
     */
    @Data
    @Builder
    public static class AllocationResponse {
        private String address;
        private BigInteger amount;
        private List<String> proof;       // hex 字符串数组
        private boolean claimed;          // 链上 hasClaimed 状态
    }

    /** 历史 claim 事件项。 */
    @Data
    @Builder
    public static class ClaimItem {
        private Long id;
        private String account;
        private BigInteger amount;
        private String txHash;
        private Long blockNumber;
        private Instant claimedAt;

        public static ClaimItem from(AirdropClaim c) {
            return ClaimItem.builder()
                .id(c.getId())
                .account(c.getAccount())
                .amount(c.getAmount())
                .txHash(c.getTxHash())
                .blockNumber(c.getBlockNumber())
                .claimedAt(c.getClaimedAt())
                .build();
        }
    }
}
