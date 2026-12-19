package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.shared.JapanClock;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("u1")
@DisplayName("S4 現在の在庫の受け付け")
class StockScreenTest extends EntryTestApp {

  private static final String STOCK = "/staff/stock";
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");
  private static final OffsetDateTime EARLIER = OffsetDateTime.parse("2026-12-01T08:50:00+09:00");

  @Autowired Inventory inventory;
  @Autowired JapanClock clock;

  private EntryClient client;
  private LocalDate today;
  private String materialId;

  @BeforeEach
  void logIn(TestInfo test) {
    String name = "stock-" + test.getTestMethod().orElseThrow().getName();
    client = newClient();
    client.login(name, registerStaff(name));
    today = clock.now().toLocalDate();
    materialId = registerMaterial(name);
  }

  @Test
  @DisplayName("未入力の花材では、空の行を 1 つと、未入力であること、引く前の本数の案内を示す（AC4.1.2、BR6.6）")
  void showsNotEnteredStock() {
    String page = open();

    assertThat(page)
        .contains(
            "在庫をまだ入力していません",
            "今日の出荷の分を引く前の本数を入れてください",
            "保存すると、前の内容と入れ替わります。",
            "max=\"" + today + "\"",
            "name=\"version\" value=\"0\"")
        .doesNotContain("入荷予定", "最後の入力", "保存しました", "花材がまだありません");
    assertThat(lotRows(page)).isEqualTo(1);
  }

  @Test
  @DisplayName("保存すると S4 にとどまり、行と最後の入力を示す。記録には花材の番号を残す")
  void savesStock() {
    HttpResponse<String> response =
        save("0", today.toString(), "20", today.minusDays(1).toString(), "40");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).isEqualTo(STOCK + "?materialId=" + materialId + "&saved");
    String page = client.get(location(response)).body();
    assertThat(page)
        .contains("現在の在庫を保存しました", "今日の出荷の分を引く前の本数を入れてください", "name=\"version\" value=\"1\"")
        .containsPattern("最後の入力：" + SHORT_DATE.format(today) + " [0-9]{2}:[0-9]{2}")
        .doesNotContain("在庫をまだ入力していません");
    assertThat(page.indexOf("value=\"40\"")).isPositive().isLessThan(page.indexOf("value=\"20\""));
    assertThat(log()).contains("op=replaceStock kind=done material=" + materialId);
  }

  @Test
  @DisplayName("行をすべて除いて保存すると、0 本の記録になり、未入力とは示さない（BR6.4）")
  void savesWithoutRows() {
    HttpResponse<String> response = save("0");

    assertThat(response.statusCode()).isEqualTo(303);
    String page = client.get(location(response)).body();
    assertThat(page).contains("最後の入力：").doesNotContain("在庫をまだ入力していません");
    assertThat(lotRows(page)).isZero();
  }

  @Test
  @DisplayName("行の誤りを、行の番号と直し方でまとめて示し、入力を残して、何も変えない（BR6.2）")
  void showsRowErrors() {
    String sameDay = today.minusDays(1).toString();

    HttpResponse<String> response =
        save("0", "", "", today.plusDays(1).toString(), "-1", sameDay, "5", sameDay, "目印");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "6 か所を直してください",
            "1 行目：入荷日を選んでください",
            "1 行目：本数は 0 以上の整数で入力してください",
            "2 行目：在庫の入荷日は、今日までの日を選んでください",
            "2 行目：本数は 0 以上の整数で入力してください",
            "4 行目：" + SHORT_DATE.format(today.minusDays(1)) + " の行が 2 つあります。1 つにまとめてください",
            "4 行目：本数は 0 以上の整数で入力してください",
            "value=\"-1\"",
            "value=\"目印\"",
            "今日の出荷の分を引く前の本数を入れてください");
    assertThat(lotRows(response.body())).isEqualTo(4);
    assertThat(inventory.getStock(materialId)).isEmpty();
  }

  @Test
  @DisplayName("行が 1 つだけでも、区切りの記号が入った本数を 2 行に分けず、そのまま残す")
  void keepsCommaInSingleRow() {
    HttpResponse<String> response = save("0", today.toString(), "1,000");

    assertThat(response.body()).contains("1 行目：本数は 0 以上の整数で入力してください", "value=\"1,000\"");
    assertThat(lotRows(response.body())).isEqualTo(1);
  }

  @Test
  @DisplayName("ほかの人が先に直していたら、保存せずにそう示し、入力を残す（BR6.5）")
  void showsConflict() {
    inventory.replaceStock(materialId, List.of(new LotInput("2026-11-30", "8")), 0, EARLIER);

    HttpResponse<String> response = save("0", today.toString(), "99");

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body())
        .contains("ほかの人が先に直していました。保存していません", "value=\"99\"", "name=\"version\" value=\"0\"");
    assertThat(inventory.getStock(materialId).orElseThrow().lots())
        .containsExactly(new StockView.Lot(LocalDate.parse("2026-11-30"), 8));
  }

  @Test
  @DisplayName("版の番号が読めない文字でも、上書きしない")
  void refusesBrokenVersion() {
    inventory.replaceStock(materialId, List.of(new LotInput("2026-11-30", "8")), 0, EARLIER);

    assertThat(save("x", today.toString(), "99").statusCode()).isEqualTo(409);
    assertThat(inventory.getStock(materialId).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  @DisplayName("登録のない花材では、見つからないと示し、選び直せる")
  void explainsUnknownMaterial() {
    materialId = "unknown";
    HttpResponse<String> response = save("0", today.toString(), "1");

    for (String page : List.of(open(), response.body())) {
      assertThat(page)
          .contains("花材が見つかりません。選び直してください", "name=\"materialId\"")
          .doesNotContain("現在の在庫を保存する");
    }
    assertThat(response.statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("保存先が故障したら、前の在庫を残し、入力を残して、もう一度試すように示す（NFR11）")
  void keepsInputOnFault() {
    StockView before = savedEarlier();

    HttpResponse<String> response =
        whileRejecting13("lot", "quantity", () -> save("1", today.toString(), "13"));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("保存できませんでした。もう一度お試しください", "value=\"13\"")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    assertThat(inventory.getStock(materialId)).contains(before);
    assertThat(log()).contains("op=replaceStock kind=fault");
  }

  private StockView savedEarlier() {
    inventory.replaceStock(materialId, List.of(new LotInput("2026-11-30", "8")), 0, EARLIER);
    return inventory.getStock(materialId).orElseThrow();
  }

  private String open() {
    return client.get(STOCK + "?materialId=" + materialId).body();
  }

  /** 入荷日と本数を交互に並べて送る。 */
  private HttpResponse<String> save(String version, String... datesAndQuantities) {
    String[] fields = new String[4 + 2 * datesAndQuantities.length];
    fields[0] = "materialId";
    fields[1] = materialId;
    fields[2] = "version";
    fields[3] = version;
    for (int i = 0; i < datesAndQuantities.length; i++) {
      fields[4 + 2 * i] = i % 2 == 0 ? "arrivedOn" : "quantity";
      fields[5 + 2 * i] = datesAndQuantities[i];
    }
    return client.submit(STOCK, STOCK, fields);
  }

  /** 足すときのひな型を除いた、行の数。 */
  private static int lotRows(String page) {
    return page.split("id=\"arrivedOn-", -1).length - 1;
  }
}
