package com.lulu.market.shared.blockchain.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigInteger;

/**
 * 后端钱包 Nonce 管理器（多实例 / 多线程安全）。
 *
 * <p><b>什么是 nonce：</b>
 * 以太坊每个账户有一个递增计数器 nonce，每发一笔交易 +1。链上节点会拒绝
 * "重复 / 跳号" 的 nonce：</p>
 * <ul>
 *   <li>账户当前 nonce=5，提交 nonce=5 → 上链；nonce=4 → 拒绝（已用过）；nonce=10 → 排进 mempool 等待，但要先有 5~9 全部上链</li>
 * </ul>
 *
 * <p><b>为什么需要单独管理：</b>
 * 单线程顺序发交易时，每次发完查 {@code eth_getTransactionCount} 拿下一个 nonce 就够了。
 * 但是：</p>
 * <ul>
 *   <li><b>并发</b>：两个线程同时查到 nonce=5，都用 5 发，第二个会被拒</li>
 *   <li><b>pending 状态</b>：刚提交的 tx 还没上链，{@code eth_getTransactionCount(latest)} 还是旧值</li>
 *   <li><b>多实例</b>：后端横向扩展，进程间也要协调</li>
 * </ul>
 *
 * <p><b>本类策略：</b>用 Redis {@code INCR} 原子递增分配 nonce。</p>
 * <ol>
 *   <li>第一次访问该地址：从链上拉真实 nonce（{@code pending} 状态），写入 Redis 作为起点</li>
 *   <li>之后每次 {@code nextNonce()} 走 Redis INCR，保证单调递增 + 跨进程一致</li>
 *   <li>交易失败要回退（{@code rollbackNonce}），否则会跳号导致后续交易卡住</li>
 * </ol>
 *
 * <p><b>简化版的局限：</b></p>
 * <ul>
 *   <li>没实现 "nonce 重排"：如果中间某笔卡住（gas 太低），后续都会等。生产需要监控 + 替换交易</li>
 *   <li>{@code synchronized} 只能在单进程内串行，跨进程靠 Redis 的原子性</li>
 *   <li>Redis 挂了会丢 nonce 状态，重启后从链上 resync 即可（但已发未确认的交易会冲突）</li>
 * </ul>
 *
 * <p><b>本项目实际用到吗：</b>目前 lulumarket / erc20 都不主动从后端发交易（都是用户自己签名），
 * 所以这个类基本是预留组件。等以后做 "后端代付 gas / 自动执行" 时会用上。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NonceManager {

    private final StringRedisTemplate redis;
    private final Web3Service web3Service;

    /** Redis key 前缀，按地址区分。 */
    private static final String NONCE_KEY_PREFIX = "tx:nonce:";

    /**
     * 分配下一个可用的 nonce。
     *
     * <p>{@code synchronized} 防止单 JVM 内并发竞争。Redis INCR 防止跨 JVM 竞争。
     * 二者叠加才完整。</p>
     *
     * @param address 发交易的钱包地址（大小写无所谓，会归一化）
     */
    public synchronized BigInteger nextNonce(String address) throws IOException {
        String key = NONCE_KEY_PREFIX + address.toLowerCase();
        String existing = redis.opsForValue().get(key);

        if (existing == null) {
            // 首次启动：从链上查 pending 状态的 nonce 作为起点
            // pending 比 latest 多算了"已提交但未确认"的 tx
            BigInteger onchain = web3Service.getTransactionCount(address);
            redis.opsForValue().set(key, onchain.toString());
            log.info("Initialized nonce for {}: {}", address, onchain);
            return onchain;
        }

        // INCR 原子递增；返回值是 +1 后的值，所以 -1 才是当前要用的 nonce
        Long incremented = redis.opsForValue().increment(key);
        return BigInteger.valueOf(incremented - 1);
    }

    /**
     * 交易被节点拒绝时回退 nonce。
     *
     * <p><b>谨慎使用</b>：</p>
     * <ul>
     *   <li>只在确认 RPC 返回 "nonce too low / known" 等错误后调</li>
     *   <li>如果交易已经进 mempool（只是没上链），回退后下一次分配会冲突</li>
     * </ul>
     */
    public void rollbackNonce(String address) {
        String key = NONCE_KEY_PREFIX + address.toLowerCase();
        Long after = redis.opsForValue().decrement(key);
        log.warn("Rolled back nonce for {}: now {}", address, after);
    }

    /**
     * 从链上重新同步 nonce 状态（兜底操作）。
     *
     * <p>使用场景：</p>
     * <ul>
     *   <li>Redis 数据丢了 / 状态显然错乱</li>
     *   <li>手动通过钱包发了 tx，本地计数没跟上</li>
     * </ul>
     */
    public void resync(String address) throws IOException {
        String key = NONCE_KEY_PREFIX + address.toLowerCase();
        BigInteger onchain = web3Service.getTransactionCount(address);
        redis.opsForValue().set(key, onchain.toString());
        log.info("Resynced nonce for {}: {}", address, onchain);
    }
}
