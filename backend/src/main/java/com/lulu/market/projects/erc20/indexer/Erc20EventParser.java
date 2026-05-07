package com.lulu.market.projects.erc20.indexer;

import com.lulu.market.projects.erc20.entity.Erc20Event;
import com.lulu.market.projects.erc20.repository.Erc20EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;
import java.time.Instant;

/**
 * 解析单条 ERC20 {@code Transfer(address indexed from, address indexed to, uint256 amount)} log
 * 写入数据库。
 *
 * <p><b>核心知识：以太坊事件 log 的内存布局</b></p>
 *
 * <p>Solidity 里事件参数分两块：{@code indexed} 的进 topics，非 indexed 的进 data。
 * 一条 log 最多 4 个 topics（topic0 = 事件签名 hash，topic1~3 = indexed 参数）。</p>
 *
 * <p>对照 ERC20 Transfer：</p>
 * <pre>
 * event Transfer(address indexed from, address indexed to, uint256 value);
 *                                ^                ^                  ^
 *                              topic1           topic2              data
 * </pre>
 *
 * <p>所以一条 ERC20 Transfer log 长这样：</p>
 * <ul>
 *   <li>{@code topics[0]} = keccak256("Transfer(address,address,uint256)") = {@code 0xddf252ad...}</li>
 *   <li>{@code topics[1]} = from 地址（左侧 padding 到 32 字节）</li>
 *   <li>{@code topics[2]} = to 地址（同上）</li>
 *   <li>{@code data}      = amount（32 字节十六进制）</li>
 * </ul>
 *
 * <p><b>为什么 ERC721 Transfer 是 4 个 topics？</b>
 * ERC721 把 tokenId 也声明为 indexed，所以多一个 topic：
 * {@code Transfer(address from, address to, uint256 tokenId)} 全 indexed。
 * 我们用 {@code topics.size() != 3} 把 ERC721 过滤掉，避免误吃。</p>
 *
 * <p><b>地址从 32 字节 topic 提取：</b>
 * topic 是 0x + 64 hex（32 字节），地址只占低 20 字节，前 12 字节（24 hex）是 0 padding。
 * 所以 {@code topics.get(1).substring(26)} 跳过 "0x" + 24 个 0 hex，剩下 40 hex 就是地址。</p>
 *
 * <p><b>分类规则：</b></p>
 * <ul>
 *   <li>{@code from = 0x000...} → MINT（凭空增发）</li>
 *   <li>{@code to   = 0x000...} → BURN（销毁）</li>
 *   <li>其他 → 普通 TRANSFER</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Erc20EventParser {

    /** 零地址：mint/burn 的另一端总是这个。 */
    private static final String ZERO = "0x0000000000000000000000000000000000000000";

    private final Erc20EventRepository repo;

    /**
     * 解析单条 log。本方法不开事务（由调用方 {@link Erc20IndexerService} 在批处理外层包事务），
     * 因此一条入库失败不会影响其他条目，且回滚不会跨批次。
     */
    public void parseTransfer(Log eventLog) {
        // ERC20 Transfer 必须正好 3 个 topics（topic0 + 2 indexed 地址）。
        // ERC721 Transfer 是 4 个（多一个 indexed tokenId）— 跳过避免误吃。
        if (eventLog.getTopics().size() != 3) return;

        // 合约地址：log.address 是发出该事件的合约
        String contract = eventLog.getAddress().toLowerCase();

        // 从 topic 中抠出地址：topic[1]/[2] 是 0x + 24 个 0 + 40 hex 地址
        // 跳过 "0x" 后再跳 24 个 0 hex（共 26 字符）= substring(26)
        String from = "0x" + eventLog.getTopics().get(1).substring(26).toLowerCase();
        String to = "0x" + eventLog.getTopics().get(2).substring(26).toLowerCase();

        // amount 在 data 字段（非 indexed 参数），是 32 字节 = 64 hex
        String dataHex = eventLog.getData();
        if (dataHex == null || dataHex.length() < 2) {
            log.warn("Transfer log missing data: tx={}", eventLog.getTransactionHash());
            return;
        }
        // substring(2) 去掉 "0x"，BigInteger(hex, 16) 解析为大整数
        BigInteger amount = new BigInteger(dataHex.substring(2), 16);

        // 根据零地址分类
        Erc20Event.Type type;
        if (ZERO.equalsIgnoreCase(from)) {
            type = Erc20Event.Type.MINT;
        } else if (ZERO.equalsIgnoreCase(to)) {
            type = Erc20Event.Type.BURN;
        } else {
            type = Erc20Event.Type.TRANSFER;
        }

        Erc20Event event = Erc20Event.builder()
            .contract(contract)
            .eventType(type)
            .fromAddress(from)
            .toAddress(to)
            .amount(amount)
            .txHash(eventLog.getTransactionHash())
            .logIndex(eventLog.getLogIndex().intValue())
            .blockNumber(eventLog.getBlockNumber().longValue())
            .createdAt(Instant.now())
            .build();

        try {
            repo.save(event);
            log.info("ERC20 {} indexed: from={} to={} amount={} tx={}",
                type, from, to, amount, eventLog.getTransactionHash());
        } catch (DataIntegrityViolationException e) {
            // 唯一索引 (tx_hash, log_index) 命中 → 这条已经入库过，幂等跳过
            // 这是 indexer "至少一次扫描 + 数据库幂等" 模式的关键
            log.debug("Event already indexed (tx={}, logIndex={})",
                eventLog.getTransactionHash(), eventLog.getLogIndex());
        }
    }
}
