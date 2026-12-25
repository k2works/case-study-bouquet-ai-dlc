package com.example.bouquet.customer.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.customer.application.CustomerService.CustomerViolation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 会員登録の画面の Web 層テスト。 */
@WebMvcTest(RegistrationController.class)
@Import(PermitAllSecurityTestConfig.class)
class RegistrationControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    CustomerService customers;

    @Test
    void 登録の画面を表示する() throws Exception {
        mvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"loginId\"")))
                .andExpect(content().string(containsString("type=\"password\"")));
    }

    @Test
    void 登録できたら_ログインの画面へ移る() throws Exception {
        mvc.perform(post("/register").param("name", "花子").param("loginId", "hana")
                        .param("password", "correct-horse-1").param("contact", ""))
                .andExpect(redirectedUrl("/login?registered"));
        verify(customers).register(eq("花子"), eq("hana"), eq("correct-horse-1"), eq(""));
    }

    @Test
    void 業務ルール違反は該当の項目に示し_パスワードは画面へ戻さない() throws Exception {
        doThrow(new CustomerViolation("loginId", "このログイン ID は使われています"))
                .when(customers).register(any(), any(), any(), any());

        mvc.perform(post("/register").param("name", "花子").param("loginId", "hana")
                        .param("password", "correct-horse-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("このログイン ID は使われています")))
                .andExpect(content().string(containsString("花子")))
                .andExpect(content().string(not(containsString("correct-horse-1"))));
    }
}
