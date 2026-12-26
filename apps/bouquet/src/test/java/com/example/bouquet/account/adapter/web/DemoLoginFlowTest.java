package com.example.bouquet.account.adapter.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * dev プロファイル（開発・デモ環境）で、入力済みの値のまま、ログインから業務の画面まで入れること
 *
 * <p>起動時に作られるデモの経営者（DB に残る）は、最後に消す。共有の H2 に残すと、他のテストの件数を狂わせる。
 */
// dev ではデモデータも登録されるが、このテストはログインの流れだけを見る。共有の H2 に業務データを残さないよう、登録しない
@SpringBootTest(properties = "bouquet.demo-data.enabled=false")
@ActiveProfiles("dev")
class DemoLoginFlowTest {

    private static final Pattern VALUE = Pattern.compile("name=\"(loginId|password|code)\"[^>]*value=\"([^\"]*)\"");

    @Autowired
    WebApplicationContext context;
    @Autowired
    JdbcTemplate jdbc;

    @AfterAll
    static void cleanUp(@Autowired JdbcTemplate jdbc) {
        jdbc.update("DELETE FROM acc_recovery_code");
        jdbc.update("DELETE FROM acc_audit_log");
        jdbc.update("DELETE FROM acc_account");
    }

    private static String valueOf(String page, String name) {
        Matcher m = VALUE.matcher(page);
        while (m.find()) {
            if (m.group(1).equals(name)) {
                return m.group(2);
            }
        }
        throw new AssertionError(name + " が入力済みでない");
    }

    @Test
    void 入力済みの値のまま送るだけで_ログインから業務の画面に入れる() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        MockHttpSession session = new MockHttpSession();

        String loginPage = mvc.perform(get("/login").session(session)).andReturn().getResponse().getContentAsString();
        MvcResult first = mvc.perform(post("/login").session(session).with(csrf())
                .param("loginId", valueOf(loginPage, "loginId"))
                .param("password", valueOf(loginPage, "password"))).andReturn();
        assertThat(first.getResponse().getHeader("Location")).endsWith("/login/otp");

        String otpPage = mvc.perform(get("/login/otp").session(session)).andReturn().getResponse().getContentAsString();
        MvcResult second = mvc.perform(post("/login/otp").session(session).with(csrf())
                .param("code", valueOf(otpPage, "code"))).andReturn();

        assertThat(second.getResponse().getHeader("Location")).isEqualTo("/");
        assertThat(mvc.perform(get("/admin/orders").session(session)).andReturn().getResponse().getStatus())
                .isEqualTo(200);
    }
}
