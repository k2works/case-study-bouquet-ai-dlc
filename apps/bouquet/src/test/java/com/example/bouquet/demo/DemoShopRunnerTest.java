package com.example.bouquet.demo;

import com.example.bouquet.account.adapter.security.DemoLogin;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.customer.application.CustomerService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoShopRunnerTest {

    private static final String SECRET = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T10:00:10Z"), ZoneOffset.UTC);

    private final AccountService accounts = mock(AccountService.class);
    private final CustomerService customers = mock(CustomerService.class);

    private void run(boolean enabled, String shopLoginId) {
        DemoLogin demo = new DemoLogin(new MockEnvironment(), CLOCK, enabled, "demo-owner", "demo-owner-password",
                SECRET, shopLoginId, "demo-shop-password");
        new DemoShopRunner(customers, accounts, demo).run(new DefaultApplicationArguments());
    }

    @Test
    void 有効でアカウントがなければ_顧客を登録して認証コードを登録する() {
        when(accounts.findAccountId("demo-shop")).thenReturn(Optional.empty(), Optional.of(9L));

        run(true, "demo-shop");

        verify(customers).register("デモ ショップ", "demo-shop", "demo-shop-password", "demo-shop@example.com");
        verify(accounts).completeOtpEnrollment(org.mockito.ArgumentMatchers.eq(9L), org.mockito.ArgumentMatchers.eq(SECRET),
                anyString());
    }

    @Test
    void すでにあれば_何もしない() {
        when(accounts.findAccountId("demo-shop")).thenReturn(Optional.of(9L));

        run(true, "demo-shop");

        verify(customers, never()).register(any(), any(), any(), any());
        verify(accounts, never()).completeOtpEnrollment(anyLong(), any(), any());
    }

    @Test
    void 無効か_顧客のログインIDが空なら_何もしない() {
        run(false, "demo-shop");
        run(true, "");

        verify(customers, never()).register(any(), any(), any(), any());
    }
}
