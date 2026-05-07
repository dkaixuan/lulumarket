package com.lulu.market.projects.merkle_airdrop.indexer;

import com.lulu.market.projects.merkle_airdrop.config.MerkleAirdropProperties;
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
import org.web3j.crypto.Hash;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

/**
 * merkle-airdrop 项目的扫块器：监听 LLCAirDrop__Claimed 事件落库。
 *
 * <p>结构同 erc20 / lulumarket 的 indexer，复用 shared 的 cursor + indexed-block 基础设施。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AirdropIndexerService {

    private static final String CURSOR_NAME = "merkle-airdrop-events";

    /**
     * keccak256("LLCAirDrop__Claimed(address,uint256)")
     * 静态计算，避免每次启动重算。
     */
    private static final String CLAIMED_TOPIC = "0x" + bytesToHex(
        Hash.sha3("LLCAirDrop__Claimed(address,uint256)".getBytes(StandardCharsets.UTF_8))
    );

    private final Web3Service web3Service;
    private final Web3Config web3Config;
    private final MerkleAirdropProperties props;
    private final CursorService cursorService;
    private final IndexedBlockRepository blockRepo;
    private final AirdropEventParser parser;

    @Autowired
    private TransactionTemplate txTemplate;

    @Scheduled(fixedDelayString = "${web3.projects.merkle-airdrop.indexer.scan-interval-ms:5000}")
    public void scan() {
        if (!props.getIndexer().isEnabled()) return;
        if (props.getContracts().getAirdrop() == null
            || props.getContracts().getAirdrop().equals("0x0000000000000000000000000000000000000000")) {
            return;
        }
        try {
            doScan();
        } catch (Exception e) {
            log.error("AirdropIndexer failed", e);
        }
    }

    private void doScan() throws Exception {
        Integer chainId = web3Config.getChainId();
        String contract = props.getContracts().getAirdrop().toLowerCase();
        int safeDepth = props.getIndexer().getSafeDepth();
        int batchSize = props.getIndexer().getBatchSize();

        BigInteger currentBlock = web3Service.getBlockNumber();
        BigInteger safeBlock = currentBlock.subtract(BigInteger.valueOf(safeDepth));

        long lastProcessed = cursorService.getCursor(chainId, contract, CURSOR_NAME);
        BigInteger fromBlock = BigInteger.valueOf(lastProcessed + 1);

        if (fromBlock.compareTo(safeBlock) > 0) return;

        BigInteger toBlock = fromBlock.add(BigInteger.valueOf(batchSize - 1)).min(safeBlock);

        log.info("[merkle-airdrop] Scanning blocks [{}, {}] (head={})", fromBlock, toBlock, currentBlock);

        List<Log> logs = web3Service.getLogs(
            contract, fromBlock, toBlock,
            List.of(CLAIMED_TOPIC));

        logs.sort(Comparator.comparing(Log::getBlockNumber).thenComparing(Log::getLogIndex));

        final BigInteger finalToBlock = toBlock;
        txTemplate.executeWithoutResult(status -> {
            for (Log eventLog : logs) {
                parser.parseClaimed(eventLog);
            }

            try {
                String blockHash = web3Service.getBlockHash(finalToBlock);
                blockRepo.save(IndexedBlock.builder()
                    .chainId(chainId)
                    .blockNumber(finalToBlock.longValue())
                    .blockHash(blockHash)
                    .build());
                cursorService.updateCursor(chainId, contract, CURSOR_NAME,
                    finalToBlock.longValue(), blockHash);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        log.info("[merkle-airdrop] Indexed {} Claimed events in [{}, {}]", logs.size(), fromBlock, toBlock);
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
