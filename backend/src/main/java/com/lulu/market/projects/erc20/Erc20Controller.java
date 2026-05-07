package com.lulu.market.projects.erc20;

import com.lulu.market.projects.erc20.dto.Erc20Dtos;
import com.lulu.market.projects.erc20.entity.Erc20Event;
import com.lulu.market.projects.erc20.repository.Erc20EventRepository;
import com.lulu.market.projects.erc20.service.Erc20ReadService;
import com.lulu.market.shared.common.exception.ApiException;
import com.lulu.market.shared.common.util.AddressUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ERC20 项目对外 REST API。
 *
 * <p><b>路由表：</b></p>
 * <table>
 *   <tr><th>方法</th><th>路径</th><th>认证</th><th>说明</th></tr>
 *   <tr><td>GET</td><td>/api/erc20/info</td><td>公开</td><td>合约元信息（name/symbol/decimals/totalSupply/owner）</td></tr>
 *   <tr><td>GET</td><td>/api/erc20/balance/{address}</td><td>公开</td><td>查任意地址余额</td></tr>
 *   <tr><td>GET</td><td>/api/erc20/events</td><td>需 JWT</td><td>事件历史（可按 type/address 过滤）</td></tr>
 *   <tr><td>GET</td><td>/api/erc20/events/me</td><td>需 JWT</td><td>当前登录用户参与的事件</td></tr>
 * </table>
 *
 * <p><b>认证策略：</b>哪些路径公开、哪些要 JWT，定义在
 * {@link com.lulu.market.shared.config.SecurityConfig} 的 {@code permitAll} 白名单里。
 * 这里只负责业务逻辑，不重复声明权限。</p>
 *
 * <p><b>{@code @RequiredArgsConstructor} (Lombok)：</b>给所有 final 字段生成构造器。
 * Spring 4.3+ 单构造器自动注入，比写 {@code @Autowired} 简洁。</p>
 */
@RestController
@RequestMapping("/api/erc20")
@RequiredArgsConstructor
public class Erc20Controller {

    private final Erc20ReadService readService;
    private final Erc20EventRepository eventRepo;

    /**
     * 合约元信息。每个字段都是一次 web3j eth_call。性能不敏感时直接读链；
     * 高频访问可以加 caffeine cache（key 用合约地址 + chainId，TTL 5~10s）。
     */
    @GetMapping("/info")
    public Erc20Dtos.TokenInfo info() {
        return Erc20Dtos.TokenInfo.builder()
            .contract(readService.contractAddress())
            .name(readService.name())
            .symbol(readService.symbol())
            .decimals(readService.decimals())
            .totalSupply(readService.totalSupply())
            .owner(readService.owner())
            .build();
    }

    /**
     * 查任意地址的代币余额。
     * 公开接口 — 链上数据本身就是公开的，没必要鉴权。
     */
    @GetMapping("/balance/{address}")
    public Erc20Dtos.BalanceResponse balance(@PathVariable String address) {
        if (!AddressUtils.isValid(address)) {
            // 抛 ApiException，由 GlobalExceptionHandler 翻译成 400 JSON 响应
            throw ApiException.badRequest("Invalid address: " + address);
        }
        return Erc20Dtos.BalanceResponse.builder()
            .address(address.toLowerCase())
            .balance(readService.balanceOf(address))
            .decimals(readService.decimals())
            .build();
    }

    /**
     * 事件历史（需要登录）。
     *
     * <p>这里登录是为了演示需求，链上事件本身是公开的。
     * 真实业务可能想按用户限速、或限制只能查跟自己相关的事件 — 那时鉴权就必要了。</p>
     *
     * @param type 可选 MINT/BURN/TRANSFER；不传则全部
     * @param address 可选，过滤 from 或 to 是该地址的事件；空串当不过滤的哨兵
     * @param page  分页页码（从 0 开始）
     * @param size  每页大小（最大 100）
     */
    @GetMapping("/events")
    public List<Erc20Dtos.EventItem> events(
        @RequestParam(required = false) String type,
        @RequestParam(required = false) String address,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        // 字符串 → 枚举。type=null 走全量分支
        Erc20Event.Type t = type == null ? null : Erc20Event.Type.valueOf(type.toUpperCase());
        // null/blank → "" 哨兵（详见 Erc20EventRepository 注释，避免 PG bytea 报错）
        String addr = (address == null || address.isBlank()) ? "" : address;
        Page<Erc20Event> result = eventRepo.search(
            readService.contractAddress(), t, addr,
            PageRequest.of(page, Math.min(size, 100)));
        // 实体 → DTO，避免泄漏 JPA 内部细节
        return result.getContent().stream().map(Erc20Dtos.EventItem::from).toList();
    }

    /**
     * 当前登录用户参与的事件。
     *
     * <p>{@code @AuthenticationPrincipal String currentAddress}：
     * 从 SecurityContext 拿当前主体。
     * 在 {@link com.lulu.market.shared.auth.JwtAuthFilter} 里设置的 principal 就是钱包地址字符串
     * （JWT 的 {@code sub} claim），所以这里直接用 String 类型接收。</p>
     */
    @GetMapping("/events/me")
    public List<Erc20Dtos.EventItem> myEvents(
        @AuthenticationPrincipal String currentAddress,
        @RequestParam(required = false) String type,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        // 理论上 SecurityConfig 已经保证未登录访问不到这里，这里再 double check 防止配置漂移
        if (currentAddress == null) throw ApiException.unauthorized("Not authenticated");
        Erc20Event.Type t = type == null ? null : Erc20Event.Type.valueOf(type.toUpperCase());
        Page<Erc20Event> result = eventRepo.search(
            readService.contractAddress(), t, currentAddress,
            PageRequest.of(page, Math.min(size, 100)));
        return result.getContent().stream().map(Erc20Dtos.EventItem::from).toList();
    }
}
