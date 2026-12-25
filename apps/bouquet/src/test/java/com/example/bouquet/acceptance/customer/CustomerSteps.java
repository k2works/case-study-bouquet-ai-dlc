package com.example.bouquet.acceptance.customer;

import com.example.bouquet.acceptance.AcceptanceActors;
import com.example.bouquet.acceptance.AcceptanceActors.Actor;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.customer.application.CustomerService;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.validation.BindingResult;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** 得意先の登録と識別のステップ定義。会員登録は画面から、識別は契約（CustomerService）から確かめる。 */
public class CustomerSteps {

    @Autowired
    AcceptanceActors actors;
    @Autowired
    CustomerService customers;
    @Autowired
    AccountService accounts;

    private MvcResult result;
    private String attemptedLoginId;
    private long registeredCustomerId;
    private Optional<Long> found = Optional.empty();

    @前提("^ログイン ID「([^」]*)」の得意先が登録されている$")
    public void 得意先が登録されている(String loginId) {
        registeredCustomerId = customers.register("既存の得意先", loginId, AcceptanceActors.PASSWORD, null);
    }

    @もし("^氏名「([^」]*)」、ログイン ID「([^」]*)」、パスワード「([^」]*)」で得意先を登録する$")
    public void 得意先を登録する(String name, String loginId, String password) throws Exception {
        attemptedLoginId = loginId;
        result = actors.sendAnonymous("/register", "name", name, "loginId", loginId, "password", password,
                "contact", "");
    }

    @ならば("得意先 ID が発行され、ロール「得意先」のアカウントが作られる")
    public void 得意先IDが発行される() {
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/login?registered");
        assertThat(customers.findCustomerId(attemptedLoginId)).isPresent();
        assertThat(accounts.list()).filteredOn(a -> a.loginId().equals(attemptedLoginId)).singleElement()
                .satisfies(a -> assertThat(a.role()).isEqualTo(Role.CUSTOMER));
    }

    @かつ("初回のログインで OTP の登録を求められる")
    public void 初回のログインでOTPの登録を求められる() throws Exception {
        Actor registered = new Actor("登録した得意先", attemptedLoginId, Role.CUSTOMER);
        MvcResult login = actors.login(registered, "correct-horse-1");
        assertThat(login.getResponse().getHeader("Location")).endsWith("/login/otp/enroll");
    }

    @ならば("登録は拒否され、ログイン ID が使われていることが示される")
    public void ログインIDが使われている() {
        assertThat(fieldErrors("loginId")).isNotEmpty();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @ならば("登録は拒否され、氏名が必須であることが示される")
    public void 氏名が必須である() {
        assertThat(fieldErrors("name")).isNotEmpty();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @もし("^ログイン ID「([^」]*)」の得意先 ID を求める$")
    public void 得意先IDを求める(String loginId) {
        found = customers.findCustomerId(loginId);
    }

    @ならば("登録時に発行された得意先 ID が返る")
    public void 発行された得意先IDが返る() {
        assertThat(found).contains(registeredCustomerId);
    }

    private java.util.List<?> fieldErrors(String field) {
        BindingResult binding = (BindingResult) result.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + "form");
        return binding.getFieldErrors(field);
    }
}
