package com.example.bouquet.account.adapter.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 二段階の認証が終わった利用者を、ロールの権限でセッションに入れる
 *
 * <p>セッション ID を作り直し（セッション固定の防止）、権限を PRE_AUTH からロールに差し替える。
 */
@Component
public class SessionAuthenticator {

    private final SecurityContextRepository repository;

    SessionAuthenticator(SecurityContextRepository repository) {
        this.repository = repository;
    }

    public void complete(AccountPrincipal principal, HttpServletRequest request, HttpServletResponse response) {
        request.changeSessionId();
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name())));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        repository.saveContext(context, request, response);
    }
}
