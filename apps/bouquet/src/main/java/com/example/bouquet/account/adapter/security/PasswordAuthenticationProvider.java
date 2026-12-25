package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.PasswordCheck;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * パスワードの確認（1 段階目）
 *
 * <p>確認できても、与える権限は {@link AccountPrincipal#PRE_AUTH} だけ。OTP の確認（2 段階目）を通って初めて
 * ロールの権限になる（ADR-0007）。失敗の理由（誤り・ロック・存在しない）は区別しない。
 */
@Component
class PasswordAuthenticationProvider implements AuthenticationProvider {

    private final AccountService accounts;

    PasswordAuthenticationProvider(AccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String loginId = authentication.getName();
        Object credentials = authentication.getCredentials();
        PasswordCheck check = accounts.verifyPassword(loginId, credentials == null ? null : credentials.toString());
        if (!check.verified()) {
            throw new BadCredentialsException("ログイン ID またはパスワードが正しくありません");
        }
        AccountPrincipal principal = new AccountPrincipal(check.accountId(), check.loginId(), check.role(),
                check.otpEnabled());
        return UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority(AccountPrincipal.PRE_AUTH)));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
