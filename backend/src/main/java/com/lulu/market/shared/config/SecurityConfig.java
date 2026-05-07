package com.lulu.market.shared.config;

import com.lulu.market.shared.auth.JwtAuthFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(c -> {})  // 启用，由 CorsConfig 提供具体策略
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // /auth/logout 需要登录，其他 auth 接口公开
                .requestMatchers("/api/auth/nonce", "/api/auth/verify", "/api/auth/refresh").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/nfts/**", "/api/listings/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/erc20/info", "/api/erc20/balance/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/merkle-airdrop/**").permitAll()
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/actuator/**").permitAll()
                // 其他都要登录
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
