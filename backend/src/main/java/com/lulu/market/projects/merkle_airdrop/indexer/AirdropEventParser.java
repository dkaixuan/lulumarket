package com.lulu.market.projects.merkle_airdrop.indexer;

import com.lulu.market.projects.merkle_airdrop.entity.AirdropClaim;
import com.lulu.market.projects.merkle_airdrop.repository.AirdropClaimRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.time.Instant;

/**
 * 解析 {@code LLCAirDrop__Claimed(address account, uint256 amount)} 事件。
 *
 * <p><b>这个事件参数都不是 indexed</b>（看合约定义）。所以 log 里：</p>
 * <ul>
 *   <li>{@code topics[0]} = 事件签名 hash</li>
 *   <li>{@code topics} 长度 = 1（没有 indexed 参数）</li>
 *   <li>{@code data} = abi.encode(account, amount) = 64 字节（32 字节地址 + 32 字节 amount）</li>
 * </ul>
 *
 * <p>对比 erc20 Transfer，那个事件的 from/to 都是 indexed，所以 topics 有 3 个。
 * 这里因为 account 不是 indexed，要从 data 里解析。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AirdropEventParser {

    private final AirdropClaimRepository repo;

    public void parseClaimed(Log eventLog) {
        // 安全检查：topics[0] 已经在 indexer 那一层按 topic 过滤过了，这里只是再确认一下
        if (eventLog.getTopics().isEmpty()) return;

        String contract = eventLog.getAddress().toLowerCase();
        String dataHex = eventLog.getData();
        if (dataHex == null || dataHex.length() < 2 + 128) {
            // 至少需要 64 字节（128 hex char）+ "0x" 前缀
            log.warn("Claimed log data too short: tx={}", eventLog.getTransactionHash());
            return;
        }

        // data 去掉 "0x"，前 64 hex（32 字节）= address，后 64 hex = amount
        String body = dataHex.substring(2);
        // 地址在 32 字节的低 20 字节，前 12 字节是 0 padding
        String account = "0x" + body.substring(64 - 40, 64).toLowerCase();
        BigInteger amount = new BigInteger(body.substring(64, 128), 16);

        AirdropClaim claim = AirdropClaim.builder()
            .contract(contract)
            .account(account)
            .amount(amount)
            .txHash(eventLog.getTransactionHash())
            .logIndex(eventLog.getLogIndex().intValue())
            .blockNumber(eventLog.getBlockNumber().longValue())
            .claimedAt(Instant.now())
            .build();

        try {
            repo.save(claim);
            log.info("Airdrop claimed indexed: account={} amount={} tx={}",
                account, amount, eventLog.getTransactionHash());
        } catch (DataIntegrityViolationException e) {
            log.debug("Claim already indexed (tx={}, logIndex={})",
                eventLog.getTransactionHash(), eventLog.getLogIndex());
        }
    }
}
