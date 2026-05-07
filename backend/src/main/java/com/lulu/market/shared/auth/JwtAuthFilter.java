package com.lulu.market.shared.auth;

import com.lulu.market.shared.auth.service.JwtBlacklistService;
import com.lulu.market.shared.auth.service.JwtService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

/**
 * Spring Security 过滤器：解析 JWT 并设置 SecurityContext。
 *
 * <p><b>请求处理流程：</b></p>
 * <pre>
 *  HTTP request
 *       │
 *       ▼
 *  Spring Security Filter Chain
 *       │
 *       ▼
 *  ┌─ JwtAuthFilter（这个类）─────────┐
 *  │  1. 读 Authorization header     │
 *  │  2. 解析 JWT 拿 claims          │
 *  │  3. 检查黑名单                  │
 *  │  4. 把 (address, jti) 写入       │
 *  │     SecurityContextHolder       │
 *  └──────────────────────────────────┘
 *       │
 *       ▼
 *  AuthorizationFilter（按 SecurityConfig 规则放行 / 拒绝）
 *       │
 *       ▼
 *  Controller method
 *       │  @AuthenticationPrincipal String address ← 从 SecurityContext 取
 *       ▼
 *  Response
 * </pre>
 *
 * <p><b>关键点：</b></p>
 * <ul>
 *   <li>{@link OncePerRequestFilter}：保证同一请求只跑一次（避免 forward / include 重复执行）</li>
 *   <li>验证失败不抛异常，只是不设 SecurityContext。后续 AuthorizationFilter 会把请求当成匿名，
 *       公开接口照常返回，受保护接口返回 401</li>
 *   <li>UsernamePasswordAuthenticationToken 三个参数：principal（地址）/ credentials（jti）/ authorities（权限）</li>
 *   <li>{@link Collections#emptyList()} 表示无角色 — 本项目登录态本身就够，没有 RBAC</li>
 * </ul>
 *
 * <p><b>为什么用 {@code @Component} 注册 bean，
 * 而由 {@link com.lulu.market.shared.config.SecurityConfig} 在 chain 里 addFilterBefore：</b>
 * 这是 Spring Security 标准做法 — Filter 注册成 bean 才能依赖注入，
 * 但安装到 chain 必须显式声明位置（filterBefore / filterAfter）。
 * 不能 only 用 {@code @Component}，否则 Spring Boot 会把它当成普通 servlet filter 装错位置。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final JwtBlacklistService blacklist;

    @Override
    protected void doFilterInternal(HttpServletRequest req,
                                    HttpServletResponse res,
                                    FilterChain chain) throws ServletException, IOException {
        String header = req.getHeader("Authorization");

        // 没带 token 就直接放行 — 后续 AuthorizationFilter 会按白名单决定是否允许
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7); // 去掉 "Bearer " 前缀（7 字符）
            try {
                // parseClaims 内部已经做了签名 + 过期校验，过期会抛 ExpiredJwtException
                Claims claims = jwtService.parseClaims(token);

                // 黑名单：登出后可以把 jti 加入黑名单，让未到期的 token 立即作废
                if (blacklist.isRevoked(claims.getId())) {
                    log.debug("Rejected revoked JWT jti={}", claims.getId());
                } else {
                    // 把"已认证"信息写入 SecurityContext
                    // principal = 钱包地址；credentials = jti（用于注销时识别该 token）
                    UsernamePasswordAuthenticationToken auth =
                        new UsernamePasswordAuthenticationToken(claims.getSubject(), claims.getId(), Collections.emptyList());
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (Exception e) {
                // 任何解析失败都视为"未登录"。具体原因日志记一下方便排查
                // 常见：token 过期 / 签名错误 / 格式错误
                log.debug("Invalid JWT: {}", e.getMessage());
            }
        }

        // 不管认证成功失败都继续 chain — 让后续 filter / Controller 按上下文里有没有 auth 决定行为
        chain.doFilter(req, res);
    }
}
