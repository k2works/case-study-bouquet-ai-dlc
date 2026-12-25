package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.AccountSummary;
import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.domain.model.account.Role;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InitialOwnerRunnerTest {

    private final AccountService accounts = mock(AccountService.class);

    private void run(String loginId, String password) {
        new InitialOwnerRunner(accounts, loginId, password).run(new DefaultApplicationArguments());
    }

    @Test
    void 経営者がいなければ_設定から作る() {
        when(accounts.list()).thenReturn(List.of());

        run("owner", "correct-horse-battery");

        verify(accounts).register("owner", "correct-horse-battery", Role.OWNER);
    }

    @Test
    void 経営者がすでにいれば_作らない() {
        when(accounts.list()).thenReturn(List.of(new AccountSummary(1L, "owner", Role.OWNER, true, false)));

        run("other", "correct-horse-battery");

        verify(accounts, never()).register(any(), any(), any());
    }

    @Test
    void 設定がなければ_何もしない() {
        run("", "");
        run("owner", "");
        run("", "correct-horse-battery");

        verify(accounts, never()).register(any(), any(), any());
    }

    @Test
    void 方針に反するパスワードなら_起動を止め_メッセージにパスワードを含めない() {
        when(accounts.list()).thenReturn(List.of());
        when(accounts.register(any(), any(), any())).thenThrow(new AccountViolation("password", "短すぎます"));

        assertThatThrownBy(() -> run("owner", "short-secret"))
                .isInstanceOf(IllegalStateException.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("short-secret").contains("password"));
    }
}
