package com.example.bouquet.account.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.account.application.AccountService.AccountSummary;
import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.domain.model.account.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** アカウント管理（経営者）の Web 層テスト。 */
@WebMvcTest(AdminAccountController.class)
@Import(PermitAllSecurityTestConfig.class)
class AdminAccountControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    AccountService accounts;

    @Test
    void 一覧はロールとOTPとロックの状態を示し_ロック中だけ解除を出す() throws Exception {
        when(accounts.list()).thenReturn(List.of(
                new AccountSummary(1L, "owner", Role.OWNER, true, false),
                new AccountSummary(2L, "staff-a", Role.ORDER_STAFF, false, true)));

        mvc.perform(get("/admin/accounts"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("owner")))
                .andExpect(content().string(containsString("未登録")))
                .andExpect(content().string(containsString("ロック中")))
                .andExpect(content().string(containsString("/admin/accounts/2/unlock")))
                .andExpect(content().string(not(containsString("/admin/accounts/1/unlock"))))
                .andExpect(content().string(containsString("/admin/accounts/1/reset-otp")));
    }

    @Test
    void ロールの選択肢はスタッフのロールだけ() throws Exception {
        when(accounts.list()).thenReturn(List.of());

        mvc.perform(get("/admin/accounts"))
                .andExpect(content().string(containsString("value=\"FLORIST\"")))
                .andExpect(content().string(not(containsString("value=\"CUSTOMER\""))));
    }

    @Test
    void スタッフのアカウントを作ると_一覧へ戻る() throws Exception {
        mvc.perform(post("/admin/accounts").param("loginId", "staff-a").param("password", "correct-horse-1")
                        .param("role", "ORDER_STAFF"))
                .andExpect(redirectedUrl("/admin/accounts"))
                .andExpect(flash().attributeExists("message"));
        verify(accounts).register("staff-a", "correct-horse-1", Role.ORDER_STAFF);
    }

    @Test
    void ロールが未選択なら誤りを示し_作らない() throws Exception {
        when(accounts.list()).thenReturn(List.of());

        mvc.perform(post("/admin/accounts").param("loginId", "staff-a").param("password", "correct-horse-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ロールを選んでください")));
        verify(accounts, never()).register(any(), any(), any());
    }

    @Test
    void 顧客のロールはここでは作れない() throws Exception {
        when(accounts.list()).thenReturn(List.of());

        mvc.perform(post("/admin/accounts").param("loginId", "x").param("password", "correct-horse-1")
                        .param("role", "CUSTOMER"))
                .andExpect(content().string(containsString("ロールを選んでください")));
        verify(accounts, never()).register(any(), any(), any());
    }

    @Test
    void パスワードの方針に反すれば誤りを示し_パスワードは画面へ戻さない() throws Exception {
        when(accounts.list()).thenReturn(List.of());
        when(accounts.register(any(), any(), any()))
                .thenThrow(new AccountViolation("password", "パスワードは 12 文字以上にしてください"));

        mvc.perform(post("/admin/accounts").param("loginId", "staff-a").param("password", "short-pass")
                        .param("role", "FLORIST"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("パスワードは 12 文字以上にしてください")))
                .andExpect(content().string(not(containsString("short-pass"))));
    }

    @Test
    void ロックの解除とOTPのリセットを受け付ける() throws Exception {
        mvc.perform(post("/admin/accounts/2/unlock")).andExpect(redirectedUrl("/admin/accounts"));
        mvc.perform(post("/admin/accounts/2/reset-otp")).andExpect(redirectedUrl("/admin/accounts"));
        verify(accounts).unlock(2L);
        verify(accounts).resetOtp(2L);
    }
}
