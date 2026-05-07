package com.lulu.market.projects.erc20.config;

import com.lulu.market.shared.config.Web3Config;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * erc20 项目专属配置（合约地址 + indexer 参数）。
 *
 * <p><b>对应 application.yml 段：</b></p>
 * <pre>
 * web3:
 *   projects:
 *     erc20:
 *       contracts:
 *         lulu-coin: 0x...
 *       indexer:
 *         enabled: true
 *         safe-depth: 2
 * </pre>
 *
 * <p><b>Spring Boot 配置绑定原理：</b>
 * {@code @ConfigurationProperties(prefix = "web3.projects.erc20")} 会让 Spring 在容器启动时
 * 自动把 application.yml 里 {@code web3.projects.erc20.*} 段绑到这个 bean 的字段上。
 * 字段名 → yaml key 的映射规则是 camelCase ↔ kebab-case：{@code luluCoin ↔ lulu-coin}。</p>
 *
 * <p><b>Java 视角：</b>相当于 Spring 的"类型安全 @Value"，比逐个字段 {@code @Value("${...}")} 注入清爽。</p>
 *
 * <p><b>使用方式：</b>在需要的地方直接 {@code @Autowired} / 构造器注入即可。</p>
 *
 * @see com.lulu.market.shared.config.Web3Config.IndexerSettings 通用 indexer 参数（safe-depth / batch-size / scan-interval）
 */
@Configuration
@ConfigurationProperties(prefix = "web3.projects.erc20")
@Data
public class Erc20Properties {

    /** 合约地址（从 yaml 读，部署后回填） */
    private Contracts contracts = new Contracts();

    /** indexer 扫块参数；复用 shared 里的通用结构 */
    private Web3Config.IndexerSettings indexer = new Web3Config.IndexerSettings();

    /**
     * 嵌套类对应 yaml 的子段。注意字段名 luluCoin 对应 yaml 的 lulu-coin。
     */
    @Data
    public static class Contracts {
        private String luluCoin;
    }
}
