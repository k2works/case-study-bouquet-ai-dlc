package com.example.bouquet.account.adapter.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** ロックを使った妨害（H4）への対策。同じ送信元からの失敗が上限に達すると、その送信元のログインを受け付けない。 */
@SpringBootTest(properties = "bouquet.account.login-throttle.max-failures=3")
class LoginThrottleTest {

    @Autowired
    WebApplicationContext context;
    @Autowired
    LoginAttemptLimiter limiter;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        limiter.reset();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void tearDown() {
        limiter.reset();
    }

    private String attempt(String remoteAddr, String loginId) throws Exception {
        return mvc.perform(post("/login").with(csrf()).with(r -> {
            r.setRemoteAddr(remoteAddr);
            return r;
        }).param("loginId", loginId).param("password", "wrong-password-9")).andReturn().getResponse()
                .getRedirectedUrl();
    }

    @Test
    void 失敗が上限に達するまでは_通常の失敗として扱う() throws Exception {
        assertThat(attempt("10.0.0.1", "no-such-1")).endsWith("/login?error");
        assertThat(attempt("10.0.0.1", "no-such-2")).endsWith("/login?error");
        assertThat(attempt("10.0.0.1", "no-such-3")).endsWith("/login?error");
    }

    @Test
    void 上限に達した送信元は_別のログインIDでも受け付けない() throws Exception {
        for (int i = 0; i < 3; i++) {
            attempt("10.0.0.1", "no-such-" + i);
        }

        assertThat(attempt("10.0.0.1", "another-account")).endsWith("/login?throttled");
    }

    @Test
    void ほかの送信元は_影響を受けない() throws Exception {
        for (int i = 0; i < 3; i++) {
            attempt("10.0.0.1", "no-such-" + i);
        }

        assertThat(attempt("10.0.0.2", "another-account")).endsWith("/login?error");
    }

    @Test
    void 抑制の中でも_ログイン画面は開ける() throws Exception {
        for (int i = 0; i < 3; i++) {
            attempt("10.0.0.1", "no-such-" + i);
        }

        assertThat(mvc.perform(get("/login").with(r -> {
            r.setRemoteAddr("10.0.0.1");
            return r;
        })).andReturn().getResponse().getStatus()).isEqualTo(200);
    }
}
