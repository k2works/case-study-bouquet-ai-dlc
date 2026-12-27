package com.example.bouquet.demo;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.shipping.application.ShippingService;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 開発・デモ環境に、フレール・メモワールの業務を再現した初期データを登録する
 *
 * <p>仕入先・単品・商品、入荷済の在庫と発注済の入荷予定、得意先と受注、出荷済の 1 件、傷みによる廃棄（出荷の画面に
 * 「不足」が出る状態）を、各 Unit のサービスを通して作る。表へ直接は書かない（不変条件と在庫の確保を、本物の
 * 経路で成立させるため）。日付は、起動した日からの相対で決める。
 *
 * <p>有効（{@code bouquet.demo-data.enabled}）で、仕入先が 1 件もないときだけ作る。起動のたびに DB が空になる
 * 環境の例外であり、{@code prod} では有効にできない（起動を止める）。登録する得意先の資格情報は、
 * 開発・デモ専用の公開の値で、実データではない。
 */
@Component
class DemoDataRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DemoDataRunner.class);

    /** デモの得意先のパスワード。開発・デモ専用の公開の値。 */
    static final String CUSTOMER_PASSWORD = "demo-customer-password";

    private final boolean enabled;
    private final Clock clock;
    private final CatalogService catalog;
    private final ProcurementService procurement;
    private final StockService stock;
    private final CustomerService customers;
    private final OrderService orders;
    private final ShippingService shipping;
    private final DateChangeService dateChanges;

    DemoDataRunner(Environment environment, Clock clock, CatalogService catalog, ProcurementService procurement,
                   StockService stock, CustomerService customers, OrderService orders, ShippingService shipping,
                   DateChangeService dateChanges,
                   @Value("${bouquet.demo-data.enabled:false}") boolean enabled) {
        if (enabled && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("prod では、デモデータの登録（bouquet.demo-data）を有効にできません");
        }
        this.enabled = enabled;
        this.clock = clock;
        this.catalog = catalog;
        this.procurement = procurement;
        this.stock = stock;
        this.customers = customers;
        this.orders = orders;
        this.shipping = shipping;
        this.dateChanges = dateChanges;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled || !catalog.listSupplierInfos().isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        Map<String, Long> items = registerCatalog();
        Map<String, Long> products = registerProducts(items);
        receiveStock(items, today);
        long[] customerIds = registerCustomers();
        List<Long> orderIds = placeOrders(customerIds, products, today);
        registerPhoneCustomerAndDestinations(customerIds);
        requestDateChange(customerIds[0], orderIds.get(6), today);
        // 今日出す 1 件目は出荷済にし、出荷の画面に「出荷済」の受注がある状態にする
        shipping.register(orderIds.get(0));
        // 白ユリが輸送中に傷み、今日出す 2 件ぶんに足りなくなる（出荷の画面の「不足」を見せる）
        dispose(items.get("白ユリ"), 3, DisposalReason.DAMAGED, null);
        dispose(items.get("カスミソウ"), 2, DisposalReason.OTHER, "検品で折れを確認");
        LOG.info("開発・デモ用の業務データを登録しました（単品 {} 件、商品 {} 件、受注 {} 件）", items.size(), products.size(),
                orderIds.size());
    }

    private Map<String, Long> registerCatalog() {
        long hanazono = catalog.registerSupplier("花園フラワーマーケット", "仕入窓口 hanazono@example.com").id().value();
        long minamiboso = catalog.registerSupplier("グリーンファーム南房総", "出荷係 minamiboso@example.com").id().value();
        Map<String, Long> items = new LinkedHashMap<>();
        // 名前、品質維持日数、購入単位、リードタイム、仕入先
        items.put("赤バラ", item("赤バラ", 7, 10, 2, hanazono));
        items.put("ピンクバラ", item("ピンクバラ", 7, 10, 2, hanazono));
        items.put("カーネーション", item("カーネーション", 10, 10, 2, hanazono));
        items.put("白ユリ", item("白ユリ", 8, 5, 3, hanazono));
        items.put("カスミソウ", item("カスミソウ", 6, 5, 1, minamiboso));
        items.put("ガーベラ", item("ガーベラ", 7, 10, 2, minamiboso));
        items.put("ユーカリ", item("ユーカリ", 10, 10, 2, minamiboso));
        return items;
    }

    private long item(String name, int shelfLifeDays, int purchaseUnit, int leadTimeDays, long supplierId) {
        return catalog.registerItem(name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierId).id().value();
    }

    private Map<String, Long> registerProducts(Map<String, Long> items) {
        Map<String, Long> products = new LinkedHashMap<>();
        products.put("記念日の赤バラ花束", product("記念日の赤バラ花束", 7800, items,
                "赤バラ", 12, "カスミソウ", 3, "ユーカリ", 2));
        products.put("母の日のカーネーション", product("母の日のカーネーション", 4800, items,
                "カーネーション", 10, "カスミソウ", 2, "ユーカリ", 2));
        products.put("やさしいピンクブーケ", product("やさしいピンクブーケ", 6500, items,
                "ピンクバラ", 8, "ガーベラ", 4, "カスミソウ", 2, "ユーカリ", 2));
        products.put("ガーベラのお祝い花束", product("ガーベラのお祝い花束", 4200, items,
                "ガーベラ", 8, "カスミソウ", 2, "ユーカリ", 2));
        products.put("白ユリの贈答花束", product("白ユリの贈答花束", 9800, items,
                "白ユリ", 5, "カスミソウ", 3, "ユーカリ", 2));
        return products;
    }

    /** 構成は「単品名, 数量」の並びで渡す。 */
    private long product(String name, int price, Map<String, Long> items, Object... composition) {
        List<CompositionLine> lines = new ArrayList<>();
        for (int i = 0; i < composition.length; i += 2) {
            lines.add(new CompositionLine(new ItemId(items.get((String) composition[i])), (int) composition[i + 1]));
        }
        return catalog.registerProduct(name, price, lines).id().value();
    }

    /** 今日入荷した在庫と、これから入荷する発注済の入荷予定を作る。 */
    private void receiveStock(Map<String, Long> items, LocalDate today) {
        // 今日入荷（発注して、今日の入荷として登録する）
        receivedToday(items.get("赤バラ"), 60, 60, today, null);
        receivedToday(items.get("ピンクバラ"), 30, 30, today, null);
        receivedToday(items.get("カーネーション"), 40, 40, today, null);
        receivedToday(items.get("白ユリ"), 10, 10, today, null);
        receivedToday(items.get("カスミソウ"), 40, 40, today, null);
        receivedToday(items.get("ユーカリ"), 40, 40, today, null);
        // ガーベラは仕入先の都合で、発注より 10 本少なく届いた（入荷の差異）
        receivedToday(items.get("ガーベラ"), 40, 30, today, "仕入先の欠品のため、10 本少なく入荷");
        // 発注済でまだ届いていない（入荷予定。在庫の推移に出る）
        ordered(items.get("赤バラ"), 30, today.plusDays(2));
        ordered(items.get("ガーベラ"), 20, today.plusDays(2));
        ordered(items.get("カスミソウ"), 20, today.plusDays(1));
        ordered(items.get("白ユリ"), 10, today.plusDays(3));
    }

    private void receivedToday(long itemId, int orderedQuantity, int receivedQuantity, LocalDate today, String note) {
        long supplierId = supplierOf(itemId);
        long purchaseOrderId = procurement.place(itemId, supplierId, orderedQuantity, today.plusDays(leadTimeOf(itemId)))
                .id().value();
        procurement.receive(purchaseOrderId, today, receivedQuantity, note);
    }

    private void ordered(long itemId, int quantity, LocalDate expectedDate) {
        procurement.place(itemId, supplierOf(itemId), quantity, expectedDate);
    }

    private long supplierOf(long itemId) {
        return catalog.findItemInfo(itemId).orElseThrow().supplierId();
    }

    private int leadTimeOf(long itemId) {
        return catalog.findItemInfo(itemId).orElseThrow().leadTimeDays();
    }

    private long[] registerCustomers() {
        return new long[] {
            customers.register("山田 花子", "demo-customer-1", CUSTOMER_PASSWORD, "yamada@example.com"),
            customers.register("佐藤 健", "demo-customer-2", CUSTOMER_PASSWORD, "sato@example.com"),
            customers.register("鈴木 みどり", "demo-customer-3", CUSTOMER_PASSWORD, "suzuki@example.com"),
        };
    }

    /**
     * 電話の客（ログインなし）と、リピーターの複数の届け先を作る（Bolt 6。得意先の管理・電話注文・届け先のコピーの確認用）。
     * 在庫を使わないよう、注文ではなく契約で届け先を保存する。値はすべて架空のサンプル。
     */
    private void registerPhoneCustomerAndDestinations(long[] customerIds) {
        customers.registerPhoneCustomer("高田 聡", "090-0000-0009");
        customers.rememberDestination(customerIds[0], "山田 太郎", "大阪府大阪市サンプル区 9-8-7", "06-0000-0010",
                java.time.LocalDateTime.now());
    }

    /**
     * 届け日の変更の申込を 1 件作る（Bolt 7。スタッフの判断画面と、得意先の「申込中」の表示の確認用）。
     * 山田 花子の「これから出す」受注（届け日は 3 日後）を、2 日遅らせたい申込。判断はスタッフがする。
     */
    private void requestDateChange(long customerId, long orderId, LocalDate today) {
        dateChanges.request(customerId, orderId, today.plusDays(5));
    }

    /** 受注を作る。今日出す 5 件（届け日は明日）と、これから出す 3 件。 */
    private List<Long> placeOrders(long[] c, Map<String, Long> p, LocalDate today) {
        List<Long> ids = new ArrayList<>();
        // 今日出す（届け日は明日）
        ids.add(place(1, c[0], p.get("記念日の赤バラ花束"), "山田 一郎", "東京都港区サンプル町 1-2-3", "03-0000-0001",
                today.plusDays(1), "結婚 30 周年おめでとうございます"));
        ids.add(place(2, c[0], p.get("母の日のカーネーション"), "山田 春子", "神奈川県横浜市サンプル区 4-5-6", "045-000-0002",
                today.plusDays(1), "いつもありがとう"));
        ids.add(place(3, c[1], p.get("やさしいピンクブーケ"), "高橋 美咲", "東京都世田谷区サンプル台 7-8-9", "03-0000-0003",
                today.plusDays(1), "ご出産おめでとうございます"));
        ids.add(place(4, c[2], p.get("白ユリの贈答花束"), "田中 誠", "埼玉県さいたま市サンプル町 2-3-4", "048-000-0004",
                today.plusDays(1), "開店のお祝いです"));
        ids.add(place(5, c[1], p.get("白ユリの贈答花束"), "伊藤 恵子", "千葉県千葉市サンプル区 5-6-7", "043-000-0005",
                today.plusDays(1), "退職おつかれさまでした"));
        // これから出す
        ids.add(place(6, c[2], p.get("ガーベラのお祝い花束"), "渡辺 優", "東京都渋谷区サンプル通り 3-4-5", "03-0000-0006",
                today.plusDays(2), "合格おめでとう"));
        ids.add(place(7, c[0], p.get("記念日の赤バラ花束"), "山田 一郎", "東京都港区サンプル町 1-2-3", "03-0000-0001",
                today.plusDays(3), "誕生日おめでとう"));
        ids.add(place(8, c[1], p.get("母の日のカーネーション"), "佐藤 久子", "東京都練馬区サンプル原 6-7-8", "03-0000-0008",
                today.plusDays(5), "母の日に感謝をこめて"));
        return ids;
    }

    private long place(int no, long customerId, long productId, String name, String address, String phone,
                       LocalDate deliveryDate, String message) {
        PlaceResult result = orders.place(new PlaceCommand(customerId, "demo-order-" + no, productId, name, address,
                phone, deliveryDate, message));
        if (result instanceof PlaceResult.Placed placed) {
            return placed.orderId();
        }
        throw new IllegalStateException("デモの受注を受け付けられませんでした: " + result);
    }

    private void dispose(long itemId, int quantity, DisposalReason reason, String note) {
        long lotId = stock.stockOf(itemId).lots().get(0).id();
        stock.dispose(itemId, lotId, quantity, reason, note);
    }
}
