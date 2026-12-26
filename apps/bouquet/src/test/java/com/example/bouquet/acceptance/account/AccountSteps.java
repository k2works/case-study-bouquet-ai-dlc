package com.example.bouquet.acceptance.account;

import com.example.bouquet.acceptance.AcceptanceActors;
import com.example.bouquet.acceptance.AcceptanceActors.Actor;
import com.example.bouquet.acceptance.AcceptanceClock;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.domain.model.account.Role;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 認証（パスワード + OTP）と認可（ロール）のステップ定義
 *
 * <p>画面（本物のセキュリティ設定）から DB（H2）まで通して確かめる。業務ロジックは持たない。
 */
public class AccountSteps {

    private static final Map<String, Role> STAFF = Map.of(
            "仕入スタッフ", Role.PROCUREMENT_STAFF, "受注スタッフ", Role.ORDER_STAFF,
            "経営者", Role.OWNER, "フローリスト", Role.FLORIST);

    @Autowired
    AcceptanceActors actors;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    AcceptanceClock clock;
    @Autowired
    AccountService accounts;
    @Autowired
    JdbcTemplate jdbc;

    private MvcResult last;
    private String registrationFailure;
    private String lastPage = "";

    private void remember(MvcResult result) throws Exception {
        last = result;
        lastPage = result.getResponse().getContentAsString();
    }

    // ---- 認証：前提 ----

    @前提("^得意先「([^」]*)」のアカウントがパスワード「([^」]*)」と OTP の登録で作られている$")
    public void 得意先のアカウントがある(String name, String password) {
        actors.registerCustomer(name, "hana-actor", password, true);
    }

    @前提("^「([^」]*)」のパスワードが確認済みである$")
    public void パスワードが確認済み(String name) throws Exception {
        actors.login(actors.actor(name), AcceptanceActors.PASSWORD);
    }

    @前提("^「([^」]*)」が現在の OTP で認証済みになった後にログアウトしている$")
    public void 認証済みになった後にログアウトしている(String name) throws Exception {
        Actor actor = actors.actor(name);
        actors.fullLogin(actor);
        assertThat(actors.isAuthenticated(actor)).isTrue();
        actors.logout(actor);
    }

    @前提("^「([^」]*)」にリカバリコードが発行されている$")
    public void リカバリコードが発行されている(String name) {
        assertThat(actors.actor(name).recoveryCodes).hasSize(10);
    }

    @前提("^(仕入スタッフ|受注スタッフ|経営者|フローリスト)が認証済みである$")
    public void スタッフが認証済みである(String label) throws Exception {
        Actor actor = actors.registerStaff(label, STAFF.get(label));
        actors.fullLogin(actor);
        assertThat(actors.isAuthenticated(actor)).as(label + "が認証済みになること").isTrue();
    }

    @前提("^得意先「([^」]*)」が認証済みである$")
    public void 得意先が認証済みである(String name) throws Exception {
        Actor actor = actors.has(name) ? actors.actor(name) : actors.registerCustomer(name, true);
        actors.fullLogin(actor);
        assertThat(actors.isAuthenticated(actor)).as(name + "が認証済みになること").isTrue();
    }

    // ---- 認証：操作 ----

    @前提("^得意先「([^」]*)」のアカウントがパスワード「([^」]*)」で OTP の登録なしで作られている$")
    public void OTPなしのアカウントがある(String name, String password) {
        actors.registerCustomer(name, "no-otp-actor", password, false);
    }

    @もし("^「([^」]*)」がパスワード「([^」]*)」でログインする$")
    public void パスワードでログインする(String name, String password) throws Exception {
        remember(actors.login(actors.actor(name), password));
    }

    @もし("^「([^」]*)」が現在の OTP を入力する$")
    public void 現在のOTPを入力する(String name) throws Exception {
        Actor actor = actors.actor(name);
        remember(actors.submitOtp(actor, actors.code(actor, 0)));
    }

    @もし("^「([^」]*)」が誤った OTP を入力する$")
    public void 誤ったOTPを入力する(String name) throws Exception {
        Actor actor = actors.actor(name);
        remember(actors.submitOtp(actor, actors.wrongCode(actor)));
    }

    @もし("^「([^」]*)」が 30 秒前の OTP を入力する$")
    public void 三十秒前のOTPを入力する(String name) throws Exception {
        Actor actor = actors.actor(name);
        remember(actors.submitOtp(actor, actors.code(actor, -1)));
    }

    @もし("^「([^」]*)」が 60 秒前の OTP を入力する$")
    public void 六十秒前のOTPを入力する(String name) throws Exception {
        Actor actor = actors.actor(name);
        remember(actors.submitOtp(actor, actors.code(actor, -2)));
    }

    @もし("^「([^」]*)」が同じ OTP をもう一度入力する$")
    public void 同じOTPをもう一度入力する(String name) throws Exception {
        Actor actor = actors.actor(name);
        remember(actors.submitOtp(actor, actor.lastOtp));
    }

    @もし("^「([^」]*)」がパスワード「([^」]*)」で 5 回続けてログインする$")
    public void 五回続けてログインする(String name, String password) throws Exception {
        for (int i = 0; i < 5; i++) {
            remember(actors.login(actors.actor(name), password));
        }
    }

    @もし("^(\\d+) 分が過ぎる$")
    public void 分が過ぎる(int minutes) {
        clock.advance(Duration.ofMinutes(minutes));
    }

    @もし("^「([^」]*)」がパスワードでログインし、リカバリコードを入力する$")
    public void リカバリコードでログインする(String name) throws Exception {
        Actor actor = actors.actor(name);
        actors.login(actor, AcceptanceActors.PASSWORD);
        remember(actors.submitRecoveryCode(actor, actor.recoveryCodes.getFirst()));
    }

    @もし("^「([^」]*)」がログアウトし、同じリカバリコードでもう一度ログインを試す$")
    public void ログアウトして同じリカバリコードを試す(String name) throws Exception {
        Actor actor = actors.actor(name);
        actors.logout(actor);
        actors.login(actor, AcceptanceActors.PASSWORD);
        remember(actors.submitRecoveryCode(actor, actor.recoveryCodes.getFirst()));
    }

    @もし("^「([^」]*)」がパスワード「([^」]*)」でログインし、誤った OTP を入力する$")
    public void ログインして誤ったOTPを入力する(String name, String password) throws Exception {
        Actor actor = actors.actor(name);
        actors.login(actor, password);
        remember(actors.submitOtp(actor, actors.wrongCode(actor)));
    }

    @もし("^パスワード「([^」]*)」でアカウントを登録する$")
    public void パスワードでアカウントを登録する(String password) {
        registrationFailure = null;
        try {
            accounts.registerCustomer("policy-check", password);
        } catch (AccountViolation e) {
            registrationFailure = e.getMessage();
        }
    }

    // ---- 認証：結果 ----

    @ならば("^「([^」]*)」は認証済みである$")
    public void 認証済みである(String name) throws Exception {
        assertThat(actors.isAuthenticated(actors.actor(name))).isTrue();
    }

    @ならば("^「([^」]*)」は認証済みではない$")
    public void 認証済みではない(String name) throws Exception {
        assertThat(actors.isAuthenticated(actors.actor(name))).isFalse();
    }

    @かつ("OTP の登録の画面へ進む")
    public void OTPの登録の画面へ進む() {
        assertThat(last.getResponse().getHeader("Location")).endsWith("/login/otp/enroll");
        // 業務の画面へは入れない。パスワードの確認だけでは PRE_AUTH のままで、OTP の登録を終えるまで進めない
        assertThat(last.getResponse().getStatus()).isEqualTo(302);
    }

    @かつ("OTP の入力を求め続ける")
    public void OTPの入力を求め続ける() throws Exception {
        assertThat(last.getResponse().getStatus()).isEqualTo(200);
        assertThat(lastPage).contains("認証コードが正しくありません");
    }

    @かつ("パスワードが誤りであることを、ログイン ID の存否を示さずに伝える")
    public void 存否を示さずに伝える() throws Exception {
        Actor actor = actors.actor("ハナ");
        String known = last.getResponse().getHeader("Location");
        assertThat(known).endsWith("/login?error");
        // 存在しないログイン ID でも、同じ応答になる
        Actor unknown = new Actor("不明", "no-such-user", Role.CUSTOMER);
        MvcResult other = actors.login(unknown, "wrong-password-9");
        assertThat(other.getResponse().getHeader("Location")).isEqualTo(known);
        String page = actors.open(actor, "/login?error").getResponse().getContentAsString();
        assertThat(page).contains("ログイン ID またはパスワードが正しくありません")
                .doesNotContain("ロック").doesNotContain("存在しません");
    }

    @ならば("^「([^」]*)」のアカウントはロックされる$")
    public void アカウントはロックされる(String name) {
        long id = actors.actor(name).accountId;
        assertThat(accounts.list()).filteredOn(a -> a.accountId() == id).singleElement()
                .satisfies(a -> assertThat(a.locked()).isTrue());
    }

    @かつ("正しいパスワードでもログインできない")
    public void 正しいパスワードでもログインできない() throws Exception {
        MvcResult result = actors.login(actors.actor("ハナ"), AcceptanceActors.PASSWORD);
        assertThat(result.getResponse().getHeader("Location")).endsWith("/login?error");
    }

    @ならば("^「([^」]*)」は正しいパスワードでログインできる$")
    public void 正しいパスワードでログインできる(String name) throws Exception {
        MvcResult result = actors.login(actors.actor(name), AcceptanceActors.PASSWORD);
        assertThat(result.getResponse().getHeader("Location")).endsWith("/login/otp");
    }

    @ならば("^認証の監査ログに「パスワードの確認」と「OTP の失敗」が記録される$")
    public void 監査ログに記録される() {
        assertThat(auditEvents(actors.actor("ハナ"))).contains("PASSWORD_VERIFIED", "OTP_FAILED");
    }

    @かつ("監査ログと画面に、パスワード・OTP・リカバリコードの値は含まれない")
    public void 値は含まれない() {
        Actor actor = actors.actor("ハナ");
        String everything = String.join("\n", jdbc.queryForList("SELECT * FROM acc_audit_log").stream()
                .map(Object::toString).toList()) + "\n" + lastPage;
        assertThat(everything).doesNotContain(AcceptanceActors.PASSWORD).doesNotContain(actor.lastOtp);
        for (String code : actor.recoveryCodes) {
            assertThat(everything).doesNotContain(code);
        }
    }

    @ならば("登録は拒否され、理由が示される")
    public void 登録は拒否され理由が示される() {
        assertThat(registrationFailure).isNotBlank();
    }

    private List<String> auditEvents(Actor actor) {
        return jdbc.queryForList("SELECT event FROM acc_audit_log WHERE account_id = ?", String.class,
                actor.accountId);
    }

    // ---- 認可 ----

    @もし("^認証していない利用者が管理画面「([^」]*)」を開く$")
    public void 認証なしで管理画面を開く(String path) throws Exception {
        remember(actors.open(null, path));
    }

    @もし("認証していない利用者が注文の画面を開く")
    public void 認証なしで注文の画面を開く() throws Exception {
        remember(actors.open(null, "/shop/products"));
    }

    @ならば("ログインの画面に移る")
    public void ログインの画面に移る() {
        assertThat(last.getResponse().getStatus()).isEqualTo(302);
        assertThat(last.getResponse().getHeader("Location")).endsWith("/login");
    }

    @もし("^(仕入スタッフ|受注スタッフ)が発注の画面を開く$")
    public void 発注の画面を開く(String label) throws Exception {
        remember(actors.open(actors.actor(label), "/admin/purchase-orders"));
    }

    @ならば("発注の画面が表示される")
    public void 発注の画面が表示される() {
        assertThat(last.getResponse().getStatus()).isEqualTo(200);
        assertThat(lastPage).contains("発注");
    }

    @ならば("権限がないことが示される")
    public void 権限がないことが示される() {
        assertThat(last.getResponse().getStatus()).isEqualTo(403);
    }

    @もし("^「([^」]*)」が管理画面「([^」]*)」を開く$")
    public void 利用者が管理画面を開く(String name, String path) throws Exception {
        remember(actors.open(actors.actor(name), path));
    }

    @もし("仕入スタッフが CSRF トークンなしで発注を送信する")
    public void CSRFなしで発注を送信する() throws Exception {
        remember(actors.send(actors.actor("仕入スタッフ"), "/admin/purchase-orders", false,
                "itemId", "1", "quantity", "20", "expectedDate", "2026-06-05"));
    }

    @ならば("操作は拒否され、発注は登録されない")
    public void 操作は拒否される() {
        assertThat(last.getResponse().getStatus()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM prc_purchase_order", Integer.class)).isZero();
    }
}
