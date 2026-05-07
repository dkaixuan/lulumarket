package com.lulu.market.projects.lulumarket.indexer.parser;

import com.lulu.market.projects.lulumarket.listing.entity.Listing;
import com.lulu.market.projects.lulumarket.listing.repository.ListingRepository;
import com.lulu.market.projects.lulumarket.order.entity.OrderRecord;
import com.lulu.market.projects.lulumarket.order.repository.OrderRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.util.Arrays;

/**
 * 解析 LuLuMarketplace 合约的事件
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MarketEventParser {

    private final OrderRecordRepository orderRepo;
    private final ListingRepository listingRepo;

    /**
     * 解析 ListingFilled 事件并入库
     *
     * <p>事件签名：</p>
     * <pre>
     * event ListingFilled(
     *     bytes32 indexed listingHash,
     *     address indexed seller,
     *     address indexed buyer,
     *     address nftContract,
     *     uint256 tokenId,
     *     address priceToken,
     *     uint256 priceAmount,
     *     uint256 platformFee
     * );
     * </pre>
     *
     * <p>topics: [topic0, listingHash, seller, buyer]</p>
     * <p>data: nftContract + tokenId + priceToken + priceAmount + platformFee（每个 32 bytes）</p>
     */
    public void parseListingFilled(Log eventLog) {
        if (eventLog.getTopics().size() < 4) {
            log.warn("ListingFilled 事件 topics 不足: {}", eventLog);
            return;
        }

        String listingHash = eventLog.getTopics().get(1);
        String seller = "0x" + eventLog.getTopics().get(2).substring(26);
        String buyer = "0x" + eventLog.getTopics().get(3).substring(26);

        // 解析 data 字段（去掉 0x 前缀，每 32 字节一段）
        byte[] data = Numeric.hexStringToByteArray(eventLog.getData());
        if (data.length < 32 * 5) {
            log.warn("ListingFilled data 长度不足: {}", data.length);
            return;
        }

        String nftContract = "0x" + Numeric.toHexStringNoPrefix(slice(data, 0, 32)).substring(24);
        BigInteger tokenId = new BigInteger(1, slice(data, 32, 64));
        String priceToken = "0x" + Numeric.toHexStringNoPrefix(slice(data, 64, 96)).substring(24);
        BigInteger priceAmount = new BigInteger(1, slice(data, 96, 128));
        BigInteger platformFee = new BigInteger(1, slice(data, 128, 160));

        OrderRecord order = OrderRecord.builder()
            .listingHash(listingHash)
            .seller(seller.toLowerCase())
            .buyer(buyer.toLowerCase())
            .txHash(eventLog.getTransactionHash())
            .logIndex(eventLog.getLogIndex().intValue())
            .blockNumber(eventLog.getBlockNumber().longValue())
            .nftContract(nftContract.toLowerCase())
            .tokenId(tokenId)
            .priceToken(priceToken.toLowerCase())
            .priceAmount(priceAmount)
            .platformFee(platformFee)
            .status(OrderRecord.Status.CONFIRMED)
            .build();

        // 关联挂单 + 标记 FILLED
        listingRepo.findByListingHash(listingHash).ifPresent(l -> {
            order.setListingId(l.getId());
            listingRepo.updateStatus(listingHash, Listing.Status.FILLED);
        });

        try {
            orderRepo.save(order);
            log.info("Order recorded: tx={}, buyer={}, tokenId={}",
                order.getTxHash(), order.getBuyer(), order.getTokenId());
        } catch (DataIntegrityViolationException e) {
            log.debug("Duplicate order skipped: {}/{}", order.getTxHash(), order.getLogIndex());
        }
    }

    public void parseListingCancelled(Log eventLog) {
        if (eventLog.getTopics().size() < 2) return;
        String listingHash = eventLog.getTopics().get(1);
        listingRepo.updateStatus(listingHash, Listing.Status.CANCELLED);
        log.info("Listing cancelled: hash={}", listingHash);
    }

    private static byte[] slice(byte[] data, int from, int to) {
        return Arrays.copyOfRange(data, from, to);
    }
}
