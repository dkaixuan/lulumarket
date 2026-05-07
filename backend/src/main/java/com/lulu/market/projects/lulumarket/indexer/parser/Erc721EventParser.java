package com.lulu.market.projects.lulumarket.indexer.parser;

import com.lulu.market.projects.lulumarket.nft.entity.Nft;
import com.lulu.market.projects.lulumarket.nft.repository.NftRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.protocol.core.methods.response.Log;

import java.math.BigInteger;

/**
 * 解析 ERC721 Transfer 事件
 *
 * <p>事件签名：Transfer(address indexed from, address indexed to, uint256 indexed tokenId)</p>
 * <p>区分 ERC20/ERC721：ERC721 有 4 个 topics（topic0 + from + to + tokenId），ERC20 只有 3 个</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Erc721EventParser {

    private final NftRepository nftRepo;

    @Transactional
    public void parseTransfer(Log eventLog) {
        // ERC721 Transfer 必有 4 个 topics（tokenId 是 indexed）
        if (eventLog.getTopics().size() != 4) {
            // 可能是 ERC20 Transfer，跳过
            return;
        }

        String contract = eventLog.getAddress().toLowerCase();
        String from = "0x" + eventLog.getTopics().get(1).substring(26);
        String to = "0x" + eventLog.getTopics().get(2).substring(26);
        BigInteger tokenId = new BigInteger(eventLog.getTopics().get(3).substring(2), 16);

        // 更新 NFT owner（如果不存在则创建）
        Nft existing = nftRepo.findByContractIgnoreCaseAndTokenId(contract, tokenId)
            .orElse(null);

        if (existing == null) {
            Nft nft = Nft.builder()
                .contract(contract)
                .tokenId(tokenId)
                .owner(to.toLowerCase())
                .build();
            nftRepo.save(nft);
            log.info("NFT minted: contract={}, tokenId={}, owner={}", contract, tokenId, to);
        } else {
            existing.setOwner(to.toLowerCase());
            nftRepo.save(existing);
            log.debug("NFT transferred: tokenId={}, {} -> {}", tokenId, from, to);
        }
    }
}
