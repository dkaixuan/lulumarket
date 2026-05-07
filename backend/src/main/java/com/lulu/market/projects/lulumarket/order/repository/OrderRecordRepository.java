package com.lulu.market.projects.lulumarket.order.repository;

import com.lulu.market.projects.lulumarket.order.entity.OrderRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface OrderRecordRepository extends JpaRepository<OrderRecord, Long> {

    Optional<OrderRecord> findByTxHashAndLogIndex(String txHash, Integer logIndex);

    List<OrderRecord> findByBuyerIgnoreCaseOrderByCreatedAtDesc(String buyer);

    @Modifying
    @Transactional
    @Query("UPDATE OrderRecord o SET o.status = 'REORGED' WHERE o.blockNumber >= :fromBlock")
    int markReorgedFromBlock(@Param("fromBlock") Long fromBlock);
}
