package com.lulu.market.shared.indexer.repository;

import com.lulu.market.shared.indexer.entity.IndexedBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * IndexedBlock 数据访问层。
 *
 * <p><b>泛型第二个参数：</b>{@code IndexedBlock.PK} —— 因为 IndexedBlock 用了联合主键，
 * 主键类型是 PK 静态类，不是单个 Long。</p>
 *
 * <p><b>{@code @Modifying} 关键：</b>
 * 默认 {@code @Query} 只跑读查询；写操作（INSERT/UPDATE/DELETE）必须加 {@code @Modifying}，
 * 否则 Spring 会以为你想 "返回影响行数" 但执行时报错。
 * 加上 {@code @Transactional} 是因为修改操作必须在事务里。</p>
 */
public interface IndexedBlockRepository extends JpaRepository<IndexedBlock, IndexedBlock.PK> {

    /**
     * 取某条链上"最近的 N 个已索引区块"，按区块号倒序。
     * ReorgHandler 用它取最近一段做 hash 比对。
     *
     * @param page 调用方传 {@code PageRequest.of(0, 20)} 拿前 20 条
     */
    @Query("SELECT b FROM IndexedBlock b WHERE b.chainId = :chainId ORDER BY b.blockNumber DESC")
    List<IndexedBlock> findRecentByChain(@Param("chainId") Integer chainId,
                                          org.springframework.data.domain.Pageable page);

    /**
     * 删除某条链上从某区块开始（含）的所有记录。
     * 用于 reorg 处理：发现 reorg 起点后清掉所有"可能被回滚"的索引记录。
     *
     * @return 受影响行数
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM IndexedBlock b WHERE b.chainId = :chainId AND b.blockNumber >= :fromBlock")
    int deleteFromBlock(@Param("chainId") Integer chainId, @Param("fromBlock") Long fromBlock);
}
