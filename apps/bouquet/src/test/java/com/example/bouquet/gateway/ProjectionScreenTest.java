package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.ReceiptInput;
import com.example.bouquet.inventory.application.ReceiveArrivalResult;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.shared.JapanClock;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.util.HtmlUtils;

/** U6 で書き直した試験と足した試験には、印 u6 を付ける。 */
@Tag("u1")
@Tag("u3")
@DisplayName("S3 在庫推移の受け付け")
class ProjectionScreenTest extends EntryTestApp {

  private static final String PROJECTION = "/staff/projection";
  private static final Pattern ROW =
      Pattern.compile("(?s)data-testid=\"projection-row\">(.*?)</tr>");
  private static final Pattern HEADING =
      Pattern.compile("(?s)data-testid=\"projection-date\"[^>]*>(.*?)</th>");
  private static final Pattern DETAIL_HEADING =
      Pattern.compile("(?s)data-testid=\"projection-detail-heading\"[^>]*>(.*?)</h2>");
  private static final Pattern DETAIL_DAY =
      Pattern.compile("(?s)data-testid=\"projection-detail-day\">(.*?)</tr>");
  private static final Pattern DETAIL_LOT =
      Pattern.compile("(?s)data-testid=\"projection-detail-lot\">(.*?)</tr>");
  private static final Pattern DETAIL_EXPIRED =
      Pattern.compile("(?s)data-testid=\"projection-detail-expired\"[^>]*>(.*?)</p>");
  private static final Pattern MATERIAL_BUTTON =
      Pattern.compile(
          "(?s)<button [^>]*name=\"material\" value=\"([^\"]*)\"[^>]*aria-expanded=\"(true|false)\"[^>]*data-testid=\"projection-material\"[^>]*>(.*?)</button>");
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
    // 花材名と花束名は 50 文字まで（U3 の BR18.1、BR19.1）。花材名は「の花材」まで足すので、頭は短くする
    name = "p-" + test.getTestMethod().orElseThrow().getName();
    client = newClient();
    client.login(name, registerStaff(name));
    now = clock.now();
    today = now.toLocalDate();
    bouquetId = registerBouquet(name, "5");
    materialId = catalog.getBouquet(bouquetId).orElseThrow().recipe().getFirst().materialId();
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "注文が入ると、出荷日からあとの見込みが、必要な本数だけ減る。使える最後の日を過ぎた残りは、次の日に「廃棄」と本数で示す。7 日間を飛ばさずに示し、最後の入力も示す（BR14.1、BR17.1）")
  void reflectsOrders() {
    // 昨日に入荷した分は、品質維持日数 5 日で 4 日後まで使え、5 日後に廃棄になる
    enterStock("30");
    assertThat(row()).isEqualTo(expected("30 30 30 30 30 0 廃棄 30 0"));

    placeOrder(bouquetId, today.plusDays(2), now);

    assertThat(row()).isEqualTo(expected("30 30 25 25 25 0 廃棄 25 0"));
    String page = client.get(PROJECTION).body();
    assertThat(EntryClient.texts(HEADING, page))
        .containsExactlyElementsOf(
            today
                .datesUntil(today.plusDays(7))
                .map(date -> DATE.format(date) + (date.equals(today) ? " 今日" : ""))
                .toList());
    assertThat(page)
        .contains("1 日の終わりの見込み（本）", "aria-current=\"page\"")
        .doesNotContain("まだ計算していません");
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "不足、廃棄、期限切れ、入荷の確認待ち、入力が古い、在庫が未入力を文字と本数で示し、不足、廃棄、そのほかの順に並べる。発注の操作は置かない（BR16.1、BR17.1、BR17.4、AC4.4.1 から AC4.4.5）")
  void showsEveryMark() {
    Marked marked = markEveryKind();

    String page = client.get(PROJECTION).body();

    assertThat(rowsOf(page, marked))
        .containsExactly(
            marked.shortage() + " 1 不足 4 不足 4 不足 4 不足 4 不足 4 不足 4 " + TIME.format(now),
            marked.discard() + " 10 10 0 廃棄 10 0 0 0 0 " + TIME.format(now),
            marked.expired()
                + " 期限切れ 8 本 0 0 0 0 0 0 0 "
                + TIME.format(now.minusDays(2))
                + " 入力が古い",
            marked.unconfirmed()
                + " 入荷の確認待ち 15 本（"
                + SHORT_DATE.format(today.minusDays(1))
                + "） 0 0 0 0 0 0 0 "
                + TIME.format(now),
            marked.unentered()
                + " 在庫が未入力 見込みは計算できません。出庫予定："
                + SHORT_DATE.format(today.plusDays(2))
                + " に 5 本 在庫を入力する なし");
    assertThat(page).doesNotContain("発注");
  }

  @Test
  @Tag("u6")
  @DisplayName("入荷の確認待ちと「在庫を入力する」から、その花材を選んだ S4 へ進める（BR17.5）")
  void linksToStockScreen() {
    Marked marked = markEveryKind();

    String page = client.get(PROJECTION).body();

    assertThat(links("projection-unconfirmed", page))
        .contains(
            marked.unconfirmedId()
                + " 入荷の確認待ち 15 本（"
                + SHORT_DATE.format(today.minusDays(1))
                + "）");
    assertThat(links("projection-enter-stock", page)).contains(marked.unenteredId() + " 在庫を入力する");
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "期間は、初めは 7 日間で、30 日間を選ぶと今日から 30 日を示す。同じ日の本数は変わらない。選んだ期間は、部品と花材名の送り先に残る（BR16.4、BR17.3、AC4.4.6）")
  void switchesPeriod() {
    enterStock("30");

    String first = page("");
    assertThat(EntryClient.texts(HEADING, first)).hasSize(7);
    assertThat(checked(first, "projection-days-7")).isTrue();
    assertThat(checked(first, "projection-days-30")).isFalse();

    String month = page("?days=30");
    assertThat(EntryClient.texts(HEADING, month))
        .containsExactlyElementsOf(
            today
                .datesUntil(today.plusDays(30))
                .map(date -> DATE.format(date) + (date.equals(today) ? " 今日" : ""))
                .toList());
    assertThat(rowOf(month)).isEqualTo(expected("30 30 30 30 30 0 廃棄 30" + " 0".repeat(24)));
    assertThat(checked(month, "projection-days-30")).isTrue();
    assertThat(checked(month, "projection-days-7")).isFalse();
    assertThat(EntryClient.hiddenValues(month, "days")).containsOnly("30");

    assertThat(EntryClient.texts(HEADING, page("?days=7"))).hasSize(7);
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "「不足か廃棄のある花材だけ」を選ぶと、不足と廃棄の花材だけを残し、外れた未入力の花材の数を表の上に示す。絞り込まなければ、その知らせは出さない（BR16.2、BR16.3）")
  void filtersProblems() {
    Marked marked = markEveryKind();

    String filtered = page("?only=problems");

    assertThat(rowsOf(filtered, marked))
        .containsExactly(
            marked.shortage() + " 1 不足 4 不足 4 不足 4 不足 4 不足 4 不足 4 " + TIME.format(now),
            marked.discard() + " 10 10 0 廃棄 10 0 0 0 0 " + TIME.format(now));
    assertThat(checked(filtered, "projection-only")).isTrue();
    assertThat(EntryClient.hiddenValues(filtered, "only")).containsOnly("problems");
    assertThat(filtered).containsPattern("ほかに、在庫が未入力で出庫予定のある花材が [1-9][0-9]* 種類あります");
    assertThat(filtered)
        .containsPattern("data-testid=\"projection-count\"[^>]*>[1-9][0-9]* 種類を示しています<");

    String all = page("");
    assertThat(checked(all, "projection-only")).isFalse();
    assertThat(all).doesNotContain("ほかに、在庫が未入力で出庫予定のある花材が");
    assertThat(EntryClient.hiddenValues(all, "only")).isEmpty();
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "花材を選ぶと、表の下に、日ごとの廃棄予定、入荷予定、出庫予定、見込みを 0 も含めて示し、入荷分ごとの入荷日、種類、本数、使える最後の日を示す。開いた花材のボタンは、押すと閉じる（BR17.2、AC4.6.1、AC4.6.3）")
  void showsBreakdown() {
    enterStock("30");
    assertThat(
            inventory.replaceArrivalPlan(
                materialId,
                List.of(new ArrivalInput("", today.plusDays(2).toString(), "20")),
                0,
                now))
        .isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    placeOrder(bouquetId, today.plusDays(2), now);

    String page = page("?material=" + materialId);

    assertThat(EntryClient.texts(DETAIL_HEADING, page)).containsExactly(name + "の花材の内訳");
    assertThat(EntryClient.texts(DETAIL_DAY, page))
        .containsExactly(
            day(0, "0 0 0 30"),
            day(1, "0 0 0 30"),
            day(2, "0 20 5 45"),
            day(3, "0 0 0 45"),
            day(4, "0 0 0 45"),
            day(5, "25 0 0 20"),
            day(6, "0 0 0 20"));
    assertThat(EntryClient.texts(DETAIL_LOT, page))
        .containsExactly(
            lot(today.minusDays(1), "現在の在庫 30 本", today.plusDays(4)),
            lot(today.plusDays(2), "入荷予定 20 本", today.plusDays(7)));
    assertThat(page).contains("今日の朝の時点で残っているはずの本数です");
    assertThat(materialButtons(page)).contains(" true " + name + "の花材");
    assertThat(materialButtons(page)).noneMatch(button -> button.startsWith(materialId + " true"));

    String closed = page("");
    assertThat(EntryClient.texts(DETAIL_HEADING, closed)).isEmpty();
    assertThat(materialButtons(closed)).contains(materialId + " false " + name + "の花材");
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "内訳では、今日廃棄になる分に「今日廃棄」と付け、期限切れを示す。在庫が未入力の花材は、出庫予定だけを本数で示し、ほかは「計算できません」とし、在庫の入力へ進める（BR15.1、BR15.6、BR17.2）")
  void showsBreakdownMarks() {
    // 2 日前に数えた在庫。6 日前に入荷した分は昨日まで使え、今日廃棄になる
    assertThat(
            inventory.replaceStock(
                materialId,
                List.of(
                    new LotInput(today.minusDays(6).toString(), "8"),
                    new LotInput(today.minusDays(8).toString(), "3")),
                0,
                now.minusDays(2)))
        .isInstanceOf(StockSaveResult.Saved.class);

    String page = page("?material=" + materialId);

    assertThat(EntryClient.texts(DETAIL_LOT, page))
        .containsExactly(lot(today.minusDays(6), "現在の在庫 8 本", today.minusDays(1)) + " 今日廃棄");
    assertThat(EntryClient.texts(DETAIL_DAY, page).getFirst()).isEqualTo(day(0, "8 0 0 0"));
    assertThat(EntryClient.texts(DETAIL_EXPIRED, page)).containsExactly("期限切れ 3 本");

    String unenteredBouquet = registerBouquet(name + "-未入力", "5");
    String unentered = materialOf(unenteredBouquet);
    // 明日に出荷する注文は、昨日のうちに受け付けたことにする
    placeOrder(unenteredBouquet, today.plusDays(1), now.minusDays(1));
    String notEntered = page("?material=" + unentered);
    assertThat(EntryClient.texts(DETAIL_DAY, notEntered))
        .startsWith(day(0, "計算できません 計算できません 0 計算できません"), day(1, "計算できません 計算できません 5 計算できません"));
    assertThat(EntryClient.texts(DETAIL_LOT, notEntered)).isEmpty();
    assertThat(notEntered)
        .containsPattern(
            "(?s)data-testid=\"projection-detail\".*href=\"/staff/stock\\?materialId="
                + unentered
                + "\"");
  }

  @Test
  @Tag("u6")
  @DisplayName("期間、絞り込み、選んだ花材の組み合わせは、部品と見えない欄に残る。絞り込みで外れた花材を選んでいても、内訳は閉じる（BR17.2、BR17.3）")
  void keepsChoices() {
    enterStock("30");

    String page = page("?days=30&only=problems&material=" + materialId);

    assertThat(checked(page, "projection-days-30")).isTrue();
    assertThat(checked(page, "projection-only")).isTrue();
    assertThat(EntryClient.hiddenValues(page, "days")).containsOnly("30");
    assertThat(EntryClient.hiddenValues(page, "only")).containsOnly("problems");
    assertThat(EntryClient.hiddenValues(page, "material")).containsExactly(materialId);
    assertThat(page)
        .containsPattern(
            "name=\"material\" value=\"" + materialId + "\" form=\"projection-choice\"");
    assertThat(EntryClient.texts(DETAIL_HEADING, page)).containsExactly(name + "の花材の内訳");
    assertThat(EntryClient.texts(DETAIL_DAY, page)).hasSize(30);

    String other = materialOf(registerBouquet(name + "-問題なし", "5"));
    assertThat(inventory.replaceStock(other, List.of(), 0, now))
        .isInstanceOf(StockSaveResult.Saved.class);
    String filtered = page("?only=problems&material=" + other);
    assertThat(EntryClient.texts(DETAIL_HEADING, filtered)).isEmpty();
    assertThat(EntryClient.hiddenValues(filtered, "material")).isEmpty();
    assertThat(EntryClient.texts(DETAIL_HEADING, page("?material=" + other)))
        .containsExactly(name + "-問題なしの花材の内訳");
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "決めた値でない期間、絞り込み、花材や、同じ名前の 2 回の指定、長い文字では、7 日間、絞り込みなし、内訳なしで示し、届いた文字を画面に写さない（SD13、SD14、NFR7.11、NFR7.12）")
  void ignoresWrongChoices() {
    enterStock("30");
    String mark = "mejirushi";
    List<String> queries =
        List.of(
            "?days=07" + "&only=" + mark,
            "?days=7.0&material=" + mark,
            "?days=31",
            "?days=0",
            "?days=-7",
            "?days=-30",
            "?days=99999999999999999999",
            "?days=",
            "?only=",
            "?days=" + mark,
            "?days=7&days=30",
            "?days=30&days=30",
            "?only=problems&only=problems",
            "?only=PROBLEMS",
            "?material=" + materialId + "&material=" + materialId,
            "?material=%3Cscript%3E" + mark + "%3C%2Fscript%3E",
            "?material=" + mark.repeat(200),
            "?" + mark + "=1");

    for (String query : queries) {
      HttpResponse<String> response = client.get(PROJECTION + query);

      assertThat(response.statusCode()).as(query).isEqualTo(200);
      String page = response.body();
      assertThat(EntryClient.texts(HEADING, page)).as(query).hasSize(7);
      assertThat(checked(page, "projection-days-7")).as(query).isTrue();
      assertThat(checked(page, "projection-only")).as(query).isFalse();
      assertThat(EntryClient.texts(DETAIL_HEADING, page)).as(query).isEmpty();
      assertThat(page).as(query).doesNotContain(mark, "<script>", "PROBLEMS");
    }
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "「12/21、20 本」の入荷予定を保存すると、在庫推移の 12/21 の入荷予定が 20 本になり、在庫の入力日は変わらない。15 本に直すと 15 本に、消すと 0 本になる（AC4.2.1、AC4.2.2）")
  void reflectsChangedArrivalPlan() {
    // 在庫は昨日に入力した
    saveStock(materialId, now.minusDays(1), new LotInput(today.minusDays(2).toString(), "30"));
    ArrivalPlanView plan =
        saveArrivals(0, new ArrivalInput("", today.plusDays(2).toString(), "20"));
    String arrivalId = plan.arrivals().getFirst().arrivalId();
    // 内訳の日ごとの行は、廃棄予定、入荷予定、出庫予定、見込みの順
    assertThat(detailDays().get(2)).isEqualTo(day(2, "0 20 0 50"));
    assertThat(row()).endsWith(" " + TIME.format(now.minusDays(1)) + " 入力が古い");

    plan =
        saveArrivals(
            plan.version(), new ArrivalInput(arrivalId, today.plusDays(2).toString(), "15"));
    assertThat(detailDays().get(2)).isEqualTo(day(2, "0 15 0 45"));

    saveArrivals(plan.version());
    assertThat(detailDays().get(2)).isEqualTo(day(2, "0 0 0 30"));
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "在庫の入力日が今日で、2 日前入荷の 30 本、今日の予定 20 本、出庫予定 10 本のとき、「入荷した」で「まだ数えていない」を選ぶと、今日の見込みが 40 本になる（AC4.3.2）")
  void receivesNotCountedArrival() {
    prepareCountedToday();

    assertThat(receive(today, "20", "no")).isInstanceOf(ReceiveArrivalResult.Received.class);

    String page = page("?material=" + materialId);
    assertThat(rowOf(page)).startsWith(name + "の花材 40 ");
    assertThat(EntryClient.texts(DETAIL_DAY, page).getFirst()).isEqualTo(day(0, "0 0 10 40"));
    assertThat(EntryClient.texts(DETAIL_LOT, page))
        .containsExactly(
            lot(today.minusDays(2), "現在の在庫 30 本", today.plusDays(3)),
            lot(today, "現在の在庫 20 本", today.plusDays(5)));
  }

  @Test
  @Tag("u6")
  @DisplayName("同じ状態で「入荷した」で「もう数えた」を選ぶと、予定だけが消え、今日の見込みが 20 本になる（AC4.3.3）")
  void receivesAlreadyCountedArrival() {
    prepareCountedToday();

    assertThat(receive(today, "20", "yes")).isInstanceOf(ReceiveArrivalResult.Received.class);

    assertThat(inventory.getArrivalPlan(materialId).arrivals()).isEmpty();
    String page = page("?material=" + materialId);
    assertThat(rowOf(page)).startsWith(name + "の花材 20 ");
    assertThat(EntryClient.texts(DETAIL_DAY, page).getFirst()).isEqualTo(day(0, "0 0 10 20"));
    assertThat(EntryClient.texts(DETAIL_LOT, page))
        .containsExactly(lot(today.minusDays(2), "現在の在庫 30 本", today.plusDays(3)));
  }

  @Test
  @Tag("u6")
  @DisplayName("計算の例 3 の状態で開くと、見込みが例の表と同じになり、入力日より前に出荷した 6 本は引かれず、最後に入力した日時と「入力が古い」が示される（AC4.4.3）")
  void showsExample3() {
    prepareExample3();

    // 例 3 の表の 12/20 から：見込み 30、25、12/22 は廃棄 25 で 0。そのあとは 0
    assertThat(row())
        .isEqualTo(
            name
                + "の花材 入荷の確認待ち 15 本（"
                + SHORT_DATE.format(today.minusDays(1))
                + "） 30 25 0 廃棄 25 0 0 0 0 "
                + TIME.format(now.minusDays(2))
                + " 入力が古い");
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "計算の例 3 の状態で、入荷日を 12/19 から 12/20 に直して「入荷した」を押すと、12/20 の見込みが 45 本になり、内訳にその 15 本が「12/25 まで」と示される（AC4.3.6）")
  void receivesUnconfirmedArrivalOnAnotherDay() {
    prepareExample3();

    assertThat(receive(today, "15", "")).isInstanceOf(ReceiveArrivalResult.Received.class);

    String page = page("?material=" + materialId);
    assertThat(rowOf(page)).startsWith(name + "の花材 45 ").doesNotContain("入荷の確認待ち");
    assertThat(EntryClient.texts(DETAIL_DAY, page).getFirst()).isEqualTo(day(0, "0 0 0 45"));
    assertThat(EntryClient.texts(DETAIL_LOT, page))
        .contains(lot(today, "現在の在庫 15 本", today.plusDays(5)));
  }

  /** AC4.3.2 と AC4.3.3 の状態。今日を 12/19 として、在庫の入力日は今日、12/17 入荷の 30 本、今日の入荷予定 20 本、今日の出庫予定 10 本。 */
  private void prepareCountedToday() {
    saveStock(materialId, now, new LotInput(today.minusDays(2).toString(), "30"));
    saveArrivals(0, new ArrivalInput("", today.toString(), "20"));
    // 今日に出荷する注文は、2 日前に受け付けたことにする。1 件で 5 本
    placeOrder(bouquetId, today, now.minusDays(2));
    placeOrder(bouquetId, today, now.minusDays(2));
  }

  /**
   * 計算の例 3 の状態。今日を 12/20 として、在庫の入力日は 12/18、12/16 入荷の 40 本、12/19 の入荷予定 15 本、出荷日 12/17 の受注 6
   * 本と、12/18、12/19、12/21 の受注 5 本ずつ。
   */
  private void prepareExample3() {
    saveStock(materialId, now.minusDays(2), new LotInput(today.minusDays(4).toString(), "40"));
    // 日を過ぎた予定は今は保存できないので、在庫の入力日に保存したことにする
    assertThat(
            inventory.replaceArrivalPlan(
                materialId,
                List.of(new ArrivalInput("", today.minusDays(1).toString(), "15")),
                0,
                now.minusDays(2)))
        .isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    placeOrder(bouquetOf(materialId, "6"), today.minusDays(3), now.minusDays(5));
    placeOrder(bouquetId, today.minusDays(2), now.minusDays(4));
    placeOrder(bouquetId, today.minusDays(1), now.minusDays(3));
    placeOrder(bouquetId, today.plusDays(1), now.minusDays(1));
  }

  /** この試験の花材を、決めた本数だけ使う花束を足し、その番号を返す。 */
  private String bouquetOf(String material, String quantity) {
    CatalogSaveResult<BouquetView> result =
        catalog.registerBouquet(
            new BouquetInput(
                name + "-" + quantity + " 本",
                "5500",
                List.of(new BouquetInput.Line(material, quantity)),
                true));
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<BouquetView>) result).item().bouquetId();
  }

  /** この試験の花材の入荷予定を入れ替え、保存したあとの予定を返す。 */
  private ArrivalPlanView saveArrivals(int version, ArrivalInput... rows) {
    ArrivalPlanSaveResult result =
        inventory.replaceArrivalPlan(materialId, List.of(rows), version, now);
    assertThat(result).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    return ((ArrivalPlanSaveResult.Saved) result).plan();
  }

  /** この試験の花材の、ただ 1 つの予定を、届いたものとして移す。 */
  private ReceiveArrivalResult receive(
      LocalDate arrivedOn, String quantity, String alreadyCounted) {
    StockView stock = inventory.getStock(materialId).orElseThrow();
    ArrivalPlanView plan = inventory.getArrivalPlan(materialId);
    return inventory.receiveArrival(
        new ReceiptInput(
            materialId,
            plan.arrivals().getFirst().arrivalId(),
            arrivedOn.toString(),
            quantity,
            alreadyCounted,
            stock.version(),
            plan.version()),
        now);
  }

  /** この試験の花材の内訳の、日ごとの行。 */
  private List<String> detailDays() {
    return EntryClient.texts(DETAIL_DAY, page("?material=" + materialId));
  }

  @Test
  @Tag("u6")
  @DisplayName("花材の名前は、内訳の見出しでも、ボタンでも、文字として示す（NFR7.12）")
  void showsNameAsText() {
    String odd = materialOf(registerBouquet(name + "<b>太字</b>&amp;", "5"));

    String page = page("?material=" + odd);

    assertThat(page)
        .doesNotContain("<b>太字</b>")
        .contains(name + "&lt;b&gt;太字&lt;/b&gt;&amp;amp;の花材の内訳");
  }

  @Test
  @Tag("u6")
  @DisplayName("ログインしていなければ、選び方を付けて開いても、何も見せずにログインの画面へ移す（NFR7.10）")
  void requiresLoginWithChoices() {
    enterStock("30");

    HttpResponse<String> response =
        newClient().get(PROJECTION + "?days=30&only=problems&material=" + materialId);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).startsWith("/staff/login");
    assertThat(response.body()).doesNotContain(name, "内訳", "見込み");
  }

  /** 内訳の日ごとの行の文字。 */
  private String day(int offset, String figures) {
    return DATE.format(today.plusDays(offset)) + " " + figures;
  }

  /** 内訳の入荷分ごとの行の文字。 */
  private static String lot(LocalDate arrivedOn, String kindAndQuantity, LocalDate lastUsable) {
    return SHORT_DATE.format(arrivedOn)
        + " "
        + kindAndQuantity
        + " "
        + SHORT_DATE.format(lastUsable)
        + " まで";
  }

  /** 部品が選ばれているか。 */
  private static boolean checked(String page, String testId) {
    return Pattern.compile("<input [^>]*data-testid=\"" + testId + "\"[^>]*>")
        .matcher(page)
        .results()
        .map(found -> found.group())
        .reduce((first, second) -> {
          throw new AssertionError(testId + " が 2 つあります");
        })
        .orElseThrow(() -> new AssertionError(testId + " がありません"))
        .contains(" checked");
  }

  /** 花材名のボタンの、送る番号、開いているか、文字。 */
  private static List<String> materialButtons(String page) {
    return MATERIAL_BUTTON
        .matcher(page)
        .results()
        .map(found ->
            found.group(1)
                + " "
                + found.group(2)
                + " "
                + HtmlUtils.htmlUnescape(found.group(3).replaceAll("<[^>]+>", " ")).strip())
        .toList();
  }

  /** 開いた画面のうち、この試験の花材の行の文字。 */
  private String rowOf(String page) {
    return EntryClient.texts(ROW, page).stream()
        .filter(text -> text.startsWith(name + "の花材 "))
        .findFirst()
        .orElseThrow(() -> new AssertionError("花材の行がありません"));
  }

  private String page(String query) {
    HttpResponse<String> response = client.get(PROJECTION + query);
    assertThat(response.statusCode()).as(query).isEqualTo(200);
    return response.body();
  }

  /** S4 へ進むリンクの、花材の番号と文字。 */
  private static List<String> links(String testId, String page) {
    Pattern link =
        Pattern.compile(
            "(?s)<a [^>]*href=\"/staff/stock\\?materialId=([^\"]+)\"[^>]*data-testid=\""
                + testId
                + "\"[^>]*>(.*?)</a>");
    return link.matcher(page)
        .results()
        .map(found ->
            found.group(1)
                + " "
                + found.group(2).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip())
        .toList();
  }

  @Test
  @Tag("u6")
  @DisplayName(
      "花材、在庫、入荷予定、出庫予定のどれを読めなくても、本数を示さず、番号と、それに結び付く記録を 1 行残す。ふつうに開いただけでは記録しない（NFR11.10、NFR11.11）")
  void showsNoFigureWhenAnyReadFails() {
    enterStock("30");
    int linesBefore = log().lines().toList().size();
    assertThat(client.get(PROJECTION).statusCode()).isEqualTo(200);
    assertThat(log().lines().toList()).hasSize(linesBefore);

    for (String table : List.of("material", "stock", "arrival_plan", "required_material")) {
      HttpResponse<String> response = whileMissing(table, () -> client.get(PROJECTION));

      assertThat(response.statusCode()).as(table).isEqualTo(500);
      assertThat(response.body())
          .as(table)
          .contains("表示できませんでした")
          .doesNotContain(name + "の花材", "見込み", "廃棄", "在庫が未入力");
      String number = response.body().split("問い合わせの番号：")[1].substring(0, 8);
      assertThat(log().lines().filter(line -> line.contains("id=" + number)))
          .as(table)
          .singleElement()
          .asString()
          .contains(" ERROR ", "op=getProjection kind=fault");
    }
  }

  @Test
  @Tag("u6")
  @DisplayName("在庫推移の返事にも、開いたあとに増えた記録にも、得意先の個人情報と受注番号がない（NFR8.4、SD15）")
  void showsNoPersonalData() {
    enterStock("30");
    String orderNumber = placeMarkedOrder(today.plusDays(2));
    int linesBefore = log().lines().toList().size();

    HttpResponse<String> response = client.get(PROJECTION);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(EntryClient.texts(ROW, response.body()))
        .contains(expected("30 30 25 25 25 0 廃棄 25 0"));
    List<String> added = log().lines().skip(linesBefore).toList();
    for (String secret :
        List.of(orderNumber, "目印の届け先", "目印の住所", "目印の注文者", "目印のメッセージ", "mejirushi")) {
      assertThat(response.body()).doesNotContain(secret);
      assertThat(added).noneMatch(line -> line.contains(secret));
    }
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

  /**
   * それぞれの目印を持つ花材。並び順を確かめるため、そのほかのまとまりになるものから登録する。
   *
   * @param unconfirmedId 入荷の確認待ちがある花材の番号
   * @param unenteredId 在庫が未入力の花材の番号
   */
  private record Marked(
      String shortage,
      String discard,
      String expired,
      String unconfirmed,
      String unconfirmedId,
      String unentered,
      String unenteredId) {}

  private Marked markEveryKind() {
    String expired = materialOf(registerBouquet(name + "-期限切れ", "5"));
    // 2 日前に数えた在庫。8 日前に入荷した分は 3 日前まで使え、数えた日に除いている
    saveStock(expired, now.minusDays(2), new LotInput(today.minusDays(8).toString(), "8"));

    String unconfirmed = materialOf(registerBouquet(name + "-確認待ち", "5"));
    saveStock(unconfirmed, now);
    assertThat(
            inventory.replaceArrivalPlan(
                unconfirmed,
                List.of(new ArrivalInput("", today.minusDays(1).toString(), "15")),
                0,
                now.minusDays(2)))
        .isInstanceOf(ArrivalPlanSaveResult.Saved.class);

    String unenteredBouquet = registerBouquet(name + "-未入力", "5");
    placeOrder(unenteredBouquet, today.plusDays(2), now);

    String discard = materialOf(registerBouquet(name + "-廃棄", "5"));
    // 4 日前に入荷した分は明日まで使え、あさってに廃棄になる
    saveStock(discard, now, new LotInput(today.minusDays(4).toString(), "10"));

    String shortageBouquet = registerBouquet(name + "-不足", "5");
    saveStock(materialOf(shortageBouquet), now, new LotInput(today.toString(), "1"));
    // 明日に出荷する注文は、昨日のうちに受け付けたことにする
    placeOrder(shortageBouquet, today.plusDays(1), now.minusDays(1));

    return new Marked(
        name + "-不足の花材",
        name + "-廃棄の花材",
        name + "-期限切れの花材",
        name + "-確認待ちの花材",
        unconfirmed,
        name + "-未入力の花材",
        materialOf(unenteredBouquet));
  }

  private String materialOf(String bouquet) {
    return catalog.getBouquet(bouquet).orElseThrow().recipe().getFirst().materialId();
  }

  private void saveStock(String material, OffsetDateTime countedAt, LotInput... lots) {
    assertThat(inventory.replaceStock(material, List.of(lots), 0, countedAt))
        .isInstanceOf(StockSaveResult.Saved.class);
  }

  /** 目印になる架空の値で注文し、受注番号を返す。 */
  private String placeMarkedOrder(LocalDate shippingDate) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            shippingDate.plusDays(1).toString(),
            new OrderInput.RecipientInput("目印の届け先", "目印の住所 1-2-3", "000-0000-0000"),
            "目印のメッセージ",
            new OrderInput.CustomerInput("目印の注文者", "000-0000-0001", "mejirushi@example.com"));
    OrderCheckResult checked = ordering.checkOrder(input, now);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input,
            ((OrderCheckResult.Ok) checked).quote(),
            UUID.randomUUID().toString(),
            OrderChannel.WEB,
            now);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  /** 目印を持つ花材の行の文字を、画面の順に並べる。 */
  private static List<String> rowsOf(String page, Marked marked) {
    List<String> names =
        List.of(
            marked.shortage(),
            marked.discard(),
            marked.expired(),
            marked.unconfirmed(),
            marked.unentered());
    return EntryClient.texts(ROW, page).stream()
        .filter(text -> names.stream().anyMatch(found -> text.startsWith(found + " ")))
        .toList();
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
