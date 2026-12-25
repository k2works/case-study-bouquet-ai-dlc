package com.example.bouquet;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 画面（Web 層）の単体テスト用の、認証を要しない設定
 *
 * <p>画面の表示・入力の検査と、認証・認可の検査を分ける。認可は {@code AccessControlTest}（本物の設定）で確かめる。
 */
@TestConfiguration
@EnableWebSecurity
public class PermitAllSecurityTestConfig {

    @Bean
    SecurityFilterChain permitAllFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable());
        return http.build();
    }
}
