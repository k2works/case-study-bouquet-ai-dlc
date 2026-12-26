package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.inventory.parts.InventoryParts;
import com.bouquet.ordering.parts.OrderingParts;
import com.bouquet.projection.screen.ProjectionView.Day;
import com.bouquet.shared.Role;
import com.bouquet.staffconsole.StockChart;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.TestClock;
import com.microsoft.playwright.Page;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * 画面と保存の速さを測ります（NFR1.1、NFR1.2、NFR1.6、NFR1.7、NFR1.12、NFR1.13、performance-design.md）。
 *
 * <p>単品 200 件、花束 100 件（1 つは 50 行、ほかは 5 行）、受注 100 件、ログインの状態 1,000 件、ログインの失敗の記録 10,000 件を入れ、30 回温めた後に
 * 100 回測ります。操作したときから表示し終わる（load）までの時間の、小さい順で 95 番目が 1 秒以内であることを確かめます。ふだんのテストと CI では動かしません。
 */
@Tag("u1")
@Tag("speed")
class SpeedTest extends BrowserTest {

  private static final int WARM_UP = 30;
  private static final int MEASURED = 100;
  private static final double LIMIT_MS = 1000;
  private static final int ITEMS = 200;
  private static final int BOUQUETS = 100;
  private static final int ORDERS = 9_000;
  private static final double OUTBOUND_LIMIT_MS = 500;
  private static final double C6_LIMIT_MS = 200;
  private static final long OLD_ARRIVALS_ITEM = 21;

  @Autowired private OrderingParts parts;
  @Autowired private InventoryParts inventoryParts;
  @Autowired private PlatformTransactionManager transactions;
  @Autowired private SpringTemplateEngine templates;

  private final SoftAssertions softly = new SoftAssertions();
  private final AtomicInteger serial = new AtomicInteger();

  /** 単品 50 行の花束です。注文の測定にも、この花束を使います。 */
  private final long bouquetId = BOUQUETS;

  @BeforeEach
  void データを入れる() {
    jdbc.update(
        """
        insert into catalog.item
          (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
        select '単品 ' || n, 5, 10, 2, 'A 生花' from generate_series(1, ?) n
        """,
        ITEMS);
    jdbc.update(
        """
        insert into catalog.bouquet (name, price, sale_status)
        select '花束 ' || n, 3000 + n, 'ON_SALE' from generate_series(1, ?) n
        """,
        BOUQUETS);
    jdbc.update(
        """
        insert into catalog.bouquet_component (bouquet_id, line_no, item_id, quantity)
        select b, n, 1 + (b + n) %% %1$d, 10
        from generate_series(1, %2$d) b, generate_series(0, 49) n where n < 5 or b = %2$d
        """
            .formatted(ITEMS, BOUQUETS));
    shop.orders(100);
    // 時計の 1 時間前の記録なので、期限にも掃除にもかからない
    jdbc.update(
        """
        insert into accounts.login_session (session_id, account_kind, account_id, last_activity_at)
        select md5(n::text) || md5('session' || n), 'CUSTOMER', 1, ?
        from generate_series(1, 1000) n
        """,
        TestClock.DEFAULT_NOW.minusHours(1));
    jdbc.update(
        """
        insert into accounts.login_failure (account_kind, email_key, failed_count, last_failed_at)
        select 'CUSTOMER', md5(n::text) || md5('failure' || n), 1, ?
        from generate_series(1, 10000) n
        """,
        TestClock.DEFAULT_NOW.minusHours(1));
  }

  @Test
  void 得意先向けの画面と保存() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Page visitor = open(PHONE_WIDTH);
    measureScreen("S-01 商品一覧", visitor, "/");
    measureScreen("S-08 ログイン", visitor, "/login" + returnToOrder());
    measureScreen("S-09 会員登録", visitor, "/register" + returnToOrder());
    measureSave("ログインする", visitor, "login", "to-confirm", () -> toLogin(visitor, taro));
    measureSave("会員登録をする", visitor, "register", "to-confirm", () -> toRegister(visitor));

    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer("例 次郎", "jiro@example.com"));
    String input = "/orders/new?bouquetId=" + bouquetId;
    measureScreen("S-02a 注文の入力", customer, input);
    measureSave(
        "S-02b 内容の確認へ進む",
        customer,
        "to-confirm",
        "place-order",
        () -> {
          customer.navigate(input);
          fillOrder(customer);
        });
    measureSave(
        "注文を確定する",
        customer,
        "place-order",
        "order-number",
        () -> {
          customer.navigate(input);
          fillOrder(customer);
          customer.getByTestId("to-confirm").click();
          assertThat(customer.getByTestId("place-order")).isVisible();
        });
    String done = customer.url();
    measureScreen("S-02c 注文の完了", customer, done);
    softly.assertAll();
  }

  @Test
  void スタッフ向けの画面と保存() {
    Credentials all = testAccounts.staff("zenbu@example.com", Role.values());
    Page visitor = open(DESKTOP_WIDTH);
    measureScreen("S-10 スタッフのログイン", visitor, "/staff/login");
    measureSave(
        "スタッフがログインする",
        visitor,
        "login",
        "operator-name",
        () -> {
          visitor.context().clearCookies();
          visitor.navigate("/staff/login");
          fillCredentials(visitor, all);
        });

    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.values()));
    measureScreen("S-03 受注一覧", staff, "/staff/orders");
    measureScreen("S-04 単品の一覧", staff, "/staff/items");
    measureScreen("S-04b 単品の登録", staff, "/staff/items/new");
    measureScreen("S-05b 花束の登録", staff, "/staff/bouquets/new");
    measureSave("花束を登録する（50 行）", staff, "save", "registered", () -> toBouquet(staff));
    measureSave("単品を登録する", staff, "save", "registered", () -> toItem(staff));
    softly.assertAll();
  }

  @Test
  @Tag("u3")
  void 商品の管理の画面と操作() {
    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER, Role.FLORIST));
    String item = "/staff/items/1/edit";
    String bouquet = "/staff/bouquets/" + bouquetId + "/edit";
    measureScreen("S-04b 単品の修正", staff, item);
    measureScreen("S-05 花束の一覧", staff, "/staff/bouquets");
    measureScreen("S-05b 花束の修正（50 行）", staff, bouquet);
    measureSave("単品を直す", staff, "save", "saved", () -> toChange(staff, item, "purchaseUnit", "20"));
    measureSave(
        "花束を直す（50 行）", staff, "save", "saved", () -> toChange(staff, bouquet, "price", "4000"));
    measureSave("販売を止める", staff, "change-sale-status", "stopped", () -> toSwitch(staff, "ON_SALE"));
    measureSave("販売中に戻す", staff, "change-sale-status", "resumed", () -> toSwitch(staff, "STOPPED"));
    measureSave(
        "ほかの人が先に更新した断り：単品",
        staff,
        "save",
        "latest",
        () -> {
          toChange(staff, item, "purchaseUnit", "30");
          jdbc.update("update catalog.item set revision = revision + 1 where item_id = 1");
        });
    measureSave(
        "ほかの人が先に更新した断り：花束（50 行）",
        staff,
        "save",
        "latest",
        () -> {
          toChange(staff, bouquet, "price", "5000");
          jdbc.update(
              "update catalog.bouquet set revision = revision + 1 where bouquet_id = ?", bouquetId);
        });

    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    measureSave(
        "販売停止のため確定を断る", customer, "place-order", "choose-again", () -> toStoppedOrder(customer));
    softly.assertAll();
  }

  /** 受注 9,000 件（1 割が取消、出荷日は今日の前後 90 日）を足した状態で、U4 の画面と操作を測ります（NFR1.17〜NFR1.19）。 */
  @Test
  @Tag("u4")
  void 受注の画面と操作() {
    shop.ordersAcrossDays(ORDERS);
    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.ORDER_CLERK));
    measureScreen("S-03 受注一覧（条件なし、1 ページ目）", staff, "/staff/orders");
    measureScreen(
        "S-03 受注一覧（絞り込んだ 1 ページ目）", staff, "/staff/orders?status=ACCEPTED&shippingDate=2026-12-25");
    measureScreen("S-03 受注一覧（最後のページ）", staff, "/staff/orders?page=9999");
    measureScreen("S-11 受注の詳細", staff, "/staff/orders/00201");
    measureSave("受注を取り消す", staff, "confirm-cancel", "cancelled-now", () -> toCancel(staff));

    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    String input = "/orders/new?bouquetId=" + bouquetId;
    measureScreen("S-02a 注文の入力", customer, input);
    measureSave(
        "注文を確定する", customer, "place-order", "order-number", () -> toConfirmation(customer, input));
    measureSave(
        "確定の再送（最初の注文番号を返す）",
        customer,
        "place-order",
        "order-number",
        () -> {
          toConfirmation(customer, input);
          customer.evaluate(
              """
              async () => {
                const form = document.querySelector('form[action$="/orders"]');
                await fetch(form.action, {
                  method: 'POST', body: new URLSearchParams(new FormData(form)), redirect: 'manual'
                });
              }
              """);
        });
    measureSave(
        "確定の断り（範囲の外）",
        customer,
        "place-order",
        "alert",
        () -> {
          toConfirmation(customer, input);
          customer.evaluate(
              "() => { document.querySelector('input[name=deliveryDate]').value = '2026-12-21'; }");
        });
    measureSave(
        "確定の断り（販売停止）", customer, "place-order", "choose-again", () -> toStoppedOrder(customer));

    LocalDate today = LocalDate.of(2026, 12, 21);
    measure(
        "出庫予定の集計（単品 1、90 日）",
        OUTBOUND_LIMIT_MS,
        () -> {},
        () -> parts.outbound(1, today, today.plusDays(90)),
        () -> {});
    softly.assertAll();
  }

  /**
   * 単品 200 件のうち 20 件が上限（在庫の行 50 行、入荷予定 50 件）で、21 件目は、数えた日より前の古い入荷予定を 1,000 件持つ状態で、U5
   * の画面と操作を測ります（NFR1.25、NFR1.26、NFR1.29）。
   */
  @Test
  @Tag("u5")
  void 在庫と入荷予定の画面と操作() {
    stockData();
    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
    measureScreen("S-06 を開く（単品 200 件）", staff, "/staff/inventory");
    measureScreen("S-06 単品を選ぶ（50 行、50 件）", staff, "/staff/inventory/1");
    measureSave(
        "S-06 保存する（50 行、50 件）", staff, "save", "saved", () -> staff.navigate("/staff/inventory/1"));
    measureSave(
        "S-06 保存する（古い入荷予定 1,000 件）",
        staff,
        "save",
        "saved",
        () -> staff.navigate("/staff/inventory/" + OLD_ARRIVALS_ITEM));
    measureSave(
        "S-06 先に更新された断り（50 行、50 件）",
        staff,
        "save",
        "conflict",
        () -> {
          staff.navigate("/staff/inventory/1");
          jdbc.update("update inventory.item_stock set version = version + 1 where item_id = 1");
        });
    LocalDate today = LocalDate.of(2026, 12, 21);
    measure(
        "C6 在庫と入荷予定を読む（50 行、50 件）",
        C6_LIMIT_MS,
        () -> {},
        () -> inventoryParts.stockAndArrivals(1, today.plusDays(90)),
        () -> {});
    measure(
        "C6 在庫と入荷予定を読む（古い入荷予定 1,000 件）",
        C6_LIMIT_MS,
        () -> {},
        () -> inventoryParts.stockAndArrivals(OLD_ARRIVALS_ITEM, today.plusDays(90)),
        () -> {});
    softly.assertAll();
  }

  /**
   * 受注 9,000 件、単品 200 件の S-07 を開く、単品を切り替える、C6 を外側の取引の中から 4
   * 並列で呼ぶ形を測ります（NFR1.31、NFR1.32、NFR1.36、NFR8.53）。
   */
  @Test
  @Tag("u6")
  void 在庫推移の画面と操作() {
    stockData();
    shop.ordersAcrossDays(ORDERS);
    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
    measureScreen("S-07 を開く（受注 9,000 件、単品 200 件）", staff, "/staff/projection");
    measureScreen("S-07 単品を切り替える（受注 9,000 件）", staff, "/staff/projection?itemId=2");
    measureScreen("S-07 単品を切り替える（古い入荷予定 1,000 件）", staff, "/staff/projection?itemId=21");
    measureScreen("S-07 数えていない単品（受注 9,000 件）", staff, "/staff/projection?itemId=100");
    LocalDate today = LocalDate.of(2026, 12, 21);
    measure(
        "C6 外側の取引の中から 4 並列で読む（50 行、50 件）",
        C6_LIMIT_MS * 4,
        () -> {},
        () -> fourInOuterTransactions(today),
        () -> {});
    softly.assertAll();
  }

  private void fourInOuterTransactions(LocalDate today) {
    try {
      Concurrently.run(
          4,
          () ->
              new TransactionTemplate(transactions)
                  .execute(_ -> inventoryParts.stockAndArrivals(1, today.plusDays(13))));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  /** 受注 36,500 件で、数えた日が 1 年前の S-07 を測ります。2 秒を超えたら、索引の案とともに報告します（NFR1.32、NFR1.36）。 */
  @Test
  @Tag("u6")
  void 数えた日が_1_年前の在庫推移() {
    stockData();
    shop.ordersAcrossDays(36_500);
    jdbc.update("update inventory.item_stock set counted_on = date '2025-12-21' where item_id = 1");
    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
    measure(
        "S-07 数えた日が 1 年前（受注 36,500 件）",
        2000,
        () -> {},
        () -> staff.navigate("/staff/projection?itemId=1"),
        () -> {});
    softly.assertAll();
  }

  /**
   * グラフ用の値を作る時間と、テンプレートが SVG を書き出す時間を、画面の外で、S-07
   * 全体とは別に測ります（NFR1.45）。条件の値は置かず、報告だけです。遅いときに、読み取り、計算、グラフのどれが原因かを分けて見るためです。
   *
   * <p>1 回が短いので、まとめて繰り返した時間を、1 回あたりに直して出します。
   */
  @Test
  @Tag("u9")
  void グラフ用の値を作る時間と_SVG_を書き出す時間() {
    List<Day> days = new ArrayList<>();
    int[] balances = {20, 35, 30, 15, -10, -10, -10, 5, 12, 0, -3, 40, 22, 9};
    for (int i = 0; i < balances.length; i++) {
      days.add(new Day(LocalDate.of(2026, 12, 21).plusDays(i), 0, 0, 0, balances[i], 0));
    }
    measureBatch("グラフ用の値を作る（14 日分）", 2_000, () -> StockChart.of(days));
    StockChart chart = StockChart.of(days);
    measureBatch(
        "SVG を書き出す（14 日分）",
        100,
        () ->
            templates.process(
                "staff/projection",
                Set.of(".chart-block"),
                new Context(Locale.JAPAN, Map.of("chart", chart))));
    // 書き出せていることの確かめ。書き出せていなければ、速さの数字に意味がない
    softly
        .assertThat(
            templates.process(
                "staff/projection",
                Set.of(".chart-block"),
                new Context(Locale.JAPAN, Map.of("chart", chart))))
        .contains("<svg", "<rect");
    softly.assertAll();
  }

  /** 同じ作業を決まった回数まとめて動かした時間を、1 回あたりのマイクロ秒に直し、95 番目を報告します。 */
  private static void measureBatch(String name, int repeat, Runnable work) {
    double[] times = new double[MEASURED];
    for (int i = -WARM_UP; i < MEASURED; i++) {
      long start = System.nanoTime();
      for (int j = 0; j < repeat; j++) {
        work.run();
      }
      double perCall = (System.nanoTime() - start) / 1_000.0 / repeat;
      if (i >= 0) {
        times[i] = perCall;
      }
    }
    Arrays.sort(times);
    System.out.printf(
        "速さ | %s | 中央 %.1f μs | 95 番目 %.1f μs | 最大 %.1f μs（1 回あたり）%n",
        name, times[MEASURED / 2 - 1], times[MEASURED * 95 / 100 - 1], times[MEASURED - 1]);
  }

  /** 単品 1〜20 は在庫 50 行と入荷予定 50 件、単品 21 はさらに数えた日より前の入荷予定 1,000 件を持つ状態にします。 */
  private void stockData() {
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        select n, date '2026-12-21', 1, ?, 1, '例 花子' from generate_series(1, 21) n
        """,
        TestClock.DEFAULT_NOW);
    jdbc.update(
        """
        insert into inventory.stock_lot (item_id, arrived_on, quantity)
        select i, date '2026-12-21' - n, case when n <= 3 then 10 else 0 end
        from generate_series(1, 21) i, generate_series(1, 50) n
        """);
    jdbc.update(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        select i, date '2026-12-21' + n, 5 from generate_series(1, 21) i, generate_series(0, 49) n
        """);
    jdbc.update(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        select ?, date '2026-12-21' - n, 5 from generate_series(1, 1000) n
        """,
        OLD_ARRIVALS_ITEM);
  }

  private void toConfirmation(Page page, String input) {
    page.navigate(input);
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    assertThat(page.getByTestId("place-order")).isVisible();
  }

  /** 取り消した受注を受注済へ戻してから、取り消しの確認の画面を開きます。 */
  private void toCancel(Page page) {
    jdbc.update(
        """
        update ordering.customer_order
        set status = 'ACCEPTED', cancelled_at = null, cancelled_by_staff_id = null,
            cancelled_by_name = null
        where order_number = 201
        """);
    page.navigate("/staff/orders/201/cancel");
  }

  private static void toChange(Page page, String path, String box, String value) {
    page.navigate(path);
    page.getByTestId(box).fill(value);
  }

  /** 一覧の最後の花束（50 行）を、決まった状態にしてから一覧を開きます。 */
  private void toSwitch(Page page, String saleStatus) {
    setSaleStatus(saleStatus);
    page.navigate("/staff/bouquets");
  }

  /** 確認の画面を開いた後に、販売を止めます。次の回のために、初めに販売中へ戻します。 */
  private void toStoppedOrder(Page page) {
    setSaleStatus("ON_SALE");
    page.navigate("/orders/new?bouquetId=" + bouquetId);
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    assertThat(page.getByTestId("place-order")).isVisible();
    setSaleStatus("STOPPED");
  }

  private void setSaleStatus(String saleStatus) {
    jdbc.update(
        "update catalog.bouquet set sale_status = ? where bouquet_id = ?", saleStatus, bouquetId);
  }

  @Test
  @Tag("u2")
  void アカウントの画面と操作() {
    Page visitor = open(DESKTOP_WIDTH);
    measureScreen("S-08 ログイン（知らせつき）", visitor, "/login?notice=expired");
    measureScreen("S-10 スタッフのログイン（戻り先つき）", visitor, "/staff/login?return=%2Fstaff%2Fitems");
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Credentials hanako = testAccounts.staff("hanako@example.com", Role.FLORIST);
    measureFailure("得意先：登録のあるアドレスの失敗", visitor, "/login", taro.email());
    measureFailure("得意先：登録のないアドレスの失敗", visitor, "/login", "nashi@example.com");
    measureFailure("スタッフ：登録のあるアドレスの失敗", visitor, "/staff/login", hanako.email());
    measureFailure("スタッフ：登録のないアドレスの失敗", visitor, "/staff/login", "nashi@example.com");

    Page florist = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    measureScreen("S-13 使えない画面", florist, "/staff/orders");
    Page jiro = open(PHONE_WIDTH, testAccounts.loggedInCustomer("例 次郎", "jiro@example.com"));
    measureExtend("得意先：ログインを延ばす", jiro, "/");
    measureExtend("スタッフ：ログインを延ばす", florist, "/staff/bouquets/new");
    measureSave(
        "得意先：ログアウトする", visitor, "logout", "notice", () -> toLogout(visitor, "/login", taro));
    measureSave(
        "スタッフ：ログアウトする",
        visitor,
        "logout",
        "notice",
        () -> toLogout(visitor, "/staff/login", hanako));
    softly.assertAll();
  }

  /** 5 回で止まると計算をしなくなるので、1 回ごとに、この測定で付いた失敗の記録を消します。 */
  private void measureFailure(String name, Page page, String path, String email) {
    measureSave(
        name,
        page,
        "login",
        "alert",
        () -> {
          jdbc.update(
              "delete from accounts.login_failure where last_failed_at >= ?",
              TestClock.DEFAULT_NOW);
          page.navigate(path);
          fillCredentials(page, new Credentials(email, "chigau-aikotoba"));
        });
  }

  /** 期限を読み、延ばし、延ばしたと出るまでを測ります。 */
  private void measureExtend(String name, Page page, String path) {
    page.navigate(path);
    AtomicInteger seconds = new AtomicInteger();
    measure(
        name,
        () -> {
          // 1 秒より短い間は期限を書き込まないので、書き込みも含めて測れるように時計を進める
          testClock.set(TestClock.DEFAULT_NOW.plusSeconds(seconds.addAndGet(2)));
          page.evaluate(
              """
              document.querySelector("[data-session]").replaceChildren(
                document.querySelector("[data-session-warning]").content.cloneNode(true))
              """);
        },
        () -> {
          page.getByTestId("extend").click();
          page.locator("[data-session]:text-is('ログインを延ばしました。')").waitFor();
        },
        () -> {});
    testClock.set(TestClock.DEFAULT_NOW);
  }

  private static void toLogout(Page page, String path, Credentials credentials) {
    page.navigate(path);
    fillCredentials(page, credentials);
    page.getByTestId("login").click();
    assertThat(page.getByTestId("logout")).isVisible();
  }

  private void toLogin(Page page, Credentials credentials) {
    page.context().clearCookies();
    page.navigate("/login" + returnToOrder());
    fillCredentials(page, credentials);
  }

  /** 選んだ花束の注文へ戻る、戻り先の値です。 */
  private String returnToOrder() {
    return "?return=%2Forders%2Fnew%3FbouquetId%3D" + bouquetId;
  }

  private static void fillCredentials(Page page, Credentials credentials) {
    page.getByTestId("email").fill(credentials.email());
    page.getByTestId("password").fill(credentials.password());
  }

  private void toRegister(Page page) {
    page.context().clearCookies();
    page.navigate("/register" + returnToOrder());
    page.getByTestId("name").fill("例 三郎");
    page.getByTestId("email").fill("saburo-" + serial.incrementAndGet() + "@example.com");
    page.getByTestId("phone").fill("000-0000-0003");
    page.getByTestId("password").fill("rei-no-aikotoba");
  }

  /** 単品 50 行の花束を入れます。件数が増え続けないように、前の回に登録したものは消します。 */
  private void toBouquet(Page page) {
    jdbc.update("delete from catalog.bouquet_component where bouquet_id > ?", BOUQUETS);
    jdbc.update("delete from catalog.bouquet where bouquet_id > ?", BOUQUETS);
    page.navigate("/staff/bouquets/new");
    page.getByTestId("name").fill("新しい花束 " + serial.incrementAndGet());
    page.getByTestId("price").fill("5000");
    page.evaluate(
        """
        () => {
          const all = (id) => document.querySelectorAll(`[data-testid=${id}]`);
          for (let row = 1; row < 50; row++) {
            all("add-row")[0].click();
          }
          all("item")[0].focus();
          all("item").forEach((field, row) => (field.value = String(row + 1)));
          all("quantity").forEach((field) => (field.value = "10"));
        }
        """);
    assertThat(page.getByTestId("row")).hasCount(50);
  }

  private void toItem(Page page) {
    jdbc.update("delete from catalog.item where item_id > ?", ITEMS);
    page.navigate("/staff/items/new");
    page.getByTestId("name").fill("新しい単品 " + serial.incrementAndGet());
    page.getByTestId("shelfLifeDays").fill("5");
    page.getByTestId("purchaseUnit").fill("10");
    page.getByTestId("leadTimeDays").fill("2");
    page.getByTestId("supplierName").fill("A 生花");
  }

  private void measureScreen(String name, Page page, String path) {
    measure(name, () -> {}, () -> page.navigate(path), () -> {});
  }

  /** ボタンを押してから、次の画面の load までを測ります。次の画面にあるはずの部品で、うまくいったことも確かめます。 */
  private void measureSave(
      String name, Page page, String button, String expected, Runnable prepare) {
    AtomicBoolean loaded = new AtomicBoolean();
    page.onLoad(_ -> loaded.set(true));
    measure(
        name,
        () -> {
          prepare.run();
          loaded.set(false);
        },
        () -> {
          page.getByTestId(button).last().click();
          page.waitForCondition(loaded::get);
        },
        () -> assertThat(page.getByTestId(expected)).isVisible());
  }

  private void measure(String name, Runnable prepare, Runnable operation, Runnable check) {
    measure(name, LIMIT_MS, prepare, operation, check);
  }

  private void measure(
      String name, double limit, Runnable prepare, Runnable operation, Runnable check) {
    double[] times = new double[MEASURED];
    for (int i = -WARM_UP; i < MEASURED; i++) {
      prepare.run();
      long start = System.nanoTime();
      operation.run();
      double time = (System.nanoTime() - start) / 1_000_000.0;
      check.run();
      if (i >= 0) {
        times[i] = time;
      }
    }
    Arrays.sort(times);
    double p95 = times[MEASURED * 95 / 100 - 1];
    System.out.printf(
        "速さ | %s | 中央 %.0f ms | 95 番目 %.0f ms | 最大 %.0f ms%n",
        name, times[MEASURED / 2 - 1], p95, times[MEASURED - 1]);
    softly.assertThat(p95).as(name + " の 95 番目の時間（ミリ秒）").isLessThanOrEqualTo(limit);
  }
}
