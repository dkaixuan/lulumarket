package com.lulu.market.projects.lulumarket.listing;

import com.lulu.market.projects.lulumarket.listing.dto.ListingDtos.CreateListingRequest;
import com.lulu.market.projects.lulumarket.listing.dto.ListingDtos.ListingResponse;
import com.lulu.market.projects.lulumarket.listing.service.ListingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/listings")
@RequiredArgsConstructor
public class ListingController {

    private final ListingService listingService;

    /**
     * 创建挂单（需要登录）
     */
    @PostMapping
    public ListingResponse create(@Valid @RequestBody CreateListingRequest req,
                                  @AuthenticationPrincipal String authAddress) {
        return listingService.createListing(req, authAddress);
    }

    /**
     * 公开：浏览所有 ACTIVE 挂单
     */
    @GetMapping
    public Page<ListingResponse> listActive(Pageable pageable) {
        return listingService.listActive(pageable);
    }
}
