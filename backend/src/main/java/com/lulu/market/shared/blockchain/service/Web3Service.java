package com.lulu.market.shared.blockchain.service;

import com.lulu.market.shared.config.Web3Config;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthBlock;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;

import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * web3j RPC 调用的薄封装层。
 *
 * <p>为什么不直接在业务里用 {@code web3j.eth*().send()}：</p>
 * <ul>
 *   <li>统一异常包装（{@link IOException} 转更友好的类型）</li>
 *   <li>方便挂统一的重试 / 限流 / metrics</li>
 *   <li>未来切多 RPC 容灾、缓存、批量优化都集中在这一层</li>
 * </ul>
 *
 * <p>这个简化版只做最基本的封装，没有重试和多 RPC。生产建议加：</p>
 * <ul>
 *   <li>Resilience4j Retry（针对 IOException）</li>
 *   <li>RPC 池：主备节点 + 自动 failover</li>
 *   <li>请求级 metrics（Micrometer）</li>
 * </ul>
 *
 * <p><b>web3j 调用模式：</b>
 * 几乎所有 RPC 方法都返回 {@code Request<?, Response>}，需要 {@code .send()} 真正发起 HTTP。
 * 异步版本是 {@code .sendAsync()} 返回 CompletableFuture。本类一律走同步。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Web3Service {

    /** {@link Web3j} 是 web3j 库的核心客户端，由 {@link Web3Config#web3j()} bean 提供。 */
    private final Web3j web3j;
    private final Web3Config web3Config;

    /**
     * 当前最新区块号（latest，已上链但未必 finalized）。
     * 对应 RPC：{@code eth_blockNumber}
     */
    public BigInteger getBlockNumber() throws IOException {
        return web3j.ethBlockNumber().send().getBlockNumber();
    }

    /**
     * 取某区块的 hash。
     * 对应 RPC：{@code eth_getBlockByNumber(blockNumber, false)}（false 表示不要 transactions 详情，省带宽）。
     *
     * <p>indexer 用这个值做 reorg 检测：扫块时记下"看到的 hash"，
     * 后台再周期性回查"现在链上的 hash"，不一致即触发回滚。</p>
     *
     * @return 16 进制 hash 字符串；区块不存在或被 prune 时返回 null
     */
    public String getBlockHash(BigInteger blockNumber) throws IOException {
        EthBlock.Block block = web3j.ethGetBlockByNumber(
                DefaultBlockParameter.valueOf(blockNumber), false)
            .send()
            .getBlock();
        return block != null ? block.getHash() : null;
    }

    /**
     * 拉某合约 + 某区块范围的事件 logs（indexer 的核心依赖）。
     *
     * <p>对应 RPC：{@code eth_getLogs}。</p>
     *
     * <p><b>EthFilter 参数语义：</b></p>
     * <ul>
     *   <li>{@code fromBlock / toBlock}：闭区间 [from, to]</li>
     *   <li>{@code address}：合约地址（也支持地址数组）</li>
     *   <li>{@code topics}：每一项可是单值 / 数组（OR）/ null（不限）</li>
     * </ul>
     *
     * <p><b>topic 过滤逻辑：</b>
     * EthFilter 的 topics 是按位置匹配的：第一项匹配 topic[0]，第二项匹配 topic[1]，依此类推。
     * 这里我们用 {@code addOptionalTopics} 把多个 topic0 设置成 OR 关系（任一匹配即返回）。
     * 适合"一次拉这个合约的多种事件"。如果想精确过滤 indexed 参数，需要用 {@code addSingleTopic}
     * 或继续设置后续 position。</p>
     *
     * <p><b>注意 batch 大小：</b>
     * 一次拉太多区块可能被节点拒（"query returned more than 10000 results" 等）。
     * 调用方应该按 batchSize 切分（见各项目的 IndexerService）。</p>
     */
    public List<Log> getLogs(String contractAddress, BigInteger fromBlock, BigInteger toBlock,
                              List<String> topics) throws IOException {
        EthFilter filter = new EthFilter(
            DefaultBlockParameter.valueOf(fromBlock),
            DefaultBlockParameter.valueOf(toBlock),
            contractAddress);

        if (topics != null && !topics.isEmpty()) {
            // 多个 topic 之间是 OR 关系（topic0 任一命中即返回）
            // 节点会按 topic0 索引检索，性能很好
            filter.addOptionalTopics(topics.toArray(new String[0]));
        }

        EthLog ethLog = web3j.ethGetLogs(filter).send();
        if (ethLog.hasError()) {
            // 节点返回业务级错误（不是网络错误）
            throw new RuntimeException("getLogs error: " + ethLog.getError().getMessage());
        }

        // EthLog.LogResult 是个 union，区分 LogObject 和 Hash 两种返回
        // 我们只关心完整对象（LogObject），过滤掉 Hash 形式
        return ethLog.getLogs().stream()
            .filter(o -> o instanceof EthLog.LogObject)
            .map(o -> (Log) ((EthLog.LogObject) o))
            .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * 取地址的 transaction count（即下一笔交易应该用的 nonce）。
     *
     * <p>{@code DefaultBlockParameter.valueOf("pending")}：
     * 包含已进入 mempool 但未上链的 tx。比 "latest" 更准，避免 nonce 重复。</p>
     *
     * <p>对应 RPC：{@code eth_getTransactionCount}</p>
     */
    public BigInteger getTransactionCount(String address) throws IOException {
        return web3j.ethGetTransactionCount(address, DefaultBlockParameter.valueOf("pending"))
            .send()
            .getTransactionCount();
    }
}
