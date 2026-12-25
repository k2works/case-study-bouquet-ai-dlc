package com.example.bouquet.account.adapter.web;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.account.domain.model.account.Totp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 二段階認証の通しの検査（ログイン → OTP の登録 → OTP → 業務の画面 → ログアウト）
 *
 * <p>本物のセキュリティ設定・セッション・DB（H2）で、画面の操作として通す。OTP の入力は、登録した秘密鍵から計算する。
 */
@SpringBootTest
@Transactional
class AuthenticationFlowTest {

    private static final String PASSWORD = "correct-horse-battery";
    private static final Pattern SECRET = Pattern.compile("<code id=\"secret\">([A-Z2-7]+)</code>");
    private static final Pattern CODE = Pattern.compile("<code>([A-Z2-9]{5}-[A-Z2-9]{5})</code>");

    @Autowired
    WebApplicationContext context;
    @Autowired
    AccountService accounts;

    MockMvc mvc;
    MockHttpSession session;
    String loginId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        session = new MockHttpSession();
        loginId = "flow-" + UUID.randomUUID().toString().substring(0, 8);
        accounts.register(loginId, PASSWORD, Role.OWNER);
    }

    private MvcResult login(String password) throws Exception {
        return mvc.perform(post("/login").session(session).with(csrf())
                .param("loginId", loginId).param("password", password)).andReturn();
    }

    private String location(MvcResult result) {
        return result.getResponse().getHeader("Location");
    }

    private int statusOf(String path) throws Exception {
        return mvc.perform(get(path).session(session)).andReturn().getResponse().getStatus();
    }

    /** 認証アプリの登録まで済ませ、秘密鍵とリカバリコードを返す。 */
    private Enrolled enroll() throws Exception {
        assertThat(location(login(PASSWORD))).endsWith("/login/otp/enroll");
        String page = mvc.perform(get("/login/otp/enroll").session(session)).andReturn().getResponse()
                .getContentAsString();
        Matcher secret = SECRET.matcher(page);
        assertThat(secret.find()).as("登録の画面に秘密鍵が出る").isTrue();
        OtpSecret otpSecret = new OtpSecret(secret.group(1));
        MvcResult done = mvc.perform(post("/login/otp/enroll").session(session).with(csrf())
                .param("code", Totp.code(otpSecret, Totp.stepOf(Instant.now()), 6))).andReturn();
        assertThat(done.getResponse().getStatus()).isEqualTo(200);
        List<String> codes = new ArrayList<>();
        Matcher matcher = CODE.matcher(done.getResponse().getContentAsString());
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        return new Enrolled(otpSecret, codes);
    }

    private record Enrolled(OtpSecret secret, List<String> recoveryCodes) {
    }

    private void logout() throws Exception {
        mvc.perform(post("/logout").session(session).with(csrf())).andReturn();
        session = new MockHttpSession();
    }

    @Test
    void 初めてのログインは_パスワード_認証アプリの登録_で業務の画面に入れる() throws Exception {
        assertThat(location(login(PASSWORD))).endsWith("/login/otp/enroll");
        assertThat(statusOf("/admin/items")).as("OTP の確認前は入れない").isEqualTo(302);

        Enrolled enrolled = enroll();

        assertThat(enrolled.recoveryCodes()).as("リカバリコードは 10 個、一度だけ表示される").hasSize(10);
        assertThat(statusOf("/admin/items")).isEqualTo(200);
    }

    @Test
    void 認証アプリを登録した後は_パスワードとOTPで入る() throws Exception {
        Enrolled enrolled = enroll();
        logout();
        assertThat(statusOf("/admin/items")).as("ログアウトした後は入れない").isEqualTo(302);

        assertThat(location(login(PASSWORD))).endsWith("/login/otp");
        assertThat(statusOf("/admin/items")).as("パスワードだけでは入れない").isEqualTo(302);

        // 登録で使った時間枠は使えないため、次の時間枠の OTP を使う
        String next = Totp.code(enrolled.secret(), Totp.stepOf(Instant.now()) + 1, 6);
        MvcResult result = mvc.perform(post("/login/otp").session(session).with(csrf()).param("code", next))
                .andReturn();
        assertThat(location(result)).isEqualTo("/");
        assertThat(statusOf("/admin/items")).isEqualTo(200);
    }

    @Test
    void OTPが誤りなら入れず_理由は汎用の文言で示す() throws Exception {
        enroll();
        logout();
        login(PASSWORD);

        MvcResult result = mvc.perform(post("/login/otp").session(session).with(csrf()).param("code", "000000"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentAsString()).contains("認証コードが正しくありません");
        assertThat(statusOf("/admin/items")).isEqualTo(302);
    }

    @Test
    void パスワードが誤りなら_存在しないIDと同じ応答になる() throws Exception {
        MvcResult wrongPassword = login("wrong-password-123");
        loginId = "no-such-" + UUID.randomUUID();
        MvcResult unknownLoginId = login("wrong-password-123");

        assertThat(location(wrongPassword)).endsWith("/login?error");
        assertThat(location(unknownLoginId)).isEqualTo(location(wrongPassword));
        String page = mvc.perform(get("/login?error")).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("ログイン ID またはパスワードが正しくありません");
    }

    @Test
    void 連続して失敗するとロックされ_正しいパスワードでも入れない() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("wrong-password-123");
        }

        MvcResult result = login(PASSWORD);

        assertThat(location(result)).endsWith("/login?error");
    }

    @Test
    void リカバリコードで入れ_同じコードは二度使えない() throws Exception {
        Enrolled enrolled = enroll();
        String recovery = enrolled.recoveryCodes().getFirst();
        logout();
        login(PASSWORD);

        MvcResult first = mvc.perform(post("/login/recovery").session(session).with(csrf()).param("code", recovery))
                .andReturn();
        assertThat(location(first)).isEqualTo("/");
        assertThat(statusOf("/admin/items")).isEqualTo(200);

        logout();
        login(PASSWORD);
        MvcResult again = mvc.perform(post("/login/recovery").session(session).with(csrf()).param("code", recovery))
                .andReturn();
        assertThat(again.getResponse().getStatus()).isEqualTo(200);
        assertThat(again.getResponse().getContentAsString()).contains("リカバリコードが正しくありません");
        assertThat(statusOf("/admin/items")).isEqualTo(302);
    }

    @Test
    void パスワードの確認とOTPの確認のたびに_セッションIDを作り直す() throws Exception {
        String beforeLogin = session.getId();
        login(PASSWORD);
        String afterPassword = session.getId();
        assertThat(afterPassword).as("パスワードの確認で、セッション ID が変わる").isNotEqualTo(beforeLogin);

        enrollOnly();
        assertThat(session.getId()).as("OTP の確認で、セッション ID がもう一度変わる").isNotEqualTo(afterPassword);
    }

    private void enrollOnly() throws Exception {
        String page = mvc.perform(get("/login/otp/enroll").session(session)).andReturn().getResponse()
                .getContentAsString();
        Matcher secret = SECRET.matcher(page);
        assertThat(secret.find()).isTrue();
        mvc.perform(post("/login/otp/enroll").session(session).with(csrf()).param("code",
                Totp.code(new OtpSecret(secret.group(1)), Totp.stepOf(Instant.now()), 6))).andReturn();
    }

    @Test
    void OTP未登録の利用者は_OTPの画面ではなく登録の画面へ案内される() throws Exception {
        login(PASSWORD);

        MvcResult result = mvc.perform(get("/login/otp").session(session)).andReturn();

        assertThat(location(result)).endsWith("/login/otp/enroll");
    }

    @Test
    void 登録の確認コードが誤りなら登録されない() throws Exception {
        login(PASSWORD);
        mvc.perform(get("/login/otp/enroll").session(session)).andReturn();

        MvcResult result = mvc.perform(post("/login/otp/enroll").session(session).with(csrf()).param("code", "000000"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentAsString()).contains("認証コードが正しくありません");
        assertThat(accounts.otpEnabled(accounts.findAccountId(loginId).orElseThrow())).isFalse();
    }

    @Test
    void 認証の画面に_パスワードやリカバリコードの平文は残らない() throws Exception {
        Enrolled enrolled = enroll();

        String items = mvc.perform(get("/admin/items").session(session)).andReturn().getResponse()
                .getContentAsString();

        assertThat(items).doesNotContain(PASSWORD).doesNotContain(enrolled.recoveryCodes().getFirst());
    }
}
