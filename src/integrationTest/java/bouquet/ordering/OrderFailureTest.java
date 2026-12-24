package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.testing.TestDatabase;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DuplicateKeyException;

@Tag("u5")
@DisplayName("確定の各段の失敗（BR31.2、BR31.8、NFR7.15、NFR7.23）")
class OrderFailureTest {
  private static OrderCase orders;
  private static Ordering ordering;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated());
    ordering = orders.app.get(Ordering.class);
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @BeforeEach
  void prepare() {
    orders.clear();
    orders.item("BA001", 10);
    orders.item("BA002", 10);
    orders.product("PR1", "BA001", "BA002");
    orders
        .owner()
        .sql(
            "CREATE OR REPLACE FUNCTION fail_now() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN"
                + " RAISE EXCEPTION 'テストの差し込み' USING ERRCODE = 'XX001'; END $$")
        .update();
  }

  @AfterEach
  void dropTriggers() {
    for (var table :
        new String[] {
          "planned_use", "shop_order", "shop_order_material", "product", "item", "order_draft"
        }) {
      orders.owner().sql("DROP TRIGGER IF EXISTS inject ON " + table).update();
    }
  }

  @ParameterizedTest(name = "{0} の {1} で失敗する")
  @CsvSource({
    "planned_use, INSERT",
    "shop_order, INSERT",
    "shop_order_material, INSERT",
    "product, UPDATE",
    "item, UPDATE",
    "order_draft, DELETE"
  })
  @DisplayName("各段で失敗すると、受注も使用予定も下書きの削除も、使用済みの印も、前のままに戻る。連番だけが進み、同じ番号でやり直せる")
  void rollsBackEverything(String table, String operation) {
    var customer = orders.customer();
    var key = UUID.randomUUID().toString();
    var request = OrderCase.request(key, "PR1", OrderCase.DELIVERY);
    // 入力を下書きに残しておく（確定に失敗しても残る）。
    ordering.reviewOrder(customer, request).value();
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isEqualTo(1);
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject BEFORE %s ON %s FOR EACH ROW EXECUTE FUNCTION fail_now()"
                .formatted(operation, table))
        .update();

    assertThatThrownBy(() -> ordering.confirmOrder(customer, request))
        .isInstanceOf(RuntimeException.class);

    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
    assertThat(orders.count("SELECT count(*) FROM shop_order_material")).isZero();
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isZero();
    assertThat(orders.count("SELECT count(*) FROM product WHERE is_used")).isZero();
    assertThat(orders.count("SELECT count(*) FROM item WHERE is_used")).isZero();
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isEqualTo(1);
    // 連番を取る段（5）より後の失敗では、番号だけが進んでいる。product と item の更新の失敗は段 8 で、同じ。
    var used =
        orders.owner().sql("SELECT is_called FROM order_number_seq").query(Boolean.class).single();
    assertThat(used).as("連番は、取った分だけ進み、戻らない").isTrue();

    orders.owner().sql("DROP TRIGGER inject ON " + table).update();
    var retried = ordering.confirmOrder(customer, request).value();
    assertThat(retried.isDuplicate()).isFalse();
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1);
    assertThat(retried.order().orderNumber()).matches("O\\d{6}");
  }

  @Test
  @DisplayName("連番を取った後の失敗では、番号が戻らず、次の確定は先の番号の次になる")
  void numberIsNotReturned() {
    var customer = orders.customer();
    var failing = OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY);
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject BEFORE INSERT ON shop_order FOR EACH ROW EXECUTE FUNCTION fail_now()")
        .update();
    assertThatThrownBy(() -> ordering.confirmOrder(customer, failing));
    orders.owner().sql("DROP TRIGGER inject ON shop_order").update();

    var next =
        ordering
            .confirmOrder(
                customer,
                OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY))
            .value();

    assertThat(next.order().orderNumber()).isEqualTo("O000002");
  }

  @Test
  @DisplayName("取引の前と構成が変わっていたら、全部戻して 1 回だけやり直し、新しい構成で確定する")
  void retriesOnceWhenRecipeChanges() throws Exception {
    orders.item("BA003", 10);
    var customer = orders.customer();
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY);
    var owner = orders.database.owner();
    try (var holder =
        DriverManager.getConnection(orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      try (var statement = holder.createStatement()) {
        statement.execute("SELECT 1 FROM product WHERE product_code = 'PR1' FOR UPDATE");
        var confirming =
            CompletableFuture.supplyAsync(() -> ordering.confirmOrder(customer, request));
        // 商品の押さえで待つ間に、構成を変える。
        waitUntilBlocked();
        statement.execute(
            "INSERT INTO product_recipe_line (product_code, line_no, item_code, quantity)"
                + " VALUES ('PR1', 3, 'BA003', 1)");
        holder.commit();
        var result = confirming.get(30, TimeUnit.SECONDS);
        assertThat(result.isDone()).isTrue();
        assertThat(result.value().order().materials()).hasSize(3);
      }
    } catch (SQLException e) {
      throw new AssertionError(e);
    }
    assertThat(orders.count("SELECT count(*) FROM shop_order_material")).isEqualTo(3);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isEqualTo(3);
  }

  @Test
  @DisplayName("同じ送信ごとの番号の受注が、確かめを通り抜けて先に入ったとき、同じ得意先なら 1 回目の結果を返し、何も足さない（一意制約の違反）")
  void duplicateKeyReturnsFirstResultOfSameCustomer() throws Exception {
    var customer = orders.customer();
    var key = UUID.randomUUID().toString();
    var request = OrderCase.request(key, "PR1", OrderCase.DELIVERY);

    var result = confirmWhileCompetingOrderIsInserted(customer, customer.id(), request, true);

    assertThat(result.isDone()).isTrue();
    assertThat(result.value().isDuplicate()).isTrue();
    assertThat(result.value().order().orderNumber()).isEqualTo("O900001");
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isEqualTo(0);
    assertThat(orders.count("SELECT count(*) FROM shop_order_material")).isEqualTo(0);
  }

  @Test
  @DisplayName("同じ送信ごとの番号が、ほかの得意先の受注に使われていたら、1 回目の結果を返さず、違反をそのまま上げる。何も足さない")
  void duplicateKeyOfOtherCustomerIsNotReturned() throws Exception {
    var customer = orders.customer();
    var other = orders.customer();
    var key = UUID.randomUUID().toString();
    var request = OrderCase.request(key, "PR1", OrderCase.DELIVERY);

    assertThatThrownBy(
            () -> confirmWhileCompetingOrderIsInserted(customer, other.id(), request, false))
        .hasCauseInstanceOf(DuplicateKeyException.class);
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isEqualTo(0);
  }

  @Test
  @DisplayName("構成が 2 回続けて変わったら、やり直しを 1 回だけして、「もう一度」と断る。何も足さない（NFR7.23）")
  void tryAgainWhenRecipeChangesTwice() throws Exception {
    orders.item("BA003", 10);
    orders.item("BA004", 10);
    var customer = orders.customer();
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY);
    var owner = orders.database.owner();
    try (var productHolder =
            DriverManager.getConnection(orders.database.url(), owner.username(), owner.password());
        var itemHolder =
            DriverManager.getConnection(
                orders.database.url(), owner.username(), owner.password())) {
      productHolder.setAutoCommit(false);
      itemHolder.setAutoCommit(false);
      try (var products = productHolder.createStatement();
          var items = itemHolder.createStatement()) {
        // 2 回目で押さえる単品を、先に別の取引が持つ（キーの共有とは合う押さえ）。
        items.execute("SELECT 1 FROM item WHERE item_code = 'BA003' FOR NO KEY UPDATE");
        products.execute("SELECT 1 FROM product WHERE product_code = 'PR1' FOR UPDATE");
        var confirming =
            CompletableFuture.supplyAsync(() -> ordering.confirmOrder(customer, request));
        // 1 回目: 商品の押さえで待つ間に、構成へ 1 行足す。
        waitUntilBlocked("catalog.lockProduct");
        products.execute(
            "INSERT INTO product_recipe_line (product_code, line_no, item_code, quantity)"
                + " VALUES ('PR1', 3, 'BA003', 1)");
        productHolder.commit();
        // 2 回目: 単品の押さえで待つ間に、構成へもう 1 行足す。
        waitUntilBlocked("catalog.lockItems");
        items.execute(
            "INSERT INTO product_recipe_line (product_code, line_no, item_code, quantity)"
                + " VALUES ('PR1', 4, 'BA004', 1)");
        itemHolder.commit();
        var result = confirming.get(30, TimeUnit.SECONDS);
        assertThat(result.isDone()).isFalse();
        assertThat(result.refusal().reason()).isEqualTo(OrderConfirmation.TRY_AGAIN);
      }
    } catch (SQLException e) {
      throw new AssertionError(e);
    }
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(0);
    assertThat(orders.count("SELECT count(*) FROM shop_order_material")).isEqualTo(0);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isEqualTo(0);
  }

  /**
   * 確定が単品の押さえで待っている間に、同じ送信ごとの番号の受注を、別のつなぎで入れる。確定が待ちを抜けると、確かめは通り、 入れるときに一意制約に違反する。
   *
   * @param isSameCustomer true なら、得意先の押さえと食い合わないよう、外部キーの確かめを外して入れる
   */
  private static Result<Confirmed> confirmWhileCompetingOrderIsInserted(
      Actor customer, String ownerId, OrderRequest request, boolean isSameCustomer)
      throws Exception {
    var owner = orders.database.owner();
    try (var holder =
            DriverManager.getConnection(orders.database.url(), owner.username(), owner.password());
        var competitor =
            DriverManager.getConnection(
                orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      try (var holding = holder.createStatement();
          var inserting = competitor.createStatement()) {
        holding.execute("SELECT 1 FROM item WHERE item_code = 'BA001' FOR UPDATE");
        var confirming =
            CompletableFuture.supplyAsync(() -> ordering.confirmOrder(customer, request));
        waitUntilBlocked("catalog.lockItems");
        if (isSameCustomer) {
          inserting.execute("SET session_replication_role = replica");
        }
        inserting.execute(
            "INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,"
                + " product_name, price, delivery_date, ship_date, recipient_name,"
                + " recipient_address, recipient_phone, sender_name, message, status, ordered_at)"
                + " VALUES ('O900001', '"
                + ownerId
                + "', '"
                + request.submissionKey()
                + "', 'PR1', 'さきの花束', 3000, '2026-04-03', '2026-04-02', '届け先 花子',"
                + " '東京都千代田区 1-1', '0312345678', '贈り主 太郎', 'おめでとう', 'accepted', now())");
        holder.commit();
        try {
          return confirming.get(30, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
          throw new IllegalStateException(e.getCause());
        }
      }
    }
  }

  private static void waitUntilBlocked(String queryName) throws InterruptedException {
    for (var i = 0; i < 300; i++) {
      var waiting =
          orders
              .owner()
              .sql(
                  "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                      + " AND datname = current_database() AND query LIKE :like")
              .param("like", "%" + queryName + "%")
              .query(Integer.class)
              .single();
      if (waiting > 0) {
        return;
      }
      Thread.sleep(100);
    }
    throw new AssertionError(queryName + " で待っていません");
  }

  private static void waitUntilBlocked() throws InterruptedException {
    for (var i = 0; i < 100; i++) {
      var waiting =
          orders
              .owner()
              .sql(
                  "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                      + " AND datname = current_database()")
              .query(Integer.class)
              .single();
      if (waiting > 0) {
        return;
      }
      Thread.sleep(100);
    }
    throw new AssertionError("確定が商品の押さえで待っていません");
  }
}
