package com.lulu.market.projects.lulumarket.listing.repository;

import com.lulu.market.projects.lulumarket.listing.entity.Listing;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Optional;

public interface ListingRepository extends JpaRepository<Listing, Long> {

    Optional<Listing> findByListingHash(String listingHash);

    Page<Listing> findByStatusOrderByCreatedAtDesc(Listing.Status status, Pageable pageable);

    Page<Listing> findByNftContractIgnoreCaseAndTokenIdAndStatus(
        String contract, BigInteger tokenId, Listing.Status status, Pageable pageable);

    @Modifying
    @Transactional
    @Query("UPDATE Listing l SET l.status = :status WHERE l.listingHash = :hash")
    int updateStatus(@Param("hash") String hash, @Param("status") Listing.Status status);

    @Modifying
    @Transactional
    @Query("UPDATE Listing l SET l.status = 'EXPIRED' WHERE l.status = 'ACTIVE' AND l.expiresAt < :now")
    int expireOldListings(@Param("now") Instant now);
}
