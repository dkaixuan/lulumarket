package com.lulu.market.projects.merkle_airdrop.service;

import com.lulu.market.projects.merkle_airdrop.config.MerkleAirdropProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.web3j.abi.TypeEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Hash;
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.util.*;

/**
 * 基于 allowlist 在内存里构建 Merkle 树，并提供查询接口。
 *
 * <p><b>必须与 OpenZeppelin StandardMerkleTree 兼容</b>，否则链上 {@code MerkleProof.verify} 会拒绝。
 * OZ 的关键约定：</p>
 * <ol>
 *   <li><b>叶子双哈希</b>：{@code keccak256(keccak256(abi.encode(addr, amount)))}。
 *       第二层哈希是为了防止 second-preimage 攻击（让叶子格式不能与内部节点冲突）</li>
 *   <li><b>叶子按哈希排序</b>：建树前对所有叶子 hash 按字节字典序排序</li>
 *   <li><b>排序对哈希</b>：内部节点 = {@code keccak256(min(a,b) || max(a,b))}。
 *       这样 verify 时不需要知道左右关系，proof 更短更简单</li>
 *   <li><b>数组式完全二叉树</b>：节点存在长度 {@code 2N-1} 数组里，
 *       根在 0，叶子在末尾连续 N 个位置</li>
 * </ol>
 *
 * <p><b>启动时打印 root：</b>
 * 用户拷贝到 {@code contracts/merkle-airdrop/.env} 的 {@code MERKLE_ROOT} 然后部署合约。</p>
 *
 * <p><b>Java 视角：</b>这是个典型的"配置驱动 + 启动时计算 + 提供查询服务" 的 Spring bean。
 * 用 {@code @PostConstruct} 在依赖注入完成后做一次性计算，结果存在不可变成员里。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MerkleTreeService {

    private final MerkleAirdropProperties props;

    /** Merkle root（0x 开头 hex），等价于合约里的 merkleRoot。 */
    private String rootHex;

    /** 完整树数组（root 在 [0]，叶子在末尾）。 */
    private byte[][] tree;

    /** 排序后的叶子在 tree[] 数组里的位置，key = 小写地址。 */
    private final Map<String, Integer> addressToTreeIndex = new HashMap<>();

    /** 地址 → 分配额度 */
    private final Map<String, BigInteger> addressToAmount = new HashMap<>();

    @PostConstruct
    void buildTree() {
        var allowlist = props.getAllowlist();
        if (allowlist == null || allowlist.isEmpty()) {
            log.warn("[merkle-airdrop] allowlist 为空，Merkle 树未构建");
            return;
        }

        // 1. 计算每个 (addr, amount) 的叶子 hash
        record Leaf(String addr, BigInteger amount, byte[] hash) {}
        List<Leaf> leaves = new ArrayList<>();
        for (var alloc : allowlist) {
            byte[] hash = standardLeafHash(alloc.getAddress(), alloc.amountAsBigInt());
            leaves.add(new Leaf(alloc.getAddress().toLowerCase(), alloc.amountAsBigInt(), hash));
        }

        // 2. 按叶子 hash 字节字典序排序（OZ StandardMerkleTree 的关键约定）
        leaves.sort((a, b) -> compareUnsigned(a.hash(), b.hash()));

        int n = leaves.size();

        // 3. 单叶子退化情形：root = leaf 本身
        if (n == 1) {
            this.tree = new byte[][] { leaves.get(0).hash() };
            this.rootHex = Numeric.toHexString(leaves.get(0).hash());
            addressToTreeIndex.put(leaves.get(0).addr(), 0);
            addressToAmount.put(leaves.get(0).addr(), leaves.get(0).amount());
            log.info("[merkle-airdrop] Merkle root for airdrop: {} (single leaf)", rootHex);
            return;
        }

        // 4. 数组完全二叉树：长度 2N-1，叶子在末尾 N 个槽
        byte[][] arr = new byte[2 * n - 1][];
        for (int i = 0; i < n; i++) {
            arr[arr.length - 1 - i] = leaves.get(i).hash();
            addressToTreeIndex.put(leaves.get(i).addr(), arr.length - 1 - i);
            addressToAmount.put(leaves.get(i).addr(), leaves.get(i).amount());
        }

        // 5. 自底向上构造内部节点（排序对哈希）
        // 节点 i 的左右子是 2i+1 / 2i+2
        for (int i = arr.length - 1 - n; i >= 0; i--) {
            arr[i] = hashPair(arr[2 * i + 1], arr[2 * i + 2]);
        }

        this.tree = arr;
        this.rootHex = Numeric.toHexString(arr[0]);

        log.info("══════════════════════════════════════════════════════════════════════════");
        log.info("[merkle-airdrop] Merkle root for airdrop: {}", rootHex);
        log.info("[merkle-airdrop] 复制上面的 root 到 contracts/merkle-airdrop/.env 的 MERKLE_ROOT，然后部署合约");
        log.info("[merkle-airdrop] Allowlist 共 {} 个地址", n);
        log.info("══════════════════════════════════════════════════════════════════════════");
    }

    /** 当前 Merkle root（0x... 形式）。allowlist 为空时返回 null。 */
    public String getRootHex() {
        return rootHex;
    }

    /**
     * 查某地址的分配信息（额度 + Merkle proof）。不在 allowlist 时返回 empty。
     */
    public Optional<Allocation> findAllocation(String address) {
        String key = address.toLowerCase();
        Integer treeIdx = addressToTreeIndex.get(key);
        if (treeIdx == null) return Optional.empty();
        BigInteger amount = addressToAmount.get(key);
        List<String> proof = computeProof(treeIdx);
        return Optional.of(new Allocation(amount, proof));
    }

    /** 单叶子树没有 sibling，proof 是空数组。 */
    private List<String> computeProof(int treeIdx) {
        List<String> proof = new ArrayList<>();
        // 从叶子向上走，每一步把 sibling 加进 proof
        while (treeIdx > 0) {
            int siblingIdx = (treeIdx % 2 == 0) ? treeIdx - 1 : treeIdx + 1;
            proof.add(Numeric.toHexString(tree[siblingIdx]));
            treeIdx = (treeIdx - 1) / 2;
        }
        return proof;
    }

    /** 返回值：分配额度 + Merkle proof（hex 字符串数组）。 */
    public record Allocation(BigInteger amount, List<String> proof) {}

    /* ───────── Merkle 算法静态工具 ───────── */

    /**
     * 标准叶子 hash：{@code keccak256(keccak256(abi.encode(address, uint256)))}。
     *
     * <p>为什么要双哈希：
     * 防止恶意构造叶子值 = 某个内部节点 hash，从而伪造 proof（second-preimage attack）。
     * OZ 的标准做法。</p>
     */
    static byte[] standardLeafHash(String address, BigInteger amount) {
        // ABI 编码：address (32 bytes, 左 padding 0) + uint256 (32 bytes 大端)
        // TypeEncoder.encode 返回的是 hex 字符串，没有 0x 前缀
        String addrEncoded = TypeEncoder.encode(new Address(address));
        String amountEncoded = TypeEncoder.encode(new Uint256(amount));
        byte[] encoded = Numeric.hexStringToByteArray("0x" + addrEncoded + amountEncoded);

        byte[] inner = Hash.sha3(encoded);
        return Hash.sha3(inner);
    }

    /** 排序对哈希：固定让较小的在前，verify 时不需要 left/right 标记。 */
    static byte[] hashPair(byte[] a, byte[] b) {
        if (compareUnsigned(a, b) <= 0) {
            return Hash.sha3(concat(a, b));
        } else {
            return Hash.sha3(concat(b, a));
        }
    }

    /**
     * 字节数组按"无符号"字典序比较。
     * 不能直接用 byte[]::compare 因为 Java byte 是有符号的（0xFF 会被当成 -1）。
     */
    static int compareUnsigned(byte[] a, byte[] b) {
        int len = Math.min(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int cmp = (a[i] & 0xFF) - (b[i] & 0xFF);
            if (cmp != 0) return cmp;
        }
        return a.length - b.length;
    }

    static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
