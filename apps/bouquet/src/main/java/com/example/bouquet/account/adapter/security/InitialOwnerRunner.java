package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.domain.model.account.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 初期の経営者のアカウントを、環境変数から作る
 *
 * <p>経営者が 1 人もいないときだけ、{@code INITIAL_OWNER_LOGIN_ID} と {@code INITIAL_OWNER_PASSWORD} から作る
 * （ADR-0007）。パスワードは、コードにも設定ファイルにも置かず、ログにも出さない。作った経営者は、初回のログインで
 * 認証アプリを登録する。設定がなければ何もしない。
 */
@Component
class InitialOwnerRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(InitialOwnerRunner.class);

    private final AccountService accounts;
    private final String loginId;
    private final String password;

    InitialOwnerRunner(AccountService accounts,
                       @Value("${bouquet.account.initial-owner.login-id:}") String loginId,
                       @Value("${bouquet.account.initial-owner.password:}") String password) {
        this.accounts = accounts;
        this.loginId = loginId;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (loginId.isBlank() || password.isBlank()) {
            return;
        }
        if (accounts.list().stream().anyMatch(a -> a.role() == Role.OWNER)) {
            return;
        }
        try {
            accounts.register(loginId, password, Role.OWNER);
            LOG.info("初期の経営者のアカウントを作成しました（ログイン ID: {}）", loginId);
        } catch (AccountViolation e) {
            // パスワードそのものは、メッセージに出さない
            throw new IllegalStateException("初期の経営者のアカウントを作れません（" + e.field() + "）: " + e.getMessage());
        }
    }
}
