package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u7")
@DisplayName("結束と出荷が足す、今日の作業の知らせと件数（AC7.4.3、BR43.1、BR43.2、K10）")
class ShipmentNoticesTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.separateContainer();

  private static void order(
      org.springframework.jdbc.core.simple.JdbcClient owner,
      String number,
      String status,
      int shipOffset) {
    var today = "(now() AT TIME ZONE 'Asia/Tokyo')::date";
    owner
        .sql(
            "INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,"
                + " product_name, price, delivery_date, ship_date, recipient_name, recipient_address,"
                + " recipient_phone, sender_name, message, status, ordered_at, shipped_on)"
                + " VALUES (:n,"
                + " '00000000000000000000000000000001', :n, 'PR1', '花束', 3000, "
                + today
                + " + "
                + (shipOffset + 1)
                + ", "
                + today
                + " + "
                + shipOffset
                + ", '届け先', '東京都', '0312345678', '贈り主', '', :s, now(),"
                + " CASE WHEN :s = 'shipped' THEN "
                + today
                + " ELSE NULL END)")
        .param("n", number)
        .param("s", status)
        .update();
  }

  private TestApp start() {
    var app =
        TestApp.web(
            database.app(),
            new TestClock(java.time.Instant.now().toString()),
            "bouquet.log-directory=" + directory);
    var owner = database.asOwner();
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 5);
    Fixtures.product(owner, "PR1", "BA001");
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES ('00000000000000000000000000000001', '得意先', 'a@example.com', 'なし',"
                + " now())")
        .update();
    return app;
  }

  @Test
  @DisplayName("出荷日を過ぎて記録のない受注を「対応が必要」に、今日まだ終わっていない件数を「今日の予定」に出す")
  void showsNoticesAndCount() {
    try (var app = start()) {
      var owner = database.asOwner();
      order(owner, "O000001", "accepted", -2);
      order(owner, "O000002", "bundled", -1);
      order(owner, "O000003", "shipped", -1);
      order(owner, "O000004", "accepted", 0);
      order(owner, "O000005", "bundled", 0);
      order(owner, "O000006", "accepted", 3);

      var today = app.get(TodayWork.class).readAll();

      var section =
          today.sections().stream()
              .filter(s -> s.kind().equals(ShipmentNotices.KIND))
              .findFirst()
              .orElseThrow();
      assertThat(section.failed()).isFalse();
      assertThat(section.total()).isEqualTo(2);
      assertThat(section.order()).isEqualTo(50);
      assertThat(section.notices())
          .extracting(TodayWork.TodoNotice::title)
          .anyMatch(t -> t.contains("O000001"))
          .anyMatch(t -> t.contains("O000002"))
          .noneMatch(t -> t.contains("O000003"));
      assertThat(section.notices().getFirst().link().href()).startsWith("/orders/O0000");
      var count =
          today.counts().stream()
              .filter(c -> c.label().equals(ShipmentNotices.COUNT_LABEL))
              .findFirst()
              .orElseThrow();
      assertThat(count.value()).isEqualTo(2);
      assertThat(count.link().href()).isEqualTo("/bundling");
    }
  }

  @Test
  @DisplayName("読み取りが失敗しても、知らせと件数の両方だけが失敗になり、ほかは出る。todo.source-failed が 2 種類残る")
  void failureIsIsolated() throws IOException {
    try (var app = start()) {
      var owner = database.asOwner();
      order(owner, "O000001", "accepted", -2);
      owner.sql("ALTER TABLE shop_order RENAME TO shop_order_away").update();
      try {
        var today = app.get(TodayWork.class).readAll();
        assertThat(today.sections())
            .filteredOn(s -> s.kind().equals(ShipmentNotices.KIND))
            .singleElement()
            .satisfies(s -> assertThat(s.failed()).isTrue());
        assertThat(today.counts())
            .filteredOn(c -> c.label().equals(ShipmentNotices.COUNT_LABEL))
            .singleElement()
            .satisfies(c -> assertThat(c.value()).isNull());
        assertThat(today.sections()).filteredOn(s -> !s.failed()).isNotEmpty();
      } finally {
        owner.sql("ALTER TABLE shop_order_away RENAME TO shop_order").update();
      }
    }

    var failures = TestLog.read(directory).events("todo.source-failed");
    assertThat(failures)
        .anySatisfy(e -> assertThat(e.get("kind").asString()).isEqualTo("shipment-unrecorded"))
        .anySatisfy(
            e -> assertThat(e.get("kind").asString()).isEqualTo(ShipmentNotices.COUNT_LABEL));
  }
}
