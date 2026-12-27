package com.example.bouquet.demo;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.shipping.application.ShippingService;
import com.example.bouquet.shipping.application.ShippingService.NeedView;
import com.example.bouquet.stock.application.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * デモデータの登録。起動で、業務を再現したデータが各 Unit の経路で作られ、出荷の画面にデモの見せ場が揃うこと。
 *
 * <p>ほかのテストのデータを壊さないよう、専用の DB（別名のメモリ DB）で起動する。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-data-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH",
        "bouquet.demo-data.enabled=true",
        "bouquet.account.demo-login.enabled=true",
        "bouquet.account.demo-login.login-id=demo-owner",
        "bouquet.account.demo-login.password=demo-owner-password",
        "bouquet.account.demo-login.otp-secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP",
        "bouquet.account.demo-login.shop-login-id=demo-shop",
        "bouquet.account.demo-login.shop-password=demo-shop-password",
        "bouquet.order.cutoff-time=23:59"
})
class DemoDataRunnerTest {

    @Autowired
    CatalogService catalog;
    @Autowired
    OrderService orders;
    @Autowired
    ShippingService shipping;
    @Autowired
    StockService stock;
    @Autowired
    CustomerService customers;
    @Autowired
    com.example.bouquet.datechange.application.DateChangeService changes;
    @Autowired
    com.example.bouquet.account.application.AccountService accounts;

    @Autowired
    javax.sql.DataSource dataSource;

    @Test
    void 接続先は専用のDB() throws Exception {
        try (var c = dataSource.getConnection()) {
            assertThat(c.getMetaData().getURL()).contains("demo-data-test");
        }
    }

    @Test
    void 仕入先_単品_商品_得意先_受注が登録される() {
        assertThat(catalog.listSupplierInfos()).hasSize(2);
        assertThat(catalog.listItemInfos()).hasSize(7);
        assertThat(catalog.listProductInfos()).hasSize(5);
        assertThat(customers.findCustomerId("demo-customer-1")).isPresent();
        assertThat(orders.listAll()).hasSize(8);
    }

    @Test
    void デモの顧客のdemo_shopがあり_認証コードも登録済みでログインできる() {
        assertThat(customers.findCustomerId("demo-shop")).isPresent();
        long accountId = accounts.findAccountId("demo-shop").orElseThrow();
        assertThat(accounts.otpEnabled(accountId)).isTrue();
        assertThat(accounts.verifyPassword("demo-shop", "demo-shop-password").verified()).isTrue();
    }

    @Test
    void 届け日の変更の申込中が1件ある() {
        var open = changes.openRequests();

        assertThat(open).singleElement().satisfies(r -> {
            assertThat(r.statusLabel()).isEqualTo("申込中");
            assertThat(r.customerName()).isEqualTo("山田 花子");
            assertThat(r.requestedDeliveryDate()).isAfter(r.currentDeliveryDate());
        });
        // 申込中の受注は、まだ元の届け日・変更回数 0 のまま（判断はスタッフがする）
        assertThat(orders.findById(open.getFirst().orderId()).orElseThrow().changeCount()).isZero();
    }

    @Test
    void 電話の客と_リピーターの複数の届け先がある() {
        assertThat(customers.search("090-0000-0009")).singleElement().satisfies(c -> {
            assertThat(c.name()).isEqualTo("高田 聡");
            assertThat(c.hasAccount()).isFalse();
        });
        long repeater = customers.findCustomerId("demo-customer-1").orElseThrow();
        // 注文で保存された 2 件（山田 一郎・山田 春子）に、契約で足した 1 件
        assertThat(customers.destinations(repeater)).extracting(CustomerService.DestinationView::name)
                .containsExactlyInAnyOrder("山田 一郎", "山田 春子", "山田 太郎");
    }

    @Test
    void 今日出す受注と出荷済の受注がある() {
        var board = shipping.board();

        // 今日出す 5 件のうち、1 件は起動時に出荷済にしてある
        assertThat(board.due()).hasSize(4);
        assertThat(board.overdue()).isEmpty();
        assertThat(orders.listAll()).filteredOn(o -> o.statusLabel().contains("出荷済")).hasSize(1);
    }

    @Test
    void 白ユリは傷みで不足し_ほかの花材は足りる() {
        var needs = shipping.board().needs();

        assertThat(needs).filteredOn(NeedView::insufficient).extracting(NeedView::itemName)
                .containsExactly("白ユリ");
    }

    @Test
    void 入荷待ちの発注がある() {
        // 在庫の推移に、発注済の入荷予定が出る（赤バラ・ガーベラ・カスミソウ・白ユリの 4 件）
        var itemId = catalog.listItemInfos().stream().filter(i -> i.name().equals("赤バラ")).findFirst()
                .orElseThrow().itemId();
        assertThat(stock.stockOf(itemId).expectedArrivals()).hasSize(1);
    }

    @Test
    void prodでは有効にできない() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");

        assertThatThrownBy(() -> new DemoDataRunner(prod, Clock.systemUTC(), mock(CatalogService.class),
                mock(ProcurementService.class), mock(StockService.class), mock(CustomerService.class),
                mock(OrderService.class), mock(ShippingService.class),
                mock(com.example.bouquet.datechange.application.DateChangeService.class), true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 無効なら何も登録しない() {
        CatalogService untouched = mock(CatalogService.class);
        DemoDataRunner runner = new DemoDataRunner(new MockEnvironment(), Clock.systemUTC(), untouched,
                mock(ProcurementService.class), mock(StockService.class), mock(CustomerService.class),
                mock(OrderService.class), mock(ShippingService.class),
                mock(com.example.bouquet.datechange.application.DateChangeService.class), false);

        runner.run(null);

        org.mockito.Mockito.verifyNoInteractions(untouched);
    }
}
