package com.lulu.market.shared.indexer.repository;

import com.lulu.market.shared.indexer.entity.IndexCursor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * IndexCursor 数据访问层。
 *
 * <p><b>方法名查询（Spring Data JPA 魔法）：</b>
 * 方法名 {@code findByChainIdAndContractAddressAndCursorName} 会被 Spring Data 解析成
 * {@code WHERE chain_id=? AND contract_address=? AND cursor_name=?}。
 * 不需要写 SQL 或 JPQL，命名约定 {@code findBy<字段名>And<字段名>...} 即可。</p>
 *
 * <p>这个查询命中表上的 unique constraint，所以总是 0 或 1 行，返回 Optional 合理。</p>
 */
public interface IndexCursorRepository extends JpaRepository<IndexCursor, Long> {

    Optional<IndexCursor> findByChainIdAndContractAddressAndCursorName(
        Integer chainId, String contractAddress, String cursorName);
}
