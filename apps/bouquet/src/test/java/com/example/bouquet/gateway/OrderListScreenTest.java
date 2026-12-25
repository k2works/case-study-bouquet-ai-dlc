package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.shared.JapanClock;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("u1")
@DisplayName("S2 受注一覧の受け付け")
class OrderListScreenTest extends EntryTestApp {

  private static final String ORDERS = "/staff/orders";
  private static final Pattern ROW = Pattern.compile("(?s)data-testid=\"order-row\">(.*?)</tr>");
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPANESE);
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("M/d HH:mm");

  @Autowired JapanClock clock;

  private EntryClient client;
  private OffsetDateTime now;
  private LocalDate today;

  @BeforeEach
  void logIn(TestInfo test) {
    String name = "orders-" + test.getTestMethod().orElseThrow().getName();
    client = newClient();
    client.login(name, registerStaff(name));
    now = clock.now();
    today = now.toLocalDate();
  }

  @Test
  @DisplayName("注文した受注が、受注番号、受注日時、花束、出荷日、届け日、届け先とともに一覧に載る（BR5.1、AC3.1.1）")
  void showsPlacedOrder() {
    String orderNumber = placeOrder(registerBouquet("一覧の花束", "3"), today.plusDays(2), now);

    String page = client.get(ORDERS).body();

    assertThat(EntryClient.texts(ROW, page))
        .contains(
            String.join(
                " ",
                orderNumber,
                TIME.format(now),
                "一覧の花束",
                DATE.format(today.plusDays(2)),
                DATE.format(today.plusDays(3)),
                "見本 一郎"));
    assertThat(page).doesNotContain("000-0000-0000", "見本 花子", "架空県", "今日以降の受注はありません");
  }

  @Test
  @DisplayName("出荷日の近い順に並べ、今日出荷する受注は入れ、昨日までに出荷した受注は入れない。件数は、並んだ行の数と同じになる（AC3.1.2、AC3.1.4）")
  void ordersByShippingDate() {
    String bouquetId = registerBouquet("並び順の花束", "1");
    OffsetDateTime earlier = now.minusDays(4);
    String later = placeOrder(bouquetId, today.plusDays(3), now);
    String sooner = placeOrder(bouquetId, today.plusDays(1), earlier);
    String shipsToday = placeOrder(bouquetId, today, earlier);
    String shipped = placeOrder(bouquetId, today.minusDays(1), earlier);

    String page = client.get(ORDERS).body();

    assertThat(page).doesNotContain(shipped);
    assertThat(page.indexOf(shipsToday)).isPositive().isLessThan(page.indexOf(sooner));
    assertThat(page.indexOf(sooner)).isLessThan(page.indexOf(later));
    Matcher count = Pattern.compile("今日以降に出荷する受注：([0-9]+) 件").matcher(page);
    assertThat(count.find()).isTrue();
    assertThat(EntryClient.texts(ROW, page)).hasSize(Integer.parseInt(count.group(1)));
  }

  @Test
  @DisplayName("花束の名前に書式の記号があっても、文字のまま示す（NFR7.2）")
  void showsMarkupAsText() {
    placeOrder(registerBouquet("<b>太字</b>の花束", "1"), today.plusDays(2), now);

    assertThat(client.get(ORDERS).body())
        .contains("&lt;b&gt;太字&lt;/b&gt;の花束")
        .doesNotContain("<b>太字</b>");
  }

  @Test
  @DisplayName("ログインしていなければ、受注を見せずにログインの画面へ移す（NFR6）")
  void requiresLogin() {
    HttpResponse<String> response = newClient().get(ORDERS);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).startsWith("/staff/login");
  }

  @Test
  @Tag("u5")
  @DisplayName("保存先から読めなければ、0 件とは示さず、受注を読み込めなかったことと番号を示す（NFR11、BR32.1）")
  void doesNotPretendToBeEmpty() {
    HttpResponse<String> response = whileMissing("orders", () -> client.get(ORDERS));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("受注を読み込めませんでした。もう一度お試しください")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}")
        .doesNotContain("今日以降の受注はありません", "0 件");
    assertThat(log()).contains("op=listOrders kind=fault");
  }
}
