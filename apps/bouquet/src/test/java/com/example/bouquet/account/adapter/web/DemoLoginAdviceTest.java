package com.example.bouquet.account.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.account.adapter.security.AccountPrincipal;
import com.example.bouquet.account.adapter.security.DemoLogin;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.domain.model.account.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** デモ・開発環境のログイン画面の自動入力。 */
@WebMvcTest({LoginController.class, OtpController.class})
@Import({PermitAllSecurityTestConfig.class, DemoLoginAdviceTest.WithDemo.class})
class DemoLoginAdviceTest {

    private static final String SECRET = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";

    static class WithDemo {
        @org.springframework.context.annotation.Bean
        DemoLogin demoLogin() {
            return new DemoLogin(new MockEnvironment(),
                    Clock.fixed(Instant.parse("2026-12-25T10:00:10Z"), ZoneOffset.UTC),
                    true, "demo-owner", "demo-owner-password", SECRET, "demo-shop", "demo-shop-password");
        }
    }

    @Autowired
    MockMvc mvc;
    @MockitoBean
    AccountService accounts;
    @MockitoBean
    com.example.bouquet.account.adapter.security.SessionAuthenticator authenticator;

    @Test
    void ログイン画面は_ログインIDとパスワードが入力済み() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"demo-owner\"")))
                .andExpect(content().string(containsString("value=\"demo-owner-password\"")));
    }

    @Test
    void ログイン画面は_顧客として試すリンクを出し_demo_shopを指定するとその資格情報が入力済み() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(content().string(containsString("/login?demo=shop")))
                .andExpect(content().string(not(containsString("value=\"demo-shop\""))));
        mvc.perform(get("/login").param("demo", "shop"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"demo-shop\"")))
                .andExpect(content().string(containsString("value=\"demo-shop-password\"")))
                .andExpect(content().string(not(containsString("value=\"demo-owner\""))));
    }

    @Test
    void 認証コードの画面は_顧客のデモのアカウントにも現在のコードが入力済み() throws Exception {
        String code = com.example.bouquet.account.domain.model.account.Totp.code(
                new com.example.bouquet.account.domain.model.account.OtpSecret(SECRET),
                com.example.bouquet.account.domain.model.account.Totp.stepOf(Instant.parse("2026-12-25T10:00:10Z")), 6);

        mvc.perform(get("/login/otp").with(authentication(preAuth("demo-shop"))))
                .andExpect(content().string(containsString("value=\"" + code + "\"")));
    }

    @Test
    void 認証コードの画面は_デモのアカウントなら現在のコードが入力済み() throws Exception {
        String code = com.example.bouquet.account.domain.model.account.Totp.code(
                new com.example.bouquet.account.domain.model.account.OtpSecret(SECRET),
                com.example.bouquet.account.domain.model.account.Totp.stepOf(Instant.parse("2026-12-25T10:00:10Z")), 6);

        mvc.perform(get("/login/otp").with(authentication(preAuth("demo-owner"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + code + "\"")));
    }

    @Test
    void 認証コードの画面は_デモ以外のアカウントには入力しない() throws Exception {
        String demoCode = com.example.bouquet.account.domain.model.account.Totp.code(
                new com.example.bouquet.account.domain.model.account.OtpSecret(SECRET),
                com.example.bouquet.account.domain.model.account.Totp.stepOf(Instant.parse("2026-12-25T10:00:10Z")), 6);

        mvc.perform(get("/login/otp").with(authentication(preAuth("someone-else"))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("value=\"" + demoCode + "\""))));
    }

    private UsernamePasswordAuthenticationToken preAuth(String loginId) {
        AccountPrincipal principal = new AccountPrincipal(1L, loginId, Role.OWNER, true);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("PRE_AUTH")));
    }
}
