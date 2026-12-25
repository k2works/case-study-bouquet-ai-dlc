package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.account.domain.model.account.Totp;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoOwnerRunnerTest {

    // 登録に使う時間枠は、入力済みの現在のコード（DemoLogin）と別にする。同じだと、使用済みとして拒まれる

    private static final String SECRET = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T10:00:10Z"), ZoneOffset.UTC);

    private final AccountService accounts = mock(AccountService.class);

    private void run(boolean enabled) {
        DemoLogin demo = new DemoLogin(new MockEnvironment(), CLOCK, enabled, "demo-owner", "demo-owner-password",
                SECRET);
        new DemoOwnerRunner(accounts, demo, CLOCK).run(new DefaultApplicationArguments());
    }

    @Test
    void 有効でアカウントがなければ_経営者を作り_固定の秘密鍵でOTPを登録する() {
        when(accounts.findAccountId("demo-owner")).thenReturn(Optional.empty());
        when(accounts.register("demo-owner", "demo-owner-password", Role.OWNER)).thenReturn(7L);

        run(true);

        verify(accounts).completeOtpEnrollment(7L, SECRET,
                Totp.code(new OtpSecret(SECRET), Totp.stepOf(CLOCK.instant()) - 1, 6));
    }

    @Test
    void すでにアカウントがあれば_何もしない() {
        when(accounts.findAccountId("demo-owner")).thenReturn(Optional.of(7L));

        run(true);

        verify(accounts, never()).register(any(), any(), any());
        verify(accounts, never()).completeOtpEnrollment(org.mockito.ArgumentMatchers.anyLong(), any(), any());
    }

    @Test
    void 無効なら_何もしない() {
        run(false);

        verify(accounts, never()).register(any(), any(), any());
    }
}
