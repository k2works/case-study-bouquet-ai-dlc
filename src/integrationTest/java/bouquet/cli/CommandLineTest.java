package bouquet.cli;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.BouquetApplication;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u1")
@DisplayName("この PC の命令（F1、F2、F10、AC2.3.5、BR3.11、BR3.12、BR6、NFR4.2）")
class CommandLineTest {
  private static final Pattern PASSWORD = Pattern.compile("仮のパスワード: (\\S{16})\\n");

  @TempDir private Path logs;

  private final TestDatabase database = TestDatabase.empty();

  /** 命令を動かした結果。 */
  private record Outcome(int status, String out, String err) {}

  @Test
  @DisplayName("表を作る。2 回続けて動かしても変わらず、残りの数を前もって調べられる")
  void migrates() {
    assertThat(run("migrate", "--pending")).isEqualTo(new Outcome(0, "8\n", ""));
    assertThat(tables()).isZero();

    assertThat(run("migrate").out()).contains("表の変更を 8件 行いました。");
    assertThat(tables()).isPositive();
    assertThat(run("migrate").out()).contains("表の変更はありません。");
    assertThat(run("migrate", "--pending").out()).isEqualTo("0\n");
  }

  @Test
  @DisplayName("最初の管理者を作り、仮のパスワードを 1 回だけ示す。そのパスワードで入れて、記録には残らない")
  void createsFirstAdmin() throws IOException {
    run("migrate");

    var created = run("create-admin", "Sato", "佐藤 花子");

    assertThat(created.status()).isZero();
    assertThat(created.out()).contains("担当者ID: sato", "まで（24時間）", "この画面にだけ示します。");
    var password = passwordIn(created);
    try (var app = TestApp.web(database.app(), new TestClock(Instant.now().toString()))) {
      var login = new WebClient(app.port()).logIn("sato", password);
      assertThat(WebClient.locationOf(login)).isEqualTo("/password");
    }
    assertThat(logText()).doesNotContain(password, "佐藤").contains("\"command\":\"create-admin\"");

    var again = run("create-admin", "suzuki", "鈴木");
    assertThat(again.status()).isNotZero();
    assertThat(again.out()).isEmpty();
    assertThat(again.err()).contains("管理者がすでにいるため、作りませんでした。入れないときは、仮のパスワードを出し直す命令を使ってください。");
  }

  @Test
  @DisplayName("管理者の入力の誤りは、直し方をすべて示して、何も作らない")
  void showsEveryInputError() {
    run("migrate");

    var outcome = run("create-admin", "佐藤", "");

    assertThat(outcome.status()).isNotZero();
    assertThat(outcome.err()).contains("半角の英字、数字、ハイフンで、20文字までで入れてください。", "氏名を入れてください。");
    assertThat(count("staff_member")).isZero();
  }

  @Test
  @DisplayName("管理者の仮のパスワードを出し直す。使える管理者でなければ理由を示す")
  void reissuesPassword() {
    run("migrate");
    var first = passwordIn(run("create-admin", "sato", "佐藤"));

    var reissued = run("reset-admin-password", "sato");

    assertThat(reissued.status()).isZero();
    assertThat(passwordIn(reissued)).isNotEqualTo(first);
    var unknown = run("reset-admin-password", "dare");
    assertThat(unknown.status()).isNotZero();
    assertThat(unknown.err()).contains("使える管理者の中に、その担当者IDがありません。");
  }

  @Test
  @DisplayName("確認用のデータを入れて、件数を示し、操作の記録に残す。消すと、消した件数を示す")
  void addsAndRemovesCheckData() {
    run("migrate");
    Fixtures.item(database.asOwner(), "BA001", 3);

    var added = run("check-data", "add", "ba001");

    assertThat(added).isEqualTo(new Outcome(0, "確認用のデータを入れました: 入荷分 1件、使用予定 6件、入荷予定 4件\n", ""));
    var removed = run("check-data", "remove", "BA001");
    assertThat(removed.out()).isEqualTo("確認用のデータを消しました: 入荷分 1件、使用予定 6件、入荷予定 4件\n");
    assertThat(run("check-data", "remove", "BA001").status()).isZero();
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT content || ' ' || target_id || ' ' || actor_kind FROM operation_entry"
                        + " ORDER BY occurred_at, entry_id")
                .query(String.class)
                .list())
        .containsExactly(
            "確認用のデータを入れた BA001 system", "確認用のデータを消した BA001 system", "確認用のデータを消した BA001 system");
  }

  @Test
  @Tag("u5")
  @DisplayName("受注と使用予定のずれを数える。確認用の番号と過去の使用予定は数えず、何も変えない（BR31.10、AC3.2.2）")
  void checksOrders() throws IOException {
    run("migrate");
    var owner = database.asOwner();
    Fixtures.item(owner, "BA001", 5);
    Fixtures.product(owner, "PR1", "BA001");
    var today = "(now() AT TIME ZONE 'Asia/Tokyo')::date";
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES ('00000000000000000000000000000001', '得意先', 'a@example.com', 'なし',"
                + " now())")
        .update();
    assertThat(run("check-orders")).isEqualTo(new Outcome(0, "受注 0件 と使用予定 0件 に、ずれはありません。\n", ""));

    owner
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at)
            VALUES ('O000007', '00000000000000000000000000000001', 'k7', 'PR1', '花束', 3000,
                %s + 6, %s + 5, '届け先', '東京都', '0312345678', '贈り主', '', 'accepted', now()),
              ('O000006', '00000000000000000000000000000001', 'k6', 'PR1', '花束', 3000,
                %s + 6, %s + 5, '届け先', '東京都', '0312345678', '贈り主', '', 'cancelled', now())
            """
                .formatted(today, today, today, today))
        .update();
    owner
        .sql(
            "INSERT INTO shop_order_material VALUES ('O000007', 'BA001', 1), ('O000006', 'BA001', 1)")
        .update();
    owner
        .sql(
            "INSERT INTO planned_use VALUES ('T9', 'CHECK-1', 'BA001', "
                + today
                + " + 5, 1),"
                + " ('T10', 'LOAD-J-1-1', 'BA001', "
                + today
                + " - 3, 1)")
        .update();

    var missing = run("check-orders");
    assertThat(missing.status()).isEqualTo(1);
    assertThat(missing.err())
        .contains("O000007 使用予定がありません")
        .doesNotContain("O000006", "CHECK-1", "LOAD-J");
    owner
        .sql("INSERT INTO planned_use VALUES ('T1', 'O000007', 'BA001', " + today + " + 5, 1)")
        .update();
    assertThat(run("check-orders").out()).contains("受注 1件 と使用予定 1件 に、ずれはありません。");
    owner.sql("UPDATE planned_use SET quantity = 2 WHERE planned_use_id = 'T1'").update();
    assertThat(run("check-orders").err()).contains("O000007 受注は 1行 1本、使用予定は 1行 2本です");
    owner
        .sql("INSERT INTO planned_use VALUES ('T2', 'O000099', 'BA001', " + today + " + 7, 1)")
        .update();
    assertThat(run("check-orders").err()).contains("O000099 受注がない使用予定です");
    assertThat(logText()).contains("\"event\":\"order.reconciliation-gap\"");
    assertThat(run("check-orders", "x").status()).isEqualTo(2);
  }

  @Test
  @Tag("u6")
  @DisplayName("届け日の変更の履歴と受注のずれを数える。履歴のない受注は数えず、何も変えない（U6）")
  void checksDeliveryChangeHistory() throws IOException {
    run("migrate");
    var owner = database.asOwner();
    Fixtures.item(owner, "BA001", 5);
    Fixtures.product(owner, "PR1", "BA001");
    var today = "(now() AT TIME ZONE 'Asia/Tokyo')::date";
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES ('00000000000000000000000000000001', '得意先', 'a@example.com', 'なし',"
                + " now())")
        .update();
    owner
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at)
            VALUES ('O000007', '00000000000000000000000000000001', 'k7', 'PR1', '花束', 3000,
                %s + 6, %s + 5, '届け先', '東京都', '0312345678', '贈り主', '', 'accepted', now())
            """
                .formatted(today, today))
        .update();
    owner.sql("INSERT INTO shop_order_material VALUES ('O000007', 'BA001', 1)").update();
    owner
        .sql("INSERT INTO planned_use VALUES ('T1', 'O000007', 'BA001', " + today + " + 5, 1)")
        .update();
    assertThat(run("check-orders").out()).contains("受注 1件 と使用予定 1件 に、ずれはありません。");

    owner
        .sql(
            "INSERT INTO order_delivery_change VALUES ('O000007', 1, "
                + today
                + " + 3, "
                + today
                + " + 6, 'sato', now())")
        .update();
    assertThat(run("check-orders").out()).contains("ずれはありません。");

    owner.sql("UPDATE order_delivery_change SET new_delivery_date = (" + today + " + 8)").update();
    var mismatch = run("check-orders");
    assertThat(mismatch.status()).isEqualTo(1);
    assertThat(mismatch.err()).contains("O000007 届け日の履歴と受注の届け日が合いません");

    owner.sql("UPDATE order_delivery_change SET new_delivery_date = (" + today + " + 6)").update();
    owner.sql("UPDATE order_delivery_change SET change_no = 2").update();
    assertThat(run("check-orders").err()).contains("O000007 届け日の履歴の通し番号か前の日が続いていません");
    assertThat(logText()).contains("\"event\":\"order.reconciliation-gap\"");
  }

  @Test
  @Tag("u7")
  @DisplayName("結束の記録と受注のずれを 4 種類数える。確認用の番号は数えず、何も変えない（U7）")
  void checksBundlingRecords() {
    run("migrate");
    var owner = database.asOwner();
    Fixtures.item(owner, "BA001", 5);
    Fixtures.product(owner, "PR1", "BA001");
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES ('00000000000000000000000000000001', '得意先', 'a@example.com', 'なし',"
                + " now())")
        .update();
    var today = "(now() AT TIME ZONE 'Asia/Tokyo')::date";
    owner
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at)
            VALUES ('O000007', '00000000000000000000000000000001', 'k7', 'PR1', '花束', 3000,
                %s + 1, %s, '届け先', '東京都', '0312345678', '贈り主', '', 'bundled', now())
            """
                .formatted(today, today))
        .update();
    owner.sql("INSERT INTO shop_order_material VALUES ('O000007', 'BA001', 2)").update();

    var missing = run("check-orders");
    assertThat(missing.status()).isEqualTo(1);
    assertThat(missing.err()).contains("O000007 結束済みなのに、入荷分の記録がありません");

    owner
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,"
                + " remaining_quantity, origin, purchase_number) VALUES ('L1', 'BA001',"
                + " '2026-04-01', '2999-01-01', 5, 3, 'initial', NULL)")
        .update();
    var lot = "L1";
    owner
        .sql(
            "INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before,"
                + " quantity_after, business_date, order_number, recorded_at)"
                + " VALUES ('sc1', :lot, 'bundled', -1, 5, 4, "
                + today
                + ", 'O000007', now())")
        .param("lot", lot)
        .update();
    assertThat(run("check-orders").err()).contains("O000007 結束の記録の本数が、受注の材料の本数と合いません");

    owner.sql("UPDATE stock_change SET quantity = -2, quantity_after = 3").update();
    assertThat(run("check-orders").out()).contains("ずれはありません。");

    owner.sql("UPDATE shop_order SET status = 'accepted'").update();
    owner
        .sql("INSERT INTO planned_use VALUES ('T1', 'O000007', 'BA001', " + today + ", 2)")
        .update();
    assertThat(run("check-orders").err()).contains("O000007 結束済みでないのに、結束の記録があります");

    owner
        .sql("UPDATE shop_order SET status = 'could-not-ship', could_not_ship_on = " + today)
        .update();
    owner.sql("DELETE FROM stock_change").update();
    assertThat(run("check-orders").err()).contains("O000007 結束済みか出荷できずなのに、使用予定が残っています");

    // 確認用の番号 (CHECK-) の使用予定は、受注がないので数えない。
    owner
        .sql("INSERT INTO planned_use VALUES ('T20', 'CHECK-1', 'BA001', " + today + ", 1)")
        .update();
    assertThat(run("check-orders").err()).doesNotContain("CHECK-1");

    // 索引を落としても、同じ結果 (遅くなるだけ) を返す。
    owner.sql("DROP INDEX IF EXISTS shop_order_could_not_ship_idx").update();
    owner.sql("DROP INDEX IF EXISTS stock_change_order_idx").update();
    var withoutIndexes = run("check-orders");
    assertThat(withoutIndexes.status()).isEqualTo(1);
    assertThat(withoutIndexes.err())
        .contains("O000007 結束済みか出荷できずなのに、使用予定が残っています")
        .doesNotContain("CHECK-1");
  }

  @Test
  @Tag("u7")
  @DisplayName("受注の確認の実行中に、アプリの利用者の接続は 3 本以内（NFR7.37）")
  void checkOrdersUsesFewConnections() throws InterruptedException {
    run("migrate");
    var owner = database.asOwner();
    Fixtures.item(owner, "BA001", 5);
    var user = database.app().username();
    var highest = new java.util.concurrent.atomic.AtomicInteger();
    var running = new java.util.concurrent.atomic.AtomicBoolean(true);
    var sampler =
        Thread.ofPlatform()
            .start(() -> {
              while (running.get()) {
                var open =
                    owner
                        .sql(
                            "SELECT count(*) FROM pg_stat_activity"
                                + " WHERE datname = current_database() AND usename = :user")
                        .param("user", user)
                        .query(Integer.class)
                        .single();
                highest.accumulateAndGet(open, Math::max);
              }
            });
    try {
      var outcome = run("check-orders");
      assertThat(outcome.status()).isZero();
    } finally {
      running.set(false);
      sampler.join();
    }
    assertThat(highest.get()).as("確認の実行中の、アプリの利用者の接続の最大").isBetween(1, 3);
  }

  @Test
  @DisplayName("もとの資料の表と合わない条件は、知らせてから入れる。入れられないときは理由を示す")
  void explainsCheckData() {
    run("migrate");
    Fixtures.item(database.asOwner(), "KA001", 5);

    var added = run("check-data", "add", "KA001", "--from", "2026-04-01");
    assertThat(added.status()).isZero();
    assertThat(added.out())
        .containsSubsequence(
            "品質維持可能日数が 3日ではなく 5日のため、もとの資料の表とは一致しません。",
            "基準の日が今日ではないため、もとの資料の表とは一致しません。",
            "確認用のデータを入れました");

    assertThat(run("check-data", "add", "XX").err()).contains("単品が見つかりません。");
    assertThat(run("check-data", "add", "KA001", "--from", "2999-01-01").err())
        .contains("今日以前の日付を指定してください。");
    assertThat(run("check-data", "add", "KA001", "--from", "4/1").err())
        .contains("日付は 2026-04-01 の形で指定してください。");
    database
        .asOwner()
        .sql("UPDATE planned_use SET order_number = 'J-1' WHERE quantity = 50")
        .update();
    var real = run("check-data", "add", "KA001");
    assertThat(real.status()).isNotZero();
    assertThat(real.err()).contains("この単品には本物のデータがあるため、入れませんでした。確認用の単品を登録して使ってください。");
  }

  @Test
  @DisplayName("ない命令と、足りない値には、使い方を示す")
  void showsUsage() {
    for (var arguments :
        List.of(
            new String[] {"create-admn"},
            new String[] {"create-admin", "sato"},
            new String[] {"check-data", "add"},
            new String[] {"check-data", "add", "BA001", "--form", "2026-04-01"})) {
      var outcome = run(arguments);
      assertThat(outcome.status()).isEqualTo(2);
      assertThat(outcome.err()).contains("使い方", "create-admin <担当者ID> <氏名>");
    }
  }

  @Test
  @DisplayName("起動の設定が足りなければ、足りない項目の名前だけを示して失敗する")
  void namesMissingSettings() {
    var out = new ByteArrayOutputStream();
    var err = new ByteArrayOutputStream();
    var settings = List.of("bouquet.database.url=", "bouquet.log-directory=" + logs);

    var status =
        new CommandLine(BouquetApplication.class, settings, print(out), print(err))
            .run("reset-admin-password", "sato");

    assertThat(status).isEqualTo(1);
    assertThat(text(err)).isEqualTo("起動の設定が足りません: DB_URL、DB_APP_PASSWORD\n");
  }

  @Test
  @DisplayName("表がまだなければ、直し方を示して失敗する")
  void explainsMissingTables() {
    var outcome = run("create-admin", "sato", "佐藤");

    assertThat(outcome.status()).isEqualTo(1);
    assertThat(outcome.err()).contains("./bouquet setup").doesNotContain("Exception");
  }

  private Outcome run(String... arguments) {
    var out = new ByteArrayOutputStream();
    var err = new ByteArrayOutputStream();
    var settings =
        new ArrayList<>(
            List.of(
                "bouquet.database.url=" + database.url(),
                "bouquet.database.app-password=" + database.app().password(),
                "bouquet.log-directory=" + logs));
    settings.add("bouquet.database.owner-password=" + database.owner().password());
    settings.add("bouquet.database.backup-password=" + TestDatabase.BACKUP_PASSWORD);
    var status =
        new CommandLine(BouquetApplication.class, settings, print(out), print(err)).run(arguments);
    return new Outcome(status, text(out), text(err));
  }

  private static PrintStream print(ByteArrayOutputStream target) {
    return new PrintStream(target, true, StandardCharsets.UTF_8);
  }

  private static String text(ByteArrayOutputStream source) {
    return source.toString(StandardCharsets.UTF_8);
  }

  private static String passwordIn(Outcome outcome) {
    var found = PASSWORD.matcher(outcome.out());
    assertThat(found.find()).as(outcome.err()).isTrue();
    var password = found.group(1);
    assertThat(found.find()).isFalse();
    return password;
  }

  private String logText() throws IOException {
    var text = new StringBuilder();
    try (var files = Files.list(logs)) {
      for (var file : files.toList()) {
        text.append(Files.readString(file));
      }
    }
    return text.toString();
  }

  private int tables() {
    return database
        .asOwner()
        .sql("SELECT count(*) FROM pg_tables WHERE schemaname = 'public'")
        .query(Integer.class)
        .single();
  }

  private int count(String table) {
    return database.asOwner().sql("SELECT count(*) FROM " + table).query(Integer.class).single();
  }
}
