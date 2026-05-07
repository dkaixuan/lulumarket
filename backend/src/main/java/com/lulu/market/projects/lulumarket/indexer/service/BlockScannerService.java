package com.lulu.market.projects.lulumarket.indexer.service;

import com.lulu.market.projects.lulumarket.config.LulumarketProperties;
import com.lulu.market.shared.blockchain.service.Web3Service;
import com.lulu.market.shared.config.Web3Config;
import com.lulu.market.shared.indexer.entity.IndexedBlock;
import com.lulu.market.shared.indexer.service.CursorService;
import com.lulu.market.projects.lulumarket.indexer.parser.Erc721EventParser;
import com.lulu.market.projects.lulumarket.indexer.parser.EventTopics;
import com.lulu.market.projects.lulumarket.indexer.parser.MarketEventParser;
import com.lulu.market.shared.indexer.repository.IndexedBlockRepository;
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
 * 链上事件扫块器（生产级 Indexer 核心）
 *
 * <p><b>核心设计原则：</b></p>
 * <ol>
 *   <li><b>扫块 + 游标</b>：始终从已处理的最后一个区块继续，断点续传</li>
 *   <li><b>SAFE_DEPTH</b>：只扫已经被 N 个区块确认的，避免 reorg 损失</li>
 *   <li><b>批处理</b>：一次拉一批 logs，比逐区块快 10x+</li>
 *   <li><b>幂等</b>：DB 唯一索引保证重复扫描同一事件不会脏数据</li>
 *   <li><b>事务</b>：处理 logs + 更新游标在同一事务里</li>
 * </ol>
 *
 * <p>对比 WebSocket 推送：扫块更可靠（自己控制进度，可重放，断网无影响）</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BlockScannerService {

    private static final String CURSOR_NAME = "marketplace-events";

    private final Web3Service web3Service;
    private final Web3Config web3Config;
    private final LulumarketProperties props;
    private final CursorService cursorService;
    private final IndexedBlockRepository blockRepo;
    private final MarketEventParser marketParser;
    private final Erc721EventParser erc721Parser;

    @Autowired
    private TransactionTemplate txTemplate;

    @Scheduled(fixedDelayString = "${web3.projects.lulumarket.indexer.scan-interval-ms:5000}")
    public void scan() {
        if (!props.getIndexer().isEnabled()) return;

        try {
            doScan();
        } catch (Exception e) {
            log.error("BlockScanner failed", e);
            // 不抛异常，下次定时再试
        }
    }

    private void doScan() throws Exception {
        Integer chainId = web3Config.getChainId();
        String marketContract = props.getContracts().getMarketplace().toLowerCase();
        int safeDepth = props.getIndexer().getSafeDepth();
        int batchSize = props.getIndexer().getBatchSize();

        BigInteger currentBlock = web3Service.getBlockNumber();
        BigInteger safeBlock = currentBlock.subtract(BigInteger.valueOf(safeDepth));

        long lastProcessed = cursorService.getCursor(chainId, marketContract, CURSOR_NAME);
        BigInteger fromBlock = BigInteger.valueOf(lastProcessed + 1);

        if (fromBlock.compareTo(safeBlock) > 0) {
            log.trace("No new safe blocks. last={}, current={}", lastProcessed, currentBlock);
            return;
        }

        BigInteger toBlock = fromBlock.add(BigInteger.valueOf(batchSize - 1)).min(safeBlock);

        log.info("Scanning blocks [{}, {}] (current head={})", fromBlock, toBlock, currentBlock);

        // 拉取本批次所有相关合约的事件
        List<Log> marketLogs = web3Service.getLogs(
            marketContract, fromBlock, toBlock,
            List.of(EventTopics.LISTING_FILLED, EventTopics.LISTING_CANCELLED));

        // 顺便拉一下 NFT 合约的 Transfer（owner 变更）
        List<Log> nftLogs = web3Service.getLogs(
            props.getContracts().getLuluNft().toLowerCase(),
            fromBlock, toBlock,
            List.of(EventTopics.ERC721_TRANSFER));

        // 按 (block, logIndex) 排序保证因果顺序
        marketLogs.sort(comparator());
        nftLogs.sort(comparator());

        // 在同一事务里：处理事件 + 更新游标
        final BigInteger finalToBlock = toBlock;
        txTemplate.executeWithoutResult(status -> {
            for (Log eventLog : marketLogs) {
                processMarketLog(eventLog);
            }
            for (Log eventLog : nftLogs) {
                erc721Parser.parseTransfer(eventLog);
            }

            // 记录本批次最后一个区块的 hash（用于 reorg 检测）
            try {
                String blockHash = web3Service.getBlockHash(finalToBlock);
                blockRepo.save(IndexedBlock.builder()
                    .chainId(chainId)
                    .blockNumber(finalToBlock.longValue())
                    .blockHash(blockHash)
                    .build());

                cursorService.updateCursor(chainId, marketContract, CURSOR_NAME,
                    finalToBlock.longValue(), blockHash);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        log.info("Indexed {} market events + {} NFT transfers in [{}, {}]",
            marketLogs.size(), nftLogs.size(), fromBlock, toBlock);
    }

    private void processMarketLog(Log eventLog) {
        String topic0 = eventLog.getTopics().get(0).toLowerCase();
        if (topic0.equals(EventTopics.LISTING_FILLED.toLowerCase())) {
            marketParser.parseListingFilled(eventLog);
        } else if (topic0.equals(EventTopics.LISTING_CANCELLED.toLowerCase())) {
            marketParser.parseListingCancelled(eventLog);
        } else {
            log.debug("Unknown market event topic: {}", topic0);
        }
    }

    private static Comparator<Log> comparator() {
        return Comparator.comparing(Log::getBlockNumber)
            .thenComparing(Log::getLogIndex);
    }
}
