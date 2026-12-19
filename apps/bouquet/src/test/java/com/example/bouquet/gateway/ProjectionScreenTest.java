package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.shared.JapanClock;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("u1")
@DisplayName("S3 在庫推移の受け付け")
class ProjectionScreenTest extends EntryTestApp {

  private static final String PROJECTION = "/staff/projection";
  private static final Pattern ROW =
      Pattern.compile("(?s)data-testid=\"projection-row\">(.*?)</tr>");
  private static final Pattern HEADING =
      Pattern.compile("(?s)data-testid=\"projection-date\"[^>]*>(.*?)</th>");
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPANESE);
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("M/d HH:mm");

  @Autowired Inventory inventory;
  @Autowired JapanClock clock;

  private EntryClient client;
  private OffsetDateTime now;
  private LocalDate today;
  private String name;
  private String bouquetId;
  private String materialId;

  @BeforeEach
  void logIn(TestInfo test) {
    name = "projection-" + test.getTestMethod().orElseThrow().getName();
    client = newClient();
    client.login(name, registerStaff(name));
    now = clock.now();
    today = now.toLocalDate();
    bouquetId = registerBouquet(name, "5");
    materialId = catalog.getBouquet(bouquetId).orElseThrow().recipe().getFirst().materialId();
  }

  @Test
  @DisplayName("注文が入ると、出荷日からあとの見込みが、必要な本数だけ減る。7 日間を飛ばさずに示し、最後の入力も示す（BR7.1、BR7.4）")
  void reflectsOrders() {
    enterStock("30");
    assertThat(row()).isEqualTo(expected("30 30 30 30 30 30 30"));

    placeOrder(bouquetId, today.plusDays(2), now);

    assertThat(row()).isEqualTo(expected("30 30 25 25 25 25 25"));
    String page = client.get(PROJECTION).body();
    assertThat(EntryClient.texts(HEADING, page))
        .containsExactlyElementsOf(
            today
                .datesUntil(today.plusDays(7))
                .map(date -> DATE.format(date) + (date.equals(today) ? " 今日" : ""))
                .toList());
    assertThat(page)
        .contains("1 日の終わりの見込み（本）", "廃棄と入荷予定は、まだ計算していません", "aria-current=\"page\"")
        .doesNotContain("30 日");
  }

  @Test
  @DisplayName("足りなくなる日は、色だけでなく「不足」と本数の文字で示し、次の日に持ち越す（BR7.1、NFR9）")
  void showsShortage() {
    enterStock("7");
    placeOrder(bouquetId, today.plusDays(1), now.minusDays(2));
    placeOrder(bouquetId, today.plusDays(2), now);
    placeOrder(bouquetId, today.plusDays(3), now);

    assertThat(row()).isEqualTo(expected("7 2 不足 3 不足 8 不足 8 不足 8 不足 8"));
  }

  @Test
  @DisplayName("在庫が未入力なら、0 本とは示さず、未入力であることと出庫予定を示し、在庫の入力へ進める（BR7.2、AC4.4.4）")
  void showsNotEntered() {
    assertThat(row()).isEqualTo(name + "の花材 在庫が未入力 見込みは計算できません。出庫予定：なし 在庫を入力する なし");

    placeOrder(bouquetId, today.plusDays(1), now.minusDays(2));
    placeOrder(bouquetId, today.plusDays(1), now.minusDays(2));
    placeOrder(bouquetId, today.plusDays(3), now);

    assertThat(row())
        .isEqualTo(
            name
                + "の花材 在庫が未入力 見込みは計算できません。出庫予定："
                + SHORT_DATE.format(today.plusDays(1))
                + " に 10 本、"
                + SHORT_DATE.format(today.plusDays(3))
                + " に 5 本 在庫を入力する なし");
    assertThat(client.get(PROJECTION).body()).contains("/staff/stock?materialId=" + materialId);
  }

  @Test
  @DisplayName("0 本と入力した花材は、未入力とは示さず、0 本と示す（BR6.4）")
  void showsZeroStock() {
    assertThat(inventory.replaceStock(materialId, List.of(), 0, now))
        .isInstanceOf(StockSaveResult.Saved.class);

    assertThat(row()).isEqualTo(expected("0 0 0 0 0 0 0"));
  }

  @Test
  @DisplayName("ログインしていなければ、在庫推移を見せずにログインの画面へ移す（NFR6）")
  void requiresLogin() {
    HttpResponse<String> response = newClient().get(PROJECTION);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).startsWith("/staff/login");
  }

  @Test
  @DisplayName("在庫や出庫予定を読めなければ、0 本とも未入力とも示さず、表示できなかったことと番号を示す（NFR11）")
  void doesNotPretendToBeZero() {
    for (String table : List.of("stock", "required_material")) {
      HttpResponse<String> response = whileMissing(table, () -> client.get(PROJECTION));

      assertThat(response.statusCode()).as(table).isEqualTo(500);
      assertThat(response.body())
          .contains("表示できませんでした")
          .containsPattern("問い合わせの番号：[0-9a-z]{8}")
          .doesNotContain("在庫が未入力", "見込み", "花材がまだありません");
    }
    assertThat(log()).contains("op=getProjection kind=fault");
  }

  private void enterStock(String quantity) {
    assertThat(
            inventory.replaceStock(
                materialId, List.of(new LotInput(today.minusDays(1).toString(), quantity)), 0, now))
        .isInstanceOf(StockSaveResult.Saved.class);
  }

  /** 入力してある花材の行の文字。 */
  private String expected(String figures) {
    return name + "の花材 " + figures + " " + TIME.format(now);
  }

  /** この試験の花材の行の文字。 */
  private String row() {
    return EntryClient.texts(ROW, client.get(PROJECTION).body()).stream()
        .filter(text -> text.startsWith(name + "の花材 "))
        .findFirst()
        .orElseThrow(() -> new AssertionError("花材の行がありません"));
  }
}
