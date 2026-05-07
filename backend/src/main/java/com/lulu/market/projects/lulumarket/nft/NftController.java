package com.lulu.market.projects.lulumarket.nft;

import com.lulu.market.projects.lulumarket.nft.entity.Nft;
import com.lulu.market.projects.lulumarket.nft.repository.NftRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/nfts")
@RequiredArgsConstructor
public class NftController {

    private final NftRepository nftRepo;

    @GetMapping("/owner/{address}")
    public List<Nft> getByOwner(@PathVariable String address) {
        return nftRepo.findByOwnerIgnoreCase(address);
    }

    @GetMapping("/{contract}/{tokenId}")
    public Nft getOne(@PathVariable String contract, @PathVariable String tokenId) {
        return nftRepo.findByContractIgnoreCaseAndTokenId(contract, new java.math.BigInteger(tokenId))
            .orElseThrow();
    }
}
