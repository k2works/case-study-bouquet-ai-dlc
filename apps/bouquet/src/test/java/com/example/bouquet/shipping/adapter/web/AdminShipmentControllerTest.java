package com.example.bouquet.shipping.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.shipping.application.ShippingService;
import com.example.bouquet.shipping.application.ShippingService.NeedView;
import com.example.bouquet.shipping.application.ShippingService.RegisterResult;
import com.example.bouquet.shipping.application.ShippingService.ShippingBoard;
import com.example.bouquet.shipping.application.ShippingService.ShippingViolation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 出荷一覧（A-11）の Web 層テスト。業務ロジックは Service のモックで置き換える。 */
@WebMvcTest(AdminShipmentController.class)
@Import(PermitAllSecurityTestConfig.class)
class AdminShipmentControllerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 9);

    @Autowired
    MockMvc mvc;
    @MockitoBean
    ShippingService shipping;
    @MockitoBean
    OrderService orders;

    private static OrderView order(long id, LocalDate shipDate) {
        return new OrderView(id, 5L, "花子", 10L, "バラの花束", 5000, shipDate.plusDays(1), shipDate, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", "おめでとう", "受注済", 0, LocalDateTime.of(2026, 6, 1, 10, 0),
                List.of(new LineView(1L, "バラ", 3)));
    }

    @Test
    void 一覧は当日の出荷対象と必要な単品と_不足の区別と出荷漏れを表示する() throws Exception {
        when(shipping.board()).thenReturn(new ShippingBoard(TODAY, List.of(order(1, TODAY)),
                List.of(order(2, TODAY.minusDays(2))), List.of(new NeedView(1L, "バラ", 6, 5)), 0, Set.of()));

        mvc.perform(get("/admin/shipments").with(user("u").roles("FLORIST")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026-06-09")))
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("おめでとう")))
                .andExpect(content().string(containsString("不足")))
                .andExpect(content().string(containsString("出荷漏れ")));
    }

    @Test
    void 一覧は_不足の本数と_影響を受ける受注の印と_出荷済の件数を表示する() throws Exception {
        when(shipping.board()).thenReturn(new ShippingBoard(TODAY, List.of(order(1, TODAY), order(3, TODAY)), List.of(),
                List.of(new NeedView(1L, "バラ", 6, 4)), 2, Set.of(1L)));

        String html = mvc.perform(get("/admin/shipments").with(user("u").roles("FLORIST")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(html).contains("本日の出荷済 2 件").contains("不足 2 本");
        // 影響を受ける受注（1）には印があり、影響を受けない受注（3）にはない
        assertThat(rowOf(html, "<td>1</td>")).contains("▲ 花材が不足（バラ）");   // 原因の単品名を添える
        assertThat(rowOf(html, "<td>3</td>")).doesNotContain("▲ 花材が不足");
    }

    @Test
    void 不足がなければ_不足の表示も印もない() throws Exception {
        when(shipping.board()).thenReturn(new ShippingBoard(TODAY, List.of(order(1, TODAY)), List.of(),
                List.of(new NeedView(1L, "バラ", 3, 5)), 0, Set.of()));

        String html = mvc.perform(get("/admin/shipments").with(user("u").roles("FLORIST")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(html).contains("本日の出荷済 0 件").doesNotContain("不足").doesNotContain("▲");
    }

    private static String rowOf(String html, String firstCell) {
        int at = html.indexOf(firstCell);
        assertThat(at).as(firstCell + " の行が表示されること").isPositive();
        return html.substring(html.lastIndexOf("<tr", at), html.indexOf("</tr>", at));
    }

    @Test
    void 一覧は_登録を拒んだ理由を画面に表示する() throws Exception {
        when(shipping.board()).thenReturn(new ShippingBoard(TODAY, List.of(order(1, TODAY)), List.of(),
                List.of(new NeedView(1L, "バラ", 6, 5)), 0, Set.of()));

        mvc.perform(get("/admin/shipments").with(user("u").roles("FLORIST"))
                        .flashAttr("error", "「バラ」が足りないため、出荷を登録できません"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("「バラ」が足りないため、出荷を登録できません")));
    }


    @Test
    void 出荷対象がなければ_該当なしと示す() throws Exception {
        when(shipping.board()).thenReturn(new ShippingBoard(TODAY, List.of(), List.of(), List.of(), 0, Set.of()));

        mvc.perform(get("/admin/shipments").with(user("u").roles("FLORIST")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("該当する受注はありません")))
                .andExpect(content().string(not(containsString("出荷漏れ"))));
    }

    @Test
    void 確認の画面は受注の内容を示し_登録の操作を持つ() throws Exception {
        when(orders.findById(1L)).thenReturn(Optional.of(order(1, TODAY)));

        mvc.perform(get("/admin/shipments/1/confirm").with(user("u").roles("FLORIST")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("取り消せません")))
                .andExpect(content().string(containsString("/admin/shipments/1")));
    }

    @Test
    void 確認の画面は_受注がなければ_404() throws Exception {
        when(orders.findById(9L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/shipments/9/confirm").with(user("u").roles("FLORIST")))
                .andExpect(status().isNotFound());
    }

    @Test
    void 登録できたら_一覧へ戻り_届け先の名前を添えて成功を示す() throws Exception {
        when(shipping.register(1L)).thenReturn(new RegisterResult.Registered(3L, 1L));
        when(orders.findById(1L)).thenReturn(java.util.Optional.of(order(1, TODAY)));

        mvc.perform(post("/admin/shipments/1").with(user("u").roles("FLORIST")).with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/admin/shipments"))
                .andExpect(flash().attribute("message", "受注 1（届け先 山田花子）の出荷を登録しました"));
    }

    @Test
    void 登録できたら_一覧へ戻り_成功を示す() throws Exception {
        when(shipping.register(1L)).thenReturn(new RegisterResult.Registered(3L, 1L));

        mvc.perform(post("/admin/shipments/1").with(user("u").roles("FLORIST")).with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/shipments"))
                .andExpect(flash().attributeExists("message"));
    }

    @Test
    void すでに出荷済なら_二重に登録されていないことを示す() throws Exception {
        when(shipping.register(1L)).thenReturn(new RegisterResult.AlreadyShipped());

        mvc.perform(post("/admin/shipments/1").with(user("u").roles("FLORIST")).with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/admin/shipments"))
                .andExpect(flash().attribute("message", containsString("すでに出荷済")));
    }

    @Test
    void 在庫が足りなければ_足りない単品と数量を示す() throws Exception {
        when(shipping.register(1L)).thenReturn(new RegisterResult.Insufficient("バラ", 2, 3));

        mvc.perform(post("/admin/shipments/1").with(user("u").roles("FLORIST")).with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/admin/shipments"))
                .andExpect(flash().attribute("error", containsString("バラ")))
                .andExpect(flash().attribute("error", containsString("2")))
                .andExpect(flash().attribute("error", containsString("3")));
    }

    @Test
    void 業務ルール違反なら_理由を示す() throws Exception {
        when(shipping.register(1L)).thenThrow(new ShippingViolation("shipDate", "出荷日が今日より後です"));

        mvc.perform(post("/admin/shipments/1").with(user("u").roles("FLORIST")).with(
                        org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(redirectedUrl("/admin/shipments"))
                .andExpect(flash().attribute("error", containsString("出荷日が今日より後です")));
    }
}
