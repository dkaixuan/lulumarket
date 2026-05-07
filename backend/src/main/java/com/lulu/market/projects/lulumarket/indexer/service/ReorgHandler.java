package com.lulu.market.projects.lulumarket.indexer.service;

import com.lulu.market.projects.lulumarket.config.LulumarketProperties;
import com.lulu.market.shared.blockchain.service.Web3Service;
import com.lulu.market.shared.config.Web3Config;
import com.lulu.market.shared.indexer.entity.IndexedBlock;
import com.lulu.market.shared.indexer.repository.IndexedBlockRepository;
import com.lulu.market.shared.indexer.service.CursorService;
import com.lulu.market.projects.lulumarket.order.repository.OrderRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.List;

/**
 * Reorg（链重组）处理器
 *
 * <p>原理：</p>
 * <ol>
 *   <li>定期检查最近 N 个已索引区块的 hash 是否还和链上一致</li>
 *   <li>如果发现 hash 变了 → 链发生了 reorg → 已索引的事件可能不存在了</li>
 *   <li>处理：标记受影响的订单为 REORGED + 删除受影响的索引 + 回退游标重新扫描</li>
 * </ol>
 *
 * <p>实践中：</p>
 * <ul>
 *   <li>BlockScanner 用 SAFE_DEPTH 保证大多数情况下不会扫到会被 reorg 的区块</li>
 *   <li>ReorgHandler 是兜底机制，万一发生深度 reorg（比如 PoS finality 推迟），还能恢复</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReorgHandler {

    private final Web3Service web3Service;
    private final Web3Config web3Config;
    private final LulumarketProperties props;
    private final IndexedBlockRepository blockRepo;
    private final OrderRecordRepository orderRepo;
    private final CursorService cursorService;

    @Scheduled(fixedDelay = 60000)  // 每分钟检查一次
    public void checkReorg() {
        try {
            doCheck();
        } catch (Exception e) {
            log.error("Reorg check failed", e);
        }
    }

    private void doCheck() throws Exception {
        Integer chainId = web3Config.getChainId();

        // 取最近 20 个已索引区块
        List<IndexedBlock> recent = blockRepo.findRecentByChain(chainId, PageRequest.of(0, 20));

        for (IndexedBlock indexed : recent) {
            String currentHash = web3Service.getBlockHash(BigInteger.valueOf(indexed.getBlockNumber()));

            if (currentHash == null) {
                log.warn("Block {} not found on chain (might be pruned)", indexed.getBlockNumber());
                continue;
            }

            if (!currentHash.equalsIgnoreCase(indexed.getBlockHash())) {
                log.error("REORG DETECTED at block {}! indexed_hash={}, current_hash={}",
                    indexed.getBlockNumber(), indexed.getBlockHash(), currentHash);
                handleReorg(indexed.getBlockNumber());
                return;
            }
        }

        log.trace("Reorg check passed for {} recent blocks", recent.size());
    }

    @Transactional
    public void handleReorg(long reorgFromBlock) {
        Integer chainId = web3Config.getChainId();
        String marketContract = props.getContracts().getMarketplace().toLowerCase();

        // 1. 标记受影响的订单为 REORGED（保留记录但不算数）
        int affected = orderRepo.markReorgedFromBlock(reorgFromBlock);
        log.warn("Marked {} orders as REORGED from block {}", affected, reorgFromBlock);

        // 2. 删除受影响的区块索引
        blockRepo.deleteFromBlock(chainId, reorgFromBlock);

        // 3. 回退游标到 reorg 之前
        long rollbackTo = reorgFromBlock - 1;
        cursorService.rollbackCursor(chainId, marketContract, "marketplace-events", rollbackTo);

        log.warn("Cursor rolled back to block {}, indexer will rescan from {}",
            rollbackTo, reorgFromBlock);

        // TODO: 通知运维（Webhook / 邮件）
        // TODO: 如果有发钱业务，要回滚奖励
    }
}
