package com.lulu.market.projects.lulumarket.nft.repository;

import com.lulu.market.projects.lulumarket.nft.entity.Nft;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

public interface NftRepository extends JpaRepository<Nft, Long> {

    Optional<Nft> findByContractIgnoreCaseAndTokenId(String contract, BigInteger tokenId);

    List<Nft> findByOwnerIgnoreCase(String owner);

    @Modifying
    @Transactional
    @Query("UPDATE Nft n SET n.owner = :newOwner WHERE LOWER(n.contract) = LOWER(:contract) AND n.tokenId = :tokenId")
    int updateOwner(@Param("contract") String contract,
                    @Param("tokenId") BigInteger tokenId,
                    @Param("newOwner") String newOwner);
}
