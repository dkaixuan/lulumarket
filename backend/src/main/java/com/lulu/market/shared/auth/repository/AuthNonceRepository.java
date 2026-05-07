package com.lulu.market.shared.auth.repository;

import com.lulu.market.shared.auth.entity.AuthNonce;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface AuthNonceRepository extends JpaRepository<AuthNonce, AuthNonce.PK> {

    Optional<AuthNonce> findByAddressAndNonce(String address, String nonce);

    @Modifying
    @Transactional
    @Query("DELETE FROM AuthNonce n WHERE n.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
