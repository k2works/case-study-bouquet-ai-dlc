package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.bouquet.gateway.ArrivalScreenTest.Form;
import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.ArrivalPlanView.Arrival;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventory.application.StockView.Lot;
import com.example.bouquet.shared.JapanClock;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 1 つの花材に、昨日入力した在庫 8 本と、今日の 15 本、3 日後の 30 本の予定を入れて試す。
 *
 * <p>今日の予定を移す。3 日後の予定は、画面で 31 本に直して、まだ保存していない。
 */
@Tag("u2")
@DisplayName("「入荷した」の受け付け")
class ReceiptScreenTest extends EntryTestApp {

  private static final String SCREEN = "/staff/stock";
  private static final String RECEIVE = "/staff/stock/arrivals/receive";
  private static final String SAVE_ARRIVALS = "/staff/stock/arrivals";
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");

  /** アプリが「開く」と印を付けた入荷の窓。HTML の open は使わない（RD16）。 */
  private static final Pattern OPENED_WINDOW =
      Pattern.compile("<dialog(?![^>]*\\sopen[\\s>=])[^>]*data-opens-now=\"true\"[^>]*>");

  private static final Pattern QUESTION =
      Pattern.compile("<fieldset(?![^>]*hidden)[^>]*>\\s*<legend[^>]*>(.*?)</legend>");
  private static final Pattern CONFLICT_NOTICE = Pattern.compile("data-testid=\"(\\w+-conflict)\"");

  @Autowired Inventory inventory;
  @Autowired JapanClock clock;

  private EntryClient client;
  private LocalDate today;
  private String materialId;
  private StockView stock;
  private ArrivalPlanView plan;

  @BeforeEach
  void prepareArrival(TestInfo test) {
    String name = "receipt-" + test.getDisplayName().hashCode();
    client = newClient();
    client.login(name, registerStaff(name));
    OffsetDateTime now = clock.now();
    today = now.toLocalDate();
    materialId = registerMaterial("<b>" + name + "</b>");
    inventory.replaceStock(materialId, List.of(lot(today.minusDays(1), "8")), 0, now.minusDays(1));
    stock = inventory.getStock(materialId).orElseThrow();
    plan = save(0, arrival("", 0, "15"), arrival("", 3, "30"));
  }

  @Test
  @DisplayName("窓は閉じた形で 1 つだけ置き、花材の名前を文字として示す。入荷日は今日まで（W13、NFR7.9、RD16）")
  void placesClosedWindow() {
    String page = client.get(SCREEN + "?materialId=" + materialId).body();

    assertThat(page.split("<dialog[^>]*data-receipt", -1)).hasSize(2);
    assertThat(page)
        .doesNotContainPattern(OPENED_WINDOW)
        .containsPattern("<h2 id=\"receipt-heading\"[^>]*>&lt;b&gt;receipt-.*を在庫に移す</h2>")
        .containsPattern("name=\"receivedOn\"[^>]*max=\"" + today + "\"");
  }

  @Test
  @DisplayName("移すと、在庫の枠は新しい内容になり、予定の行だけが外れる。ほかの行の入力は残り、次の保存も通る（BR11.1、BR13.2、AC4.3.1）")
  void movesArrivalKeepingOtherInput() {
    HttpResponse<String> response = receive(form(), 0, "701500015", "");

    assertThat(response.statusCode()).isEqualTo(200);
    String page = response.body();
    assertThat(page)
        .contains(
            "701500015 本を在庫に移しました",
            "name=\"version\" value=\"2\"",
            "name=\"arrivalVersion\" value=\"2\"",
            "value=\"" + today + "\"",
            "value=\"701500015\"",
            "value=\"31\"")
        .doesNotContain(arrivalId(0), "か所を直してください")
        .doesNotContainPattern(OPENED_WINDOW);
    assertThat(inventory.getStock(materialId).orElseThrow().lots())
        .containsExactly(new Lot(today.minusDays(1), 8), new Lot(today, 701500015));
    assertThat(inventory.getArrivalPlan(materialId).arrivals())
        .containsExactly(plan.arrivals().get(1));
    assertThat(logOfReceipt())
        .singleElement()
        .asString()
        .contains(" INFO ")
        .endsWith("op=receiveArrival kind=done material=" + materialId + " stock=added");
    assertThat(log()).doesNotContain("701500015", arrivalId(0));

    String version = EntryClient.hiddenFields(page).get("arrivalVersion");
    Form next = new Form().arrivals(version, arrivalId(1), today.plusDays(3), "31");
    assertThat(client.submit(SCREEN, SAVE_ARRIVALS, next.fields(materialId)).body())
        .contains("入荷予定を保存しました");
    assertThat(inventory.getArrivalPlan(materialId).arrivals())
        .extracting(Arrival::quantity)
        .containsExactly(31);
  }

  @Test
  @DisplayName("「もう数えた」なら予定だけを消し、在庫は変えない。記録でも区別できる（BR11.3、NFR11.8）")
  void removesOnlyArrivalWhenAlreadyCounted() {
    String page = receive(form(), -1, "15", "yes").body();

    assertRemovedOnlyArrival(page);
  }

  @Test
  @DisplayName("0 本なら尋ねずに予定だけを消し、在庫は変えない（BR11.5、NFR11.8）")
  void removesOnlyArrivalForZero() {
    String page = receive(form(), -1, "0", "").body();

    assertRemovedOnlyArrival(page);
  }

  @Test
  @DisplayName("誤りがあれば、窓を開く印を付け、先頭と欄のすぐ下に示す。窓と両方の枠の入力を残し、何も変えない（BR11.4、BR13.1）")
  void showsErrorsInWindow() {
    Form form = form();

    HttpResponse<String> response = receive(form, 1, "-5", "");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .containsPattern(OPENED_WINDOW)
        .contains(
            "2 か所を直してください",
            "href=\"#receivedOn\">在庫の入荷日は、今日までの日を選んでください",
            "href=\"#receivedQuantity\">本数は 0 以上の整数で入力してください",
            "aria-describedby=\"error-receivedOn\"",
            "aria-describedby=\"error-receivedQuantity\"",
            "value=\"" + today.plusDays(1) + "\"",
            "value=\"-5\"",
            "value=\"31\"",
            "name=\"receivedArrivalId\" value=\"" + arrivalId(0) + "\"")
        .containsPattern("id=\"error-receivedOn\"[^>]*>在庫の入荷日は、今日までの日を選んでください");
    assertNothingChanged();
    assertThat(logOfReceipt()).isEmpty();

    assertThat(client.submit(SCREEN, RECEIVE, withReceipt(form, "", "", "")).body())
        .contains("入荷日を選んでください", "本数は 0 以上の整数で入力してください");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "maybe"})
  @DisplayName("答えが要るのになければ、窓を開く印を付けて尋ねる。知らない答えも同じ。何も変えない（BR11.3、NFR7.8）")
  void asksWhetherAlreadyCounted(String answer) {
    HttpResponse<String> response = receive(form(), -1, "15", answer);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .containsPattern(OPENED_WINDOW)
        .contains("まだ数えていない", "もう数えた", "value=\"31\"")
        .doesNotContainPattern("type=\"radio\"[^>]*checked")
        .doesNotContain("か所を直してください");
    assertThat(EntryClient.texts(QUESTION, response.body()))
        .containsExactly(SHORT_DATE.format(today.minusDays(1)) + " に在庫を入力したときに、この花材をもう数えましたか");
    assertNothingChanged();
    assertThat(logOfReceipt()).isEmpty();
  }

  @Test
  @DisplayName("頭に 0 を付けて入れても、実際に足した本数を示す")
  void tellsActualQuantity() {
    assertThat(receive(form(), 0, " 0015 ", "").body()).contains(">15 本を在庫に移しました<");

    assertThat(inventory.getStock(materialId).orElseThrow().lots()).contains(new Lot(today, 15));
  }

  @Test
  @DisplayName("要らないのに「もう数えた」を直接送っても、在庫に足す（SD9）")
  void ignoresUnneededAnswer() {
    assertThat(receive(form(), 0, "15", "yes").body()).contains("15 本を在庫に移しました");

    assertThat(inventory.getStock(materialId).orElseThrow().lots()).hasSize(2);
  }

  @Test
  @DisplayName("在庫が未入力なら、窓を閉じて先に入力するように示し、何も変えない（BR11.6）")
  void requiresStockFirst() {
    materialId = registerMaterial("未入力 " + materialId);
    plan = save(0, arrival("", 0, "15"), arrival("", 3, "30"));

    HttpResponse<String> response = receive(form(), 0, "15", "");

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body())
        .contains("先に、現在の在庫を入力してください", "在庫をまだ入力していません", "value=\"31\"")
        .doesNotContainPattern(OPENED_WINDOW);
    assertThat(inventory.getStock(materialId)).isEmpty();
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(plan);
    assertThat(logOfReceipt()).isEmpty();
  }

  @Test
  @DisplayName("もう移されていたら、足さずにそう示し、在庫を読み直す。保存前の入力は消さず、先の変更と並べて示す（BR11.7、BR13.2、W14）")
  void tellsArrivalIsGone() {
    Form form = form();
    receive(form, 0, "15", "");

    HttpResponse<String> again = receive(form, 0, "15", "");

    assertThat(again.statusCode()).isEqualTo(409);
    assertThat(again.body())
        .contains(
            "この予定は、もう在庫に移されたか、消されています",
            "name=\"version\" value=\"2\"",
            "value=\"31\"",
            "この行は保存しません",
            "自分の入力で保存し直す")
        .doesNotContainPattern(OPENED_WINDOW);
    assertThat(conflictNotices(again.body())).containsExactly("arrival-conflict");
    assertThat(inventory.getStock(materialId).orElseThrow().lots())
        .contains(new Lot(today, 15))
        .hasSize(2);
    assertThat(logOfReceipt())
        .hasSize(2)
        .last()
        .asString()
        .contains(" INFO ")
        .endsWith("op=receiveArrival kind=conflict material=" + materialId);
  }

  @Test
  @DisplayName("保存前の入力がなければ、どちらの枠も今の内容に読み直し、先の変更とは示さない（W13）")
  void rereadsWhenNothingIsUnsaved() {
    plan = save(1, arrival(arrivalId(0), 0, "15"), arrival(arrivalId(1), 3, "28"));
    Form form =
        new Form()
            .arrivals("1", arrivalId(0), today, "15")
            .arrivals("1", arrivalId(1), today.plusDays(3), "30");

    HttpResponse<String> response = receive(form, 0, "15", "");

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body())
        .contains(
            "ほかの人が先に直していました。在庫に移していません", "name=\"arrivalVersion\" value=\"2\"", "value=\"28\"")
        .doesNotContain("value=\"30\"");
    assertThat(conflictNotices(response.body())).isEmpty();
    assertThat(inventory.getStock(materialId)).contains(stock);
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(plan);
    assertThat(logOfReceipt())
        .singleElement()
        .asString()
        .endsWith("op=receiveArrival kind=conflict material=" + materialId);
  }

  @Test
  @DisplayName("ほかの人が入荷予定を直していたら移さず、保存前の入力を、今の内容と並べて示す。黙って上書きしない（BR11.8、BR13.2）")
  void keepsUnsavedInputOnConflict() {
    Form form = form();
    plan = save(1, arrival(arrivalId(0), 0, "15"), arrival(arrivalId(1), 3, "28"));

    String page = receive(form, 0, "15", "").body();

    assertThat(page)
        .contains("在庫に移していません", "value=\"31\"", SHORT_DATE.format(today.plusDays(3)) + " 28 本");
    assertThat(conflictNotices(page)).containsExactly("arrival-conflict");
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(plan);
  }

  @Test
  @DisplayName("ほかの人が在庫だけを直していたら、在庫だけを読み直す。入荷予定の入力は、そのまま残す（BR11.8）")
  void rereadsOnlyStock() {
    inventory.replaceStock(materialId, List.of(lot(today.minusDays(1), "6")), 1, clock.now());

    String page = receive(form(), 0, "15", "").body();

    assertThat(page)
        .contains("在庫に移していません", "name=\"version\" value=\"2\"", "value=\"6\"", "value=\"31\"");
    assertThat(conflictNotices(page)).isEmpty();
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(plan);
  }

  @Test
  @DisplayName("故障したら、窓を開く印を付け、入力をすべて残して、もう一度試すように示す。記録と結ぶ番号も示す（NFR11.5、NFR11.7）")
  void keepsWindowOnFault() {
    // 昨日の 8 本に足すと 13 本になる
    HttpResponse<String> response =
        whileRejecting13("lot", "quantity", () -> receive(form(), -1, "5", "no"));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .containsPattern(OPENED_WINDOW)
        .contains("移せませんでした。もう一度お試しください", "value=\"5\"", "value=\"31\"")
        .containsPattern("value=\"no\"[^>]*checked")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    assertThat(EntryClient.texts(QUESTION, response.body())).hasSize(1);
    assertNothingChanged();
    String number = response.body().split("問い合わせの番号：")[1].substring(0, 8);
    assertThat(log().lines().filter(line -> line.contains("id=" + number)))
        .singleElement()
        .asString()
        .contains(" ERROR ", "op=receiveArrival kind=fault");
  }

  @Test
  @DisplayName("ログインしていないか、確かめの値が合わなければ、何も変えない（NFR7.6）")
  void refusesWithoutLoginOrToken() {
    HttpResponse<String> withoutLogin =
        newClient()
            .submit("/staff/login", RECEIVE, withReceipt(form(), today.toString(), "15", ""));

    assertThat(withoutLogin.statusCode()).isEqualTo(303);
    assertThat(location(withoutLogin)).startsWith("/staff/login");
    assertThat(client.post(RECEIVE, Map.of("_csrf", "x", "materialId", materialId)).statusCode())
        .isEqualTo(403);
    assertNothingChanged();
  }

  @Test
  @DisplayName("ほかの花材の予定の番号や、足りない項目を直接送っても、何も変えない（NFR7.7）")
  void refusesTamperedValues() {
    String other = materialId;
    StockView otherStock = stock;
    materialId = registerMaterial("ほかの花材 " + other);
    inventory.replaceStock(
        materialId, List.of(lot(today.minusDays(1), "8")), 0, clock.now().minusDays(1));
    save(0, arrival("", 0, "7"));

    assertThat(receive(form(), 0, "15", "").body()).contains("もう在庫に移されたか、消されています");
    assertThat(client.submit(SCREEN, RECEIVE, "materialId", materialId).body())
        .contains("2 か所を直してください");

    assertThat(inventory.getStock(materialId).orElseThrow().version()).isEqualTo(1);
    assertThat(inventory.getStock(other)).contains(otherStock);
    assertThat(inventory.getArrivalPlan(other)).isEqualTo(plan);
  }

  @Test
  @DisplayName("登録のない花材では、見つからないと示し、届いた文字を記録に書かない（NFR11.9）")
  void explainsUnknownMaterial() {
    Form form = form();
    materialId = "ない花材の目印";

    HttpResponse<String> response = receive(form, 0, "15", "");

    assertThat(response.statusCode()).isEqualTo(404);
    assertThat(response.body()).contains("花材が見つかりません。選び直してください");
    assertThat(log()).doesNotContain(materialId);
  }

  private void assertRemovedOnlyArrival(String page) {
    assertThat(page)
        .contains(
            "予定だけを消しました",
            "name=\"version\" value=\"1\"",
            "name=\"arrivalVersion\" value=\"2\"",
            "value=\"31\"")
        .doesNotContain("本を在庫に移しました");
    assertThat(inventory.getStock(materialId)).contains(stock);
    assertThat(inventory.getArrivalPlan(materialId).arrivals())
        .extracting(Arrival::expectedOn, Arrival::quantity)
        .containsExactly(tuple(today.plusDays(3), 30));
    assertThat(logOfReceipt())
        .singleElement()
        .asString()
        .endsWith("op=receiveArrival kind=done material=" + materialId + " stock=unchanged");
  }

  private void assertNothingChanged() {
    assertThat(inventory.getStock(materialId)).contains(stock);
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(plan);
  }

  /** 今の画面の入力。在庫は保存したままで、3 日後の予定は 31 本に直してある。 */
  private Form form() {
    return new Form()
        .stock("1", today.minusDays(1), "8")
        .arrivals("1", arrivalId(0), today, "15")
        .changedArrival(arrivalId(1), today.plusDays(3), "30", "31");
  }

  /** 1 つめの予定を移す。入荷日は、今日からの日数で渡す。 */
  private HttpResponse<String> receive(Form form, int daysLater, String quantity, String answer) {
    return client.submit(
        SCREEN, RECEIVE, withReceipt(form, today.plusDays(daysLater).toString(), quantity, answer));
  }

  private String[] withReceipt(Form form, String arrivedOn, String quantity, String answer) {
    Stream<String> receipt =
        Stream.of(
            "receivedArrivalId",
            arrivalId(0),
            "receivedOn",
            arrivedOn,
            "receivedQuantity",
            quantity);
    Stream<String> counted =
        answer.isEmpty() ? Stream.empty() : Stream.of("alreadyCounted", answer);
    return Stream.of(Stream.of(form.fields(materialId)), receipt, counted)
        .flatMap(part -> part)
        .toArray(String[]::new);
  }

  private String arrivalId(int row) {
    return plan.arrivals().get(row).arrivalId();
  }

  private ArrivalPlanView save(int version, ArrivalInput... rows) {
    ArrivalPlanSaveResult result =
        inventory.replaceArrivalPlan(materialId, List.of(rows), version, clock.now());
    assertThat(result).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    return ((ArrivalPlanSaveResult.Saved) result).plan();
  }

  private ArrivalInput arrival(String arrivalId, int daysLater, String quantity) {
    return new ArrivalInput(arrivalId, today.plusDays(daysLater).toString(), quantity);
  }

  private static LotInput lot(LocalDate arrivedOn, String quantity) {
    return new LotInput(arrivedOn.toString(), quantity);
  }

  private static List<String> conflictNotices(String page) {
    return EntryClient.texts(CONFLICT_NOTICE, page);
  }

  /** この試験の花材についての、「入荷した」の記録。 */
  private List<String> logOfReceipt() {
    return log()
        .lines()
        .filter(line -> line.contains("op=receiveArrival ") && line.contains(materialId))
        .toList();
  }
}
