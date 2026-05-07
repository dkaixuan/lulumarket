package com.lulu.market.projects.erc20.indexer;

import com.lulu.market.projects.erc20.config.Erc20Properties;
import com.lulu.market.shared.blockchain.service.Web3Service;
import com.lulu.market.shared.config.Web3Config;
import com.lulu.market.shared.indexer.entity.IndexedBlock;
import com.lulu.market.shared.indexer.repository.IndexedBlockRepository;
import com.lulu.market.shared.indexer.service.CursorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.util.Comparator;
import java.util.List;

/**
 * ERC20 项目的链上事件扫块器。
 *
 * <p><b>为什么扫块而不是 WebSocket 订阅：</b></p>
 * <ol>
 *   <li><b>可靠性</b>：扫块自带断点续传（游标），断网或重启都能从上次结束的地方继续</li>
 *   <li><b>可重放</b>：游标回退即可重扫历史，做数据修复 / reorg 处理</li>
 *   <li><b>简单</b>：无连接状态，pull 模式不需要心跳</li>
 *   <li><b>缺点</b>：有延迟（取决于扫描周期），不适合需要毫秒级反应的场景</li>
 * </ol>
 *
 * <p><b>核心循环（每隔 {@code scanIntervalMs} 触发）：</b></p>
 * <pre>
 * 1. 从游标读取 lastProcessedBlock
 * 2. 拉链上当前 head block
 * 3. 算 safeBlock = head - safeDepth（避开可能 reorg 的尾部）
 * 4. 拉 [lastProcessed+1, min(lastProcessed+batchSize, safeBlock)] 这段 logs
 * 5. 在事务内：解析每条 log → 写实体 + 更新游标 + 记录该批最后一个 block 的 hash
 * </pre>
 *
 * <p><b>safe-depth 的作用：</b>
 * 链尾 N 个区块可能因为分叉重组（reorg）而被回滚。指定 {@code safeDepth} 大于实际 reorg 深度，
 * 就保证我们扫的事件在 finality 范围内。本地 anvil 不会自然 reorg，{@code safeDepth=2} 够；
 * 主网保守一点用 12～32。</p>
 *
 * <p><b>批处理 vs 单块：</b>
 * 一次拉 {@code batchSize} 个区块的 logs，比逐块快 10x+（少很多 RPC round-trip）。
 * 太大会撑爆响应（节点会拒绝），200~1000 是常见值。</p>
 *
 * <p><b>为什么需要 IndexedBlock 表存 block hash：</b>
 * 后续的 reorg 检查器会比较"我们当时看到的 block hash"和"现在链上的 block hash"，
 * 不一致就触发回滚。这里只是被动写入"批次结束时这个 block 的 hash"，
 * 真正的检查由 lulumarket 的 ReorgHandler 负责（erc20 项目暂时没单独的 reorg handler）。</p>
 *
 * <p><b>与 lulumarket 的 BlockScannerService 同构：</b>
 * 复用同一份 {@link CursorService} / {@link IndexedBlockRepository} / {@link Web3Service}，
 * 只是 cursor name 不同（{@code erc20-events} vs {@code marketplace-events}），
 * 监听的合约地址和事件 topic 不同。这就是 shared/ + projects/ 分层的好处。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Erc20IndexerService {

    /** 游标名（同一合约 + 同一 chainId 下区分多种扫描任务的 key） */
    private static final String CURSOR_NAME = "erc20-events";

    /** keccak256("Transfer(address,address,uint256)")。这是 ERC20/ERC721 通用的 Transfer topic0。 */
    private static final String TRANSFER_TOPIC =
        "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";

    private final Web3Service web3Service;
    private final Web3Config web3Config;
    private final Erc20Properties props;
    private final CursorService cursorService;
    private final IndexedBlockRepository blockRepo;
    private final Erc20EventParser parser;

    /**
     * 用 {@link TransactionTemplate} 而不是 {@code @Transactional}，因为：
     * 我们想精确控制事务范围（只包"处理 logs + 更新游标"这一段，
     * 而不是整个 doScan 方法 — 否则连 RPC 调用都进事务，会持有 DB 连接很久）。
     */
    @Autowired
    private TransactionTemplate txTemplate;

    /**
     * Spring 定时任务。{@code @EnableScheduling} 在 {@code LuLuMarketApplication} 上已开启。
     * fixedDelay = 上一次执行结束后等多久再启动下一次（vs fixedRate = 不等结束按周期触发）。
     * 用 fixedDelay 更安全，避免上次没扫完下次就来。
     */
    @Scheduled(fixedDelayString = "${web3.projects.erc20.indexer.scan-interval-ms:5000}")
    public void scan() {
        if (!props.getIndexer().isEnabled()) return;

        // 合约地址未配置就不扫，避免对零地址发 RPC 浪费
        if (props.getContracts().getLuluCoin() == null
            || props.getContracts().getLuluCoin().equals("0x0000000000000000000000000000000000000000")) {
            return;
        }
        try {
            doScan();
        } catch (Exception e) {
            // 不重抛 — 让定时器下次再试。typical pattern：
            // RPC 抖动 / DB 死锁等都是临时问题，不应该让 scheduler 停摆
            log.error("Erc20Indexer failed", e);
        }
    }

    private void doScan() throws Exception {
        Integer chainId = web3Config.getChainId();
        String contract = props.getContracts().getLuluCoin().toLowerCase();
        int safeDepth = props.getIndexer().getSafeDepth();
        int batchSize = props.getIndexer().getBatchSize();

        BigInteger currentBlock = web3Service.getBlockNumber();
        BigInteger safeBlock = currentBlock.subtract(BigInteger.valueOf(safeDepth));

        // 从 DB 读上次扫到哪了
        long lastProcessed = cursorService.getCursor(chainId, contract, CURSOR_NAME);
        BigInteger fromBlock = BigInteger.valueOf(lastProcessed + 1);

        // safeBlock 还没追上 fromBlock → 等下个轮次（链没出新块或 safeDepth 还没满足）
        if (fromBlock.compareTo(safeBlock) > 0) return;

        // toBlock = min(fromBlock + batchSize - 1, safeBlock)
        // 这一批要扫的最大区块数受 batchSize 限制，且不能越过 safeBlock
        BigInteger toBlock = fromBlock.add(BigInteger.valueOf(batchSize - 1)).min(safeBlock);

        log.info("[erc20] Scanning blocks [{}, {}] (head={})", fromBlock, toBlock, currentBlock);

        // 一次 RPC 拉这一批所有 ERC20 Transfer logs
        // EthFilter 内部会按 topic0 过滤
        List<Log> logs = web3Service.getLogs(
            contract, fromBlock, toBlock,
            List.of(TRANSFER_TOPIC));

        // 必须按 (blockNumber, logIndex) 排序保证因果顺序
        // 同区块多笔 tx、同 tx 多个 log 都用 logIndex 区分
        logs.sort(Comparator.comparing(Log::getBlockNumber).thenComparing(Log::getLogIndex));

        // lambda 引用外部局部变量必须 final（或 effectively final）
        final BigInteger finalToBlock = toBlock;

        // 事务内做三件事：处理 logs / 写 IndexedBlock / 推进游标
        // 这三步必须 ACID 在一起，否则崩溃会导致事件丢失或游标错位
        txTemplate.executeWithoutResult(status -> {
            for (Log eventLog : logs) {
                parser.parseTransfer(eventLog);
            }

            try {
                // 记录这一批最后一个 block 的 hash，给 reorg 检测用
                String blockHash = web3Service.getBlockHash(finalToBlock);
                blockRepo.save(IndexedBlock.builder()
                    .chainId(chainId)
                    .blockNumber(finalToBlock.longValue())
                    .blockHash(blockHash)
                    .build());

                // 推进游标：下一轮从 finalToBlock + 1 开始
                cursorService.updateCursor(chainId, contract, CURSOR_NAME,
                    finalToBlock.longValue(), blockHash);
            } catch (Exception e) {
                // 事务里抛 unchecked 才会触发回滚
                throw new RuntimeException(e);
            }
        });

        log.info("[erc20] Indexed {} Transfer events in [{}, {}]", logs.size(), fromBlock, toBlock);
    }
}
