package com.lulu.market.projects.lulumarket.listing.service;

import com.lulu.market.projects.lulumarket.config.LulumarketProperties;
import com.lulu.market.shared.common.util.AddressUtils;
import com.lulu.market.shared.common.util.SignatureUtils;
import com.lulu.market.shared.config.Web3Config;
import com.lulu.market.projects.lulumarket.listing.entity.Listing;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Hash;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * EIP-712 typed data 签名验证（核心 Web3 模块）
 *
 * <p>必须和合约 LuLuMarketplace.sol 里的 _hashListing 计算逻辑完全一致，否则签名验证不通过。</p>
 *
 * <p>EIP-712 hash 计算公式：</p>
 * <pre>
 * digest = keccak256(
 *     "\x19\x01" || domainSeparator || hashStruct(message)
 * )
 *
 * domainSeparator = keccak256(encode(DOMAIN_TYPEHASH, name, version, chainId, verifyingContract))
 *
 * hashStruct(Listing) = keccak256(encode(LISTING_TYPEHASH, seller, nftContract, tokenId,
 *                                         priceToken, priceAmount, expiresAt, salt))
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Eip712Verifier {

    private final Web3Config web3Config;
    private final LulumarketProperties props;

    // EIP-712 type hashes
    private static final byte[] DOMAIN_TYPEHASH = Hash.sha3(
        "EIP712Domain(string name,string version,uint256 chainId,address verifyingContract)"
            .getBytes(StandardCharsets.UTF_8));

    private static final byte[] LISTING_TYPEHASH = Hash.sha3(
        ("Listing(address seller,address nftContract,uint256 tokenId,address priceToken," +
         "uint256 priceAmount,uint256 expiresAt,bytes32 salt)")
            .getBytes(StandardCharsets.UTF_8));

    /**
     * 计算挂单的 EIP-712 digest，与合约里的 _hashListing 完全一致
     */
    public byte[] computeListingDigest(Listing listing) {
        byte[] domainSeparator = computeDomainSeparator();
        byte[] structHash = computeStructHash(listing);

        // 0x1901 || domainSeparator || structHash
        byte[] toHash = new byte[2 + 32 + 32];
        toHash[0] = 0x19;
        toHash[1] = 0x01;
        System.arraycopy(domainSeparator, 0, toHash, 2, 32);
        System.arraycopy(structHash, 0, toHash, 34, 32);

        return Hash.sha3(toHash);
    }

    private byte[] computeDomainSeparator() {
        byte[] nameHash = Hash.sha3("LuLuMarketplace".getBytes(StandardCharsets.UTF_8));
        byte[] versionHash = Hash.sha3("1".getBytes(StandardCharsets.UTF_8));
        byte[] chainIdBytes = padTo32(BigInteger.valueOf(web3Config.getChainId()).toByteArray());
        byte[] contractBytes = padTo32(
            Numeric.hexStringToByteArray(props.getContracts().getMarketplace()));

        return Hash.sha3(concat(DOMAIN_TYPEHASH, nameHash, versionHash, chainIdBytes, contractBytes));
    }

    private byte[] computeStructHash(Listing listing) {
        byte[] seller = padTo32(Numeric.hexStringToByteArray(listing.getSeller()));
        byte[] nftContract = padTo32(Numeric.hexStringToByteArray(listing.getNftContract()));
        byte[] tokenId = padTo32(listing.getTokenId().toByteArray());
        byte[] priceToken = padTo32(Numeric.hexStringToByteArray(listing.getPriceToken()));
        byte[] priceAmount = padTo32(listing.getPriceAmount().toByteArray());
        byte[] expiresAt = padTo32(BigInteger.valueOf(listing.getExpiresAt().getEpochSecond()).toByteArray());
        byte[] salt = padTo32(Numeric.hexStringToByteArray(listing.getSalt()));

        return Hash.sha3(concat(
            LISTING_TYPEHASH, seller, nftContract, tokenId, priceToken, priceAmount, expiresAt, salt));
    }

    /**
     * 验证卖家对挂单的签名
     */
    public boolean verifyListingSignature(Listing listing) {
        byte[] digest = computeListingDigest(listing);
        try {
            String recovered = SignatureUtils.ecrecoverFromHash(digest, listing.getSignature());
            boolean ok = AddressUtils.equals(recovered, listing.getSeller());
            if (!ok) {
                log.debug("Signature mismatch: recovered={}, seller={}", recovered, listing.getSeller());
            }
            return ok;
        } catch (Exception e) {
            log.warn("Signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    public String computeListingHashHex(Listing listing) {
        return Numeric.toHexString(computeListingDigest(listing));
    }

    // === Helpers ===

    private static byte[] padTo32(byte[] input) {
        if (input.length == 32) return input;
        byte[] result = new byte[32];
        if (input.length < 32) {
            System.arraycopy(input, 0, result, 32 - input.length, input.length);
        } else {
            // 处理 BigInteger 多出的符号字节
            System.arraycopy(input, input.length - 32, result, 0, 32);
        }
        return result;
    }

    private static byte[] concat(byte[]... arrays) {
        int total = 0;
        for (byte[] a : arrays) total += a.length;
        ByteBuffer buf = ByteBuffer.allocate(total);
        for (byte[] a : arrays) buf.put(a);
        return buf.array();
    }
}
