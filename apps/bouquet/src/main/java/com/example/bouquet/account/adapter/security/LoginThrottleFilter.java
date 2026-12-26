package com.example.bouquet.account.adapter.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * パスワードの確認（POST /login）の前に、送信元ごとの失敗の上限を確かめる。
 *
 * <p>上限に達した送信元は、パスワードを確かめずに、ログイン画面へ戻す。アカウントの失敗の回数は増やさないので、
 * 攻撃者が 1 つの送信元から多数のアカウントをロックすることを抑えられる。ログイン画面を開くこと（GET）は止めない。
 */
class LoginThrottleFilter extends OncePerRequestFilter {

    private final LoginAttemptLimiter limiter;

    LoginThrottleFilter(LoginAttemptLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && (request.getContextPath() + "/login").equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (limiter.isBlocked(request.getRemoteAddr())) {
            response.sendRedirect(request.getContextPath() + "/login?throttled");
            return;
        }
        chain.doFilter(request, response);
    }
}
