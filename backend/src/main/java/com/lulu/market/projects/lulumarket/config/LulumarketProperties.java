package com.lulu.market.projects.lulumarket.config;

import com.lulu.market.shared.config.Web3Config;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * lulumarket 项目专属配置：合约地址 + indexer 参数。
 * 配置前缀：web3.projects.lulumarket
 */
@Configuration
@ConfigurationProperties(prefix = "web3.projects.lulumarket")
@Data
public class LulumarketProperties {

    private Contracts contracts = new Contracts();
    private Web3Config.IndexerSettings indexer = new Web3Config.IndexerSettings();

    @Data
    public static class Contracts {
        private String luluCoin;
        private String luluNft;
        private String marketplace;
    }
}
