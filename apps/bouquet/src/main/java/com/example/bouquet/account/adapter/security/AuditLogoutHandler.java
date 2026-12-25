package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.application.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.stereotype.Component;

/** ログアウトを監査ログに残す。 */
@Component
class AuditLogoutHandler implements LogoutHandler {

    private final AccountService accounts;

    AuditLogoutHandler(AccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            accounts.recordLogout(principal.accountId());
        }
    }
}
