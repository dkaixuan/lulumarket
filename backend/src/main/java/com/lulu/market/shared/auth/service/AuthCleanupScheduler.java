package com.lulu.market.shared.auth.service;

import com.lulu.market.shared.auth.repository.AuthNonceRepository;
import com.lulu.market.projects.lulumarket.listing.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthCleanupScheduler {

    private final AuthNonceRepository nonceRepo;
    private final ListingRepository listingRepo;

    @Scheduled(cron = "0 0 * * * *")
    public void hourly() {
        Instant now = Instant.now();
        try {
            int n = nonceRepo.deleteExpired(now);
            int l = listingRepo.expireOldListings(now);
            if (n > 0 || l > 0) {
                log.info("Cleanup: removed {} expired nonces, expired {} listings", n, l);
            }
        } catch (Exception e) {
            log.error("Cleanup failed", e);
        }
    }
}
