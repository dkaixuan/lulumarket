package com.lulu.market.shared.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;

import java.util.List;

/**
 * 链级共享配置：chainId / RPC / Web3j 客户端。
 * 项目级合约地址和 indexer 参数请放到各自的 *Properties 类（如 LulumarketProperties / Erc20Properties）。
 */
@Configuration
@ConfigurationProperties(prefix = "web3")
@Data
public class Web3Config {

    private Integer chainId;
    private List<String> rpcUrls;
    private String wsUrl;

    @Bean
    public Web3j web3j() {
        return Web3j.build(new HttpService(rpcUrls.get(0)));
    }

    /** 通用 indexer 参数（每个项目可以单独覆盖） */
    @Data
    public static class IndexerSettings {
        private boolean enabled = true;
        private int safeDepth = 12;
        private int batchSize = 200;
        private long scanIntervalMs = 5000;
    }
}
