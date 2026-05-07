package com.lulu.market.projects.merkle_airdrop;

import com.lulu.market.projects.merkle_airdrop.config.MerkleAirdropProperties;
import com.lulu.market.projects.merkle_airdrop.dto.MerkleAirdropDtos;
import com.lulu.market.projects.merkle_airdrop.entity.AirdropClaim;
import com.lulu.market.projects.merkle_airdrop.repository.AirdropClaimRepository;
import com.lulu.market.projects.merkle_airdrop.service.MerkleAirdropReadService;
import com.lulu.market.projects.merkle_airdrop.service.MerkleTreeService;
import com.lulu.market.shared.common.exception.ApiException;
import com.lulu.market.shared.common.util.AddressUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Merkle Airdrop 项目 REST API。
 *
 * <p><b>路由：</b></p>
 * <ul>
 *   <li>GET {@code /api/merkle-airdrop/info}                 — 池信息（公开）</li>
 *   <li>GET {@code /api/merkle-airdrop/allocation/{address}} — 查某地址的额度 + proof（公开）</li>
 *   <li>GET {@code /api/merkle-airdrop/claims}               — 历史领取列表（公开）</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/merkle-airdrop")
@RequiredArgsConstructor
public class MerkleAirdropController {

    private final MerkleTreeService merkleService;
    private final MerkleAirdropReadService readService;
    private final AirdropClaimRepository claimRepo;
    private final MerkleAirdropProperties props;

    /** 池信息：合约地址、root（本地 vs 链上）、池余额。 */
    @GetMapping("/info")
    public MerkleAirdropDtos.AirdropInfo info() {
        return MerkleAirdropDtos.AirdropInfo.builder()
            .airdropContract(readService.airdropAddress())
            .tokenContract(readService.tokenAddress())
            .merkleRoot(merkleService.getRootHex())
            .onChainRoot(safeOnChainRoot())
            .poolBalance(safePoolBalance())
            .allowlistSize(props.getAllowlist().size())
            .build();
    }

    /**
     * 查指定地址的分配信息。
     *
     * <p>返回 {@code amount + proof}，前端拿这两个调合约的 {@code claim()}。
     * 如果地址不在 allowlist，返回 404。</p>
     */
    @GetMapping("/allocation/{address}")
    public MerkleAirdropDtos.AllocationResponse allocation(@PathVariable String address) {
        if (!AddressUtils.isValid(address)) {
            throw ApiException.badRequest("Invalid address: " + address);
        }
        var alloc = merkleService.findAllocation(address)
            .orElseThrow(() -> ApiException.notFound("Address not in allowlist"));

        boolean claimed = false;
        try {
            // 链上 hasClaimed 比 indexer 落库快，直接读链
            claimed = readService.hasClaimed(address);
        } catch (Exception ignored) {
            // 合约还没部署好时容错，前端拿默认 false
        }

        return MerkleAirdropDtos.AllocationResponse.builder()
            .address(address.toLowerCase())
            .amount(alloc.amount())
            .proof(alloc.proof())
            .claimed(claimed)
            .build();
    }

    @GetMapping("/claims")
    public List<MerkleAirdropDtos.ClaimItem> claims(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        if (props.getContracts().getAirdrop() == null) return List.of();
        Page<AirdropClaim> result = claimRepo.findByContract(
            props.getContracts().getAirdrop(),
            PageRequest.of(page, Math.min(size, 100)));
        return result.getContent().stream().map(MerkleAirdropDtos.ClaimItem::from).toList();
    }

    /* ------ 链上调用容错包装：合约未部署时不让整个 /info 端点挂掉 ------ */

    private String safeOnChainRoot() {
        try {
            return readService.getMerkleRoot();
        } catch (Exception e) {
            return null;
        }
    }

    private java.math.BigInteger safePoolBalance() {
        try {
            return readService.poolBalance();
        } catch (Exception e) {
            return java.math.BigInteger.ZERO;
        }
    }
}
