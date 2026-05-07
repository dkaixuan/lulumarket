package com.lulu.market.shared.indexer.service;

import com.lulu.market.shared.indexer.entity.IndexCursor;
import com.lulu.market.shared.indexer.repository.IndexCursorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 扫块游标服务（索引器的"断点续传"基础设施）。
 *
 * <p><b>什么是扫块游标：</b>
 * indexer 周期性向链上拉事件 logs。"上次扫到第几个区块" 这件事必须持久化，
 * 否则进程重启就会丢失进度（要么从头扫——慢，要么从最新扫——丢历史事件）。</p>
 *
 * <p><b>表结构（{@link IndexCursor}）：</b>
 * 联合主键 {@code (chainId, contractAddress, cursorName)}：</p>
 * <ul>
 *   <li>{@code chainId}：支持多链（mainnet=1 / sepolia=11155111 / anvil=31337）</li>
 *   <li>{@code contractAddress}：同一链上不同合约各一行</li>
 *   <li>{@code cursorName}：同一合约可以有多种扫描任务（如 "marketplace-events" / "transfer-only"）</li>
 * </ul>
 *
 * <p><b>三个方法的作用：</b></p>
 * <ul>
 *   <li>{@link #getCursor}：取上次扫到哪一块（首次返回 0）</li>
 *   <li>{@link #updateCursor}：扫完一批后推进游标 + 记下当时 block hash</li>
 *   <li>{@link #rollbackCursor}：检测到 reorg 时回退游标，重扫</li>
 * </ul>
 *
 * <p><b>事务注解：</b>每个方法加 {@code @Transactional} 是因为
 * IndexerService 调它们时已经在外层事务里（{@code TransactionTemplate.executeWithoutResult}）。
 * Spring 的事务传播默认 REQUIRED，会自动加入外层事务，不会开启新事务。</p>
 *
 * <p><b>由谁使用：</b>
 * {@code projects.lulumarket.indexer.BlockScannerService}、
 * {@code projects.erc20.indexer.Erc20IndexerService} 都依赖此服务。
 * 这就是把 CursorService 放在 shared/ 下的意义——多个项目复用同一份扫块基础设施。</p>
 */
@Service
@RequiredArgsConstructor
public class CursorService {

    private final IndexCursorRepository repo;

    /**
     * 取游标当前值。游标行不存在时返回 0（让 indexer 从 1 开始扫）。
     *
     * @param chainId         链 ID
     * @param contractAddress 监听的合约地址（小写）
     * @param name            游标名（区分同合约的多扫描任务）
     * @return 已扫到的最大区块号，没记录时为 0
     */
    @Transactional
    public long getCursor(Integer chainId, String contractAddress, String name) {
        return repo.findByChainIdAndContractAddressAndCursorName(chainId, contractAddress, name)
            .map(IndexCursor::getLastBlock)
            .orElse(0L);
    }

    /**
     * 推进游标。
     *
     * <p>"upsert" 模式：找不到就新建，找到就改值。</p>
     *
     * @param blockNumber 这一批扫描结束的区块号
     * @param blockHash   该区块的 hash（用于后续 reorg 检测时比对）
     */
    @Transactional
    public void updateCursor(Integer chainId, String contractAddress, String name, long blockNumber, String blockHash) {
        IndexCursor cursor = repo.findByChainIdAndContractAddressAndCursorName(chainId, contractAddress, name)
            .orElseGet(() -> IndexCursor.builder()
                .chainId(chainId)
                .contractAddress(contractAddress)
                .cursorName(name)
                .lastBlock(0L)
                .build());

        cursor.setLastBlock(blockNumber);
        cursor.setLastBlockHash(blockHash);
        repo.save(cursor);
    }

    /**
     * 回退游标（reorg 处理）。
     *
     * <p>使用场景：检测到链上某区块的 hash 变了（因为分叉重组），
     * 需要把游标回退到分叉点之前，让 indexer 重新扫这段。</p>
     *
     * <p>清空 {@code lastBlockHash} 是因为 reorg 后无法保证旧 hash 还有效；
     * 等下一批扫完会自然填新值。</p>
     */
    @Transactional
    public void rollbackCursor(Integer chainId, String contractAddress, String name, long blockNumber) {
        repo.findByChainIdAndContractAddressAndCursorName(chainId, contractAddress, name)
            .ifPresent(c -> {
                c.setLastBlock(blockNumber);
                c.setLastBlockHash(null);
                repo.save(c);
            });
    }
}
