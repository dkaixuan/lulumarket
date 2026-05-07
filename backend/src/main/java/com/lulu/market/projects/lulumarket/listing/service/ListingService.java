package com.lulu.market.projects.lulumarket.listing.service;

import com.lulu.market.shared.common.exception.ApiException;
import com.lulu.market.shared.common.util.AddressUtils;
import com.lulu.market.projects.lulumarket.listing.dto.ListingDtos.CreateListingRequest;
import com.lulu.market.projects.lulumarket.listing.dto.ListingDtos.ListingResponse;
import com.lulu.market.projects.lulumarket.listing.entity.Listing;
import com.lulu.market.projects.lulumarket.listing.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class ListingService {

    private final ListingRepository listingRepo;
    private final Eip712Verifier verifier;

    /**
     * 创建挂单：验证签名 → 入库
     */
    @Transactional
    public ListingResponse createListing(CreateListingRequest req, String authAddress) {
        // 防止帮别人挂单
        if (!AddressUtils.equals(req.seller(), authAddress)) {
            throw ApiException.forbidden("Seller must match authenticated address");
        }
        if (req.expiresAt().isBefore(Instant.now())) {
            throw ApiException.badRequest("Listing already expired");
        }

        Listing listing = Listing.builder()
            .seller(AddressUtils.normalize(req.seller()))
            .nftContract(AddressUtils.normalize(req.nftContract()))
            .tokenId(req.tokenIdBigInt())
            .priceToken(AddressUtils.normalize(req.priceToken()))
            .priceAmount(req.priceAmountBigInt())
            .salt(req.salt())
            .signature(req.signature())
            .expiresAt(req.expiresAt())
            .status(Listing.Status.ACTIVE)
            .build();

        // ⭐ EIP-712 签名验证
        if (!verifier.verifyListingSignature(listing)) {
            throw ApiException.unauthorized("Invalid listing signature");
        }

        listing.setListingHash(verifier.computeListingHashHex(listing));

        // 唯一性检查（防止重放）
        if (listingRepo.findByListingHash(listing.getListingHash()).isPresent()) {
            throw ApiException.badRequest("Listing already exists");
        }

        listing = listingRepo.save(listing);
        log.info("Listing created: hash={}, seller={}, tokenId={}",
            listing.getListingHash(), listing.getSeller(), listing.getTokenId());

        return toResponse(listing);
    }

    public Page<ListingResponse> listActive(Pageable pageable) {
        return listingRepo.findByStatusOrderByCreatedAtDesc(Listing.Status.ACTIVE, pageable)
            .map(this::toResponse);
    }

    private ListingResponse toResponse(Listing l) {
        return new ListingResponse(
            l.getId(), l.getListingHash(), l.getSeller(), l.getNftContract(),
            l.getTokenId().toString(), l.getPriceToken(), l.getPriceAmount().toString(),
            l.getSalt(), l.getSignature(), l.getExpiresAt(),
            l.getStatus().name(), l.getCreatedAt()
        );
    }
}
