package com.lulu.market.projects.lulumarket.nft.service;

import com.lulu.market.shared.common.util.AddressUtils;
import com.lulu.market.projects.lulumarket.nft.entity.Nft;
import com.lulu.market.projects.lulumarket.nft.repository.NftRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class NftService {

    private final NftRepository nftRepo;

    public List<Nft> findByOwner(String owner) {
        return nftRepo.findByOwnerIgnoreCase(AddressUtils.normalize(owner));
    }

    public Optional<Nft> findOne(String contract, BigInteger tokenId) {
        return nftRepo.findByContractIgnoreCaseAndTokenId(AddressUtils.normalize(contract), tokenId);
    }
}
