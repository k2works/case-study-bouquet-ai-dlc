package com.example.bouquet.acceptance;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.account.domain.model.account.Totp;
import com.example.bouquet.customer.application.CustomerService;
import io.cucumber.spring.ScenarioScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 受入テストの利用者（得意先・スタッフ）と、ログインの操作
 *
 * <p>本物のセキュリティ設定で、ログイン・OTP・ログアウトを画面（MockMvc）の操作として行う。業務ロジックは持たない。
 * OTP の登録は、シナリオの時刻より前に済ませておく（登録で使った時間枠は、あとで使えないため）。
 */
@Component
@ScenarioScope
public class AcceptanceActors {

    public static final String PASSWORD = "correct-horse-1";
    /** どの時間枠の OTP とも一致しない（一致する確率が無視できる）値。 */
    private static final String WRONG_CODE = "000000";

    /** 利用者。名前（「ハナ」など）で呼ぶ。 */
    public static class Actor {
        public final String name;
        public final String loginId;
        public final Role role;
        public long accountId;
        public Long customerId;
        public OtpSecret secret;
        public List<String> recoveryCodes = List.of();
        public MockHttpSession session = new MockHttpSession();
        /** 直近に使った OTP。 */
        public String lastOtp;

        public Actor(String name, String loginId, Role role) {
            this.name = name;
            this.loginId = loginId;
            this.role = role;
        }
    }

    @Autowired
    WebApplicationContext context;
    @Autowired
    CustomerService customers;
    @Autowired
    AccountService accounts;
    @Autowired
    AcceptanceClock clock;

    private MockMvc mvc;
    private final Map<String, Actor> actors = new LinkedHashMap<>();

    /** 既定の利用者を持たない MockMvc（認証の検査のため）。 */
    public MockMvc mvc() {
        if (mvc == null) {
            mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        }
        return mvc;
    }

    // ---- 利用者の用意 ----

    public Actor actor(String name) {
        Actor actor = actors.get(name);
        if (actor == null) {
            throw new IllegalStateException("「" + name + "」が登録されていません");
        }
        return actor;
    }

    public boolean has(String name) {
        return actors.containsKey(name);
    }

    public Actor registerCustomer(String name, String loginId, String password, boolean withOtp) {
        Actor actor = new Actor(name, loginId, Role.CUSTOMER);
        actor.customerId = customers.register(name, loginId, password, null);
        actor.accountId = accounts.findAccountId(loginId).orElseThrow();
        actors.put(name, actor);
        if (withOtp) {
            enrollInPast(actor);
        }
        return actor;
    }

    public Actor registerCustomer(String name, boolean withOtp) {
        return registerCustomer(name, "customer-" + (actors.size() + 1), PASSWORD, withOtp);
    }

    public Actor registerStaff(String name, Role role) {
        Actor actor = new Actor(name, "staff-" + (actors.size() + 1), role);
        actor.accountId = accounts.register(actor.loginId, PASSWORD, role);
        actors.put(name, actor);
        enrollInPast(actor);
        return actor;
    }

    /** 5 分前の時刻で OTP を登録する（シナリオの時刻の OTP が、登録で使った時間枠と重ならないようにする）。 */
    public void enrollInPast(Actor actor) {
        Instant fixedBefore = clock.fixedInstant();
        Instant now = clock.instant();
        clock.setInstant(now.minus(Duration.ofMinutes(5)));
        try {
            String secret = accounts.beginOtpEnrollment();
            actor.secret = new OtpSecret(secret);
            actor.recoveryCodes = accounts.completeOtpEnrollment(actor.accountId, secret, code(actor, 0));
        } finally {
            clock.setInstant(fixedBefore);
        }
    }

    /** 今から {@code steps} 時間枠ずらした時刻の OTP。 */
    public String code(Actor actor, int steps) {
        return Totp.code(actor.secret, Totp.stepOf(clock.instant()) + steps, 6);
    }

    public String wrongCode(Actor actor) {
        return WRONG_CODE.equals(code(actor, 0)) ? "000001" : WRONG_CODE;
    }

    // ---- ログインの操作 ----

    public MvcResult login(Actor actor, String password) throws Exception {
        return mvc().perform(post("/login").session(actor.session).with(csrf())
                .param("loginId", actor.loginId).param("password", password)).andReturn();
    }

    public MvcResult submitOtp(Actor actor, String code) throws Exception {
        actor.lastOtp = code;
        return mvc().perform(post("/login/otp").session(actor.session).with(csrf()).param("code", code)).andReturn();
    }

    public MvcResult submitRecoveryCode(Actor actor, String code) throws Exception {
        return mvc().perform(post("/login/recovery").session(actor.session).with(csrf()).param("code", code))
                .andReturn();
    }

    /** パスワードと現在の OTP で、認証済みにする。 */
    public void fullLogin(Actor actor) throws Exception {
        login(actor, PASSWORD);
        submitOtp(actor, code(actor, 0));
    }

    public void logout(Actor actor) throws Exception {
        mvc().perform(post("/logout").session(actor.session).with(csrf())).andReturn();
        actor.session = new MockHttpSession();
    }

    /** ロールの権限で入れている（パスワードだけの確認ではない）か。 */
    public boolean isAuthenticated(Actor actor) throws Exception {
        MvcResult result = mvc().perform(get("/").session(actor.session)).andReturn();
        String location = result.getResponse().getHeader("Location");
        return result.getResponse().getStatus() == 302 && location != null
                && !location.endsWith("/login") && !location.contains("/login/");
    }

    // ---- 画面の操作（利用者として） ----

    public MvcResult open(Actor actor, String path) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        if (actor != null) {
            request = request.session(actor.session);
        }
        return mvc().perform(request).andReturn();
    }

    public MvcResult send(Actor actor, String path, boolean withCsrf, String... params) throws Exception {
        MockHttpServletRequestBuilder request = post(path).session(actor.session);
        if (withCsrf) {
            request = request.with(csrf());
        }
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mvc().perform(request).andReturn();
    }

    public MvcResult sendAnonymous(String path, String... params) throws Exception {
        MockHttpServletRequestBuilder request = post(path).with(csrf());
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mvc().perform(request).andReturn();
    }
}
