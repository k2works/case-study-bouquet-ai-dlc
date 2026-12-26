package com.example.bouquet.account.adapter.security;

import com.example.bouquet.customer.application.CustomerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 認可の検査（本物のセキュリティ設定で、URL とロールの対応を確かめる）
 *
 * <p>認証なしで届くのは、ログイン・会員登録・スタイルシートだけ。業務の画面は、ロールで制限する。
 * 許可されたロールは「403 でも、ログイン画面への転送でもない」ことで確かめる（画面の中身は、各画面のテストが見る）。
 */
@SpringBootTest
@Transactional
class AccessControlTest {

    private static final String CUSTOMER_LOGIN_ID = "access-control-customer";

    @Autowired
    WebApplicationContext context;
    @Autowired
    CustomerService customers;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        // 得意先の画面は、認証された ID が実在の得意先であることも要る。テストごとに巻き戻す
        customers.register("検査用の得意先", CUSTOMER_LOGIN_ID, "correct-horse-1", null);
    }

    private boolean reachable(String path, String role) throws Exception {
        MvcResult result = mvc.perform(get(path).with(user(CUSTOMER_LOGIN_ID).roles(role))).andReturn();
        int status = result.getResponse().getStatus();
        return status != 403 && !(status == 302 && result.getResponse().getHeader("Location").endsWith("/login"));
    }

    @ParameterizedTest(name = "{1} は {0} {2}")
    @CsvSource({
            "/admin/items,       OWNER,             入れる",
            "/admin/items,       PROCUREMENT_STAFF, 入れる",
            "/admin/items,       FLORIST,           入れる",
            "/admin/items,       ORDER_STAFF,       入れない",
            "/admin/items,       CUSTOMER,          入れない",
            "/admin/products,    FLORIST,           入れる",
            "/admin/products,    CUSTOMER,          入れない",
            "/admin/suppliers,   PROCUREMENT_STAFF, 入れる",
            "/admin/suppliers,   ORDER_STAFF,       入れない",
            "/admin/stock,       FLORIST,           入れる",
            "/admin/stock,       ORDER_STAFF,       入れない",
            "/admin/stock,       CUSTOMER,          入れない",
            "/admin/purchase-orders, OWNER,             入れる",
            "/admin/purchase-orders, PROCUREMENT_STAFF, 入れる",
            "/admin/purchase-orders, FLORIST,           入れない",
            "/admin/purchase-orders, ORDER_STAFF,       入れない",
            "/admin/purchase-orders, CUSTOMER,          入れない",
            "/admin/orders,      OWNER,             入れる",
            "/admin/orders,      ORDER_STAFF,       入れる",
            "/admin/orders,      PROCUREMENT_STAFF, 入れない",
            "/admin/orders,      FLORIST,           入れない",
            "/admin/orders,      CUSTOMER,          入れない",
            "/admin/customers,   OWNER,             入れる",
            "/admin/customers,   ORDER_STAFF,       入れる",
            "/admin/customers,   PROCUREMENT_STAFF, 入れない",
            "/admin/customers,   FLORIST,           入れない",
            "/admin/customers,   CUSTOMER,          入れない",
            "/admin/customers/1, ORDER_STAFF,       入れる",
            "/admin/customers/1, FLORIST,           入れない",
            "/admin/customers/1, CUSTOMER,          入れない",
            "/admin/customers/1/destinations/1/delete, ORDER_STAFF,       入れる",
            "/admin/customers/1/destinations/1/delete, PROCUREMENT_STAFF, 入れない",
            "/admin/customers/1/destinations/1/delete, CUSTOMER,          入れない",
            "/admin/shipments,   OWNER,             入れる",
            "/admin/shipments,   FLORIST,           入れる",
            "/admin/shipments,   ORDER_STAFF,       入れない",
            "/admin/shipments,   PROCUREMENT_STAFF, 入れない",
            "/admin/shipments,   CUSTOMER,          入れない",
            "/admin/accounts,    OWNER,             入れる",
            "/admin/accounts,    ORDER_STAFF,       入れない",
            "/admin/accounts,    PROCUREMENT_STAFF, 入れない",
            "/admin/accounts,    CUSTOMER,          入れない",
            "/admin/items/1/edit,    OWNER,             入れる",
            "/admin/items/1/edit,    PROCUREMENT_STAFF, 入れる",
            "/admin/items/1/edit,    FLORIST,           入れる",
            "/admin/items/1/edit,    ORDER_STAFF,       入れない",
            "/admin/items/1/edit,    CUSTOMER,          入れない",
            "/admin/products/1/edit, OWNER,             入れる",
            "/admin/products/1/edit, FLORIST,           入れる",
            "/admin/products/1/edit, PROCUREMENT_STAFF, 入れる",
            "/admin/products/1/edit, ORDER_STAFF,       入れない",
            "/admin/products/1/edit, CUSTOMER,          入れない",
            "/admin/orders?status=ORDERED&shipFrom=2026-06-01, OWNER,             入れる",
            "/admin/orders?status=ORDERED&shipFrom=2026-06-01, ORDER_STAFF,       入れる",
            "/admin/orders?status=ORDERED&shipFrom=2026-06-01, FLORIST,           入れない",
            "/admin/orders?status=ORDERED&shipFrom=2026-06-01, PROCUREMENT_STAFF, 入れない",
            "/admin/orders?status=ORDERED&shipFrom=2026-06-01, CUSTOMER,          入れない",
            "/admin/date-change-requests, OWNER, 入れる",
            "/admin/date-change-requests, ORDER_STAFF, 入れる",
            "/admin/date-change-requests, PROCUREMENT_STAFF, 入れない",
            "/admin/date-change-requests, FLORIST, 入れない",
            "/admin/date-change-requests, CUSTOMER, 入れない",
            "/admin/date-change-requests/3, OWNER, 入れる",
            "/admin/date-change-requests/3, ORDER_STAFF, 入れる",
            "/admin/date-change-requests/3, PROCUREMENT_STAFF, 入れない",
            "/admin/date-change-requests/3, FLORIST, 入れない",
            "/admin/date-change-requests/3, CUSTOMER, 入れない",
            "/shop/orders/1/date-change, CUSTOMER,          入れる",
            "/shop/orders/1/date-change, OWNER, 入れない",
            "/shop/orders/1/date-change, ORDER_STAFF, 入れない",
            "/shop/orders/1/date-change, FLORIST, 入れない",
            "/shop/orders/1/date-change, PROCUREMENT_STAFF, 入れない",
            "/shop/products,     CUSTOMER,          入れる",
            "/shop/orders,       CUSTOMER,          入れる",
            "/shop/products,     OWNER,             入れない",
            "/shop/orders,       ORDER_STAFF,       入れない",
            "/shop/orders,       FLORIST,           入れない"
    })
    void ロールごとに入れる画面が決まっている(String path, String role, String expectation) throws Exception {
        assertThat(reachable(path, role)).isEqualTo("入れる".equals(expectation));
    }

    private boolean postReachable(String path, String role) throws Exception {
        MvcResult result = mvc.perform(post(path).with(csrf()).with(user(CUSTOMER_LOGIN_ID).roles(role))).andReturn();
        int status = result.getResponse().getStatus();
        return status != 403 && !(status == 302 && result.getResponse().getHeader("Location").endsWith("/login"));
    }

    @ParameterizedTest(name = "POST {0} は {1} {2}")
    @CsvSource({
            "/admin/accounts,              OWNER,             入れる",
            "/admin/accounts,              ORDER_STAFF,       入れない",
            "/admin/accounts,              CUSTOMER,          入れない",
            "/admin/accounts/1/unlock,     PROCUREMENT_STAFF, 入れない",
            "/admin/accounts/1/unlock,     CUSTOMER,          入れない",
            "/admin/accounts/1/reset-otp,  ORDER_STAFF,       入れない",
            "/admin/accounts/1/reset-otp,  CUSTOMER,          入れない",
            "/admin/orders,                ORDER_STAFF,       入れる",
            "/admin/orders,                CUSTOMER,          入れない",
            "/admin/orders,                FLORIST,           入れない",
            "/shop/orders,                 CUSTOMER,          入れる",
            "/shop/orders,                 ORDER_STAFF,       入れない",
            "/shop/orders,                 OWNER,             入れない",
            "/admin/shipments/1,           FLORIST,           入れる",
            "/admin/shipments/1,           OWNER,             入れる",
            "/admin/shipments/1,           ORDER_STAFF,       入れない",
            "/admin/shipments/1,           PROCUREMENT_STAFF, 入れない",
            "/admin/shipments/1,           CUSTOMER,          入れない",
            "/admin/purchase-orders,       FLORIST,           入れない",
            "/admin/purchase-orders,       CUSTOMER,          入れない",
            "/admin/items,                 ORDER_STAFF,       入れない",
            "/admin/items,                 CUSTOMER,          入れない",
            "/admin/items/1,               OWNER,             入れる",
            "/admin/items/1,               PROCUREMENT_STAFF, 入れる",
            "/admin/items/1,               FLORIST,           入れる",
            "/admin/items/1,               ORDER_STAFF,       入れない",
            "/admin/items/1,               CUSTOMER,          入れない",
            "/admin/products/1,            OWNER,             入れる",
            "/admin/products/1,            FLORIST,           入れる",
            "/admin/products/1,            ORDER_STAFF,       入れない",
            "/admin/products/1,            CUSTOMER,          入れない"
    })
    void 状態を変える操作も_ロールごとに許可が決まっている(String path, String role, String expectation) throws Exception {
        assertThat(postReachable(path, role)).isEqualTo("入れる".equals(expectation));
    }

    @ParameterizedTest
    @CsvSource({"/admin/items", "/admin/products", "/admin/suppliers", "/admin/stock", "/admin/stock/1",
            "/admin/purchase-orders", "/admin/purchase-orders/1/arrival", "/admin/orders", "/admin/shipments",
            "/admin/items/1/edit", "/admin/products/1/edit", "/admin/orders?status=ORDERED",
            "/admin/accounts",
            "/shop/products", "/shop/orders", "/", "/unknown", "/actuator/health"})
    void 認証なしでは_ログイン画面へ転送される(String path) throws Exception {
        MvcResult result = mvc.perform(get(path)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getHeader("Location")).endsWith("/login");
    }

    @ParameterizedTest
    @CsvSource({"/login", "/register", "/css/admin.css"})
    void 認証なしで届くのは_ログインと会員登録とスタイルシートだけ(String path) throws Exception {
        MvcResult result = mvc.perform(get(path)).andReturn();
        assertThat(result.getResponse().getStatus()).isNotEqualTo(403);
        assertThat(result.getResponse().getHeader("Location")).isNull();
    }

    @Test
    void 定義されていないURLは_ログイン済みでも拒否する() throws Exception {
        assertThat(mvc.perform(get("/unknown").with(user("u").roles("OWNER"))).andReturn().getResponse().getStatus())
                .isEqualTo(403);
    }

    @Test
    void パスワードだけ確認した状態では_業務の画面に入れず_OTPの画面へ戻される() throws Exception {
        MvcResult result = mvc.perform(get("/admin/items").with(preAuthenticated())).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getHeader("Location")).endsWith("/login/otp");
    }

    @Test
    void パスワードだけ確認した状態では_OTPの画面には入れる() throws Exception {
        assertThat(mvc.perform(get("/login/otp").with(preAuthenticated())).andReturn().getResponse().getStatus())
                .isEqualTo(200);
    }

    @Test
    void ロールの権限を持つ利用者は_OTPの画面を使えない() throws Exception {
        assertThat(mvc.perform(get("/login/otp").with(user("u").roles("OWNER"))).andReturn().getResponse()
                .getStatus()).isEqualTo(403);
    }

    @Test
    void 更新の要求は_CSRFのトークンがなければ拒否する() throws Exception {
        assertThat(mvc.perform(post("/admin/items").with(user("u").roles("OWNER"))).andReturn().getResponse()
                .getStatus()).isEqualTo(403);
        assertThat(mvc.perform(post("/admin/items").with(user("u").roles("OWNER")).with(csrf())).andReturn()
                .getResponse().getStatus()).isNotEqualTo(403);
    }

    @Test
    void ログインの要求もCSRFのトークンがなければ拒否する() throws Exception {
        assertThat(mvc.perform(post("/login").param("loginId", "a").param("password", "b")).andReturn()
                .getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void 応答はキャッシュさせず_クリックジャッキングを防ぐヘッダーを付ける() throws Exception {
        MvcResult result = mvc.perform(get("/login")).andReturn();
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        assertThat(result.getResponse().getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(result.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor preAuthenticated() {
        AccountPrincipal principal = new AccountPrincipal(1L, "someone",
                com.example.bouquet.account.domain.model.account.Role.OWNER, true);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority(AccountPrincipal.PRE_AUTH))));
    }
}
