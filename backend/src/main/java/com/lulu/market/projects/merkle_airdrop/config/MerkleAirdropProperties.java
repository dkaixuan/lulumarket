package com.lulu.market.projects.merkle_airdrop.config;

import com.lulu.market.shared.config.Web3Config;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * merkle-airdrop 项目专属配置。
 *
 * <p><b>对应 application.yml 段：</b></p>
 * <pre>
 * web3:
 *   projects:
 *     merkle-airdrop:
 *       contracts:
 *         airdrop: 0x...        # LLCAirDrop 合约地址（部署后回填）
 *         lulu-coin: 0x...      # 这个项目独立的 LuLuCoin（不与 lulumarket 共用）
 *       allowlist:
 *         - address: "0x70997..."
 *           amount: "5000000000000000000"
 *         - address: ...
 *       indexer:
 *         enabled: true
 *         safe-depth: 2
 * </pre>
 *
 * <p><b>allowlist：</b>
 * 后端启动时会基于这个列表构建 Merkle 树，并在日志里打印 root（拷到合约 .env 用于部署）。
 * 列表里的每个 (address, amount) 都是该地址可领取的额度。</p>
 */
@Configuration
@ConfigurationProperties(prefix = "web3.projects.merkle-airdrop")
@Data
public class MerkleAirdropProperties {

    private Contracts contracts = new Contracts();
    private Web3Config.IndexerSettings indexer = new Web3Config.IndexerSettings();
    private List<Allocation> allowlist = new ArrayList<>();

    @Data
    public static class Contracts {
        /** LLCAirDrop 合约地址（部署后回填） */
        private String airdrop;
        /** 该项目独立部署的 LuLuCoin 合约地址 */
        private String luluCoin;
    }

    /**
     * 单个白名单项。
     * amount 用 String 而不是 BigInteger 是因为 yaml 里的大数字会被解析成科学计数法字符串，
     * 用 String 接收最稳，使用时再转成 BigInteger。
     */
    @Data
    public static class Allocation {
        private String address;
        private String amount;

        public BigInteger amountAsBigInt() {
            return new BigInteger(amount);
        }
    }
}
