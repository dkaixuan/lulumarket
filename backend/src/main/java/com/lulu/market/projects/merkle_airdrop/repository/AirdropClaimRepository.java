package com.lulu.market.projects.merkle_airdrop.repository;

import com.lulu.market.projects.merkle_airdrop.entity.AirdropClaim;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AirdropClaimRepository extends JpaRepository<AirdropClaim, Long> {

    @Query("""
        SELECT c FROM AirdropClaim c
        WHERE LOWER(c.contract) = LOWER(:contract)
        ORDER BY c.blockNumber DESC, c.logIndex DESC
        """)
    Page<AirdropClaim> findByContract(@Param("contract") String contract, Pageable pageable);

    Optional<AirdropClaim> findFirstByContractIgnoreCaseAndAccountIgnoreCase(String contract, String account);
}
