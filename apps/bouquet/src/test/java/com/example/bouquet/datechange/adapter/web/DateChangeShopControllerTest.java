package com.example.bouquet.datechange.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.datechange.application.DateChangeService.RequestView;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 得意先の届け日変更の申込（C-07）の Web 層テスト。成功・拒否・エラーを、描画された内容まで確かめる。 */
@WebMvcTest(DateChangeShopController.class)
@Import(PermitAllSecurityTestConfig.class)
class DateChangeShopControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    DateChangeService changes;
    @MockitoBean
    OrderService orders;
    @MockitoBean
    CustomerService customers;

    private static final OrderView ORDER = new OrderView(7L, 5L, "花子", 10L, "バラの花束", 5000,
            LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 9), "山田花子", "東京都千代田区 1-1", "03-0000-0000",
            "おめでとう", "受注済", 1, LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)));

    @BeforeEach
    void setUp() {
        when(customers.findCustomerId("hana")).thenReturn(Optional.of(5L));
        when(orders.findForCustomer(5L, 7L)).thenReturn(Optional.of(ORDER));
        when(changes.obstacle(5L, 7L)).thenReturn(Optional.empty());
        when(changes.latestFor(anyLong(), anyLong())).thenReturn(Optional.empty());
    }

    @Test
    void 変更できる受注では_現在の届け日と変更回数とフォームを描画する() throws Exception {
        mvc.perform(get("/shop/orders/7/date-change").with(user("hana")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026-06-10")))
                .andExpect(content().string(containsString("バラの花束")))
                .andExpect(content().string(containsString("1 回")))
                .andExpect(content().string(containsString("name=\"deliveryDate\"")))
                .andExpect(content().string(containsString("申し込む")));
    }

    @Test
    void 他人の受注は_見つからない() throws Exception {
        when(orders.findForCustomer(5L, 8L)).thenReturn(Optional.empty());

        mvc.perform(get("/shop/orders/8/date-change").with(user("hana"))).andExpect(status().isNotFound());
        mvc.perform(post("/shop/orders/8/date-change").with(user("hana")).param("deliveryDate", "2026-06-12"))
                .andExpect(status().isNotFound());
        verify(changes, never()).request(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 変更できない理由があれば_理由を示し_フォームは出さない() throws Exception {
        when(changes.obstacle(5L, 7L)).thenReturn(Optional.of("届け日の変更は 3 回までです。これ以上変更できません"));

        mvc.perform(get("/shop/orders/7/date-change").with(user("hana")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("3 回までです")))
                .andExpect(content().string(not(containsString("name=\"deliveryDate\""))));
    }

    @Test
    void 申込中の申込があれば_状態を示す() throws Exception {
        when(changes.obstacle(5L, 7L)).thenReturn(Optional.of("この受注には、すでに届け日の変更が申込中です。結果をお待ちください"));
        when(changes.latestFor(5L, 7L)).thenReturn(Optional.of(new RequestView(3L, 7L, 5L, "花子", "バラの花束",
                LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 12), 1, "申込中", true,
                LocalDateTime.of(2026, 6, 1, 9, 30), null, List.of())));

        mvc.perform(get("/shop/orders/7/date-change").with(user("hana")))
                .andExpect(content().string(containsString("申込中")))
                .andExpect(content().string(containsString("2026-06-12")));
    }

    @Test
    void 申し込むと_申込を受け付けて詳細へ戻る() throws Exception {
        when(changes.request(5L, 7L, LocalDate.of(2026, 6, 12))).thenReturn(3L);

        mvc.perform(post("/shop/orders/7/date-change").with(user("hana")).param("deliveryDate", "2026-06-12"))
                .andExpect(redirectedUrl("/shop/orders/7"))
                .andExpect(flash().attribute("message",
                        "届け日の変更を申し込みました。お店が在庫を確かめて、結果をお知らせします"));
    }

    @Test
    void 拒否されたら_理由が描画され_入力した届け日は消えない() throws Exception {
        when(changes.request(5L, 7L, LocalDate.of(2026, 5, 20))).thenThrow(
                new DateChangeViolation("deliveryDate", "届け日が早すぎます。2026-06-02 以降を指定してください"));

        mvc.perform(post("/shop/orders/7/date-change").with(user("hana")).param("deliveryDate", "2026-05-20"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け日が早すぎます。2026-06-02 以降を指定してください")))
                .andExpect(content().string(containsString("value=\"2026-05-20\"")));
    }

    @Test
    void 申込中などの受注全体の拒否も_描画される() throws Exception {
        when(changes.request(5L, 7L, LocalDate.of(2026, 6, 12))).thenThrow(
                new DateChangeViolation("orderId", "この受注には、すでに届け日の変更が申込中です。結果をお待ちください"));

        mvc.perform(post("/shop/orders/7/date-change").with(user("hana")).param("deliveryDate", "2026-06-12"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("すでに届け日の変更が申込中です")))
                .andExpect(content().string(containsString("value=\"2026-06-12\"")));
    }

    @Test
    void 届け日が日付でなければ_申し込まず_誤りが描画される() throws Exception {
        mvc.perform(post("/shop/orders/7/date-change").with(user("hana")).param("deliveryDate", "あした"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け日は日付（年-月-日）で入力してください")))
                .andExpect(content().string(containsString("value=\"あした\"")));
        mvc.perform(post("/shop/orders/7/date-change").with(user("hana")).param("deliveryDate", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け日は日付（年-月-日）で入力してください")));
        verify(changes, never()).request(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void 得意先でないログインは_禁止される() throws Exception {
        when(customers.findCustomerId("staff")).thenReturn(Optional.empty());

        mvc.perform(get("/shop/orders/7/date-change").with(user("staff"))).andExpect(status().isForbidden());
    }
}
