package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.ArrivalPlanView.Arrival;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.shared.JapanClock;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("u2")
@DisplayName("S4 在庫と入荷予定の受け付け")
class ArrivalScreenTest extends EntryTestApp {

  private static final String SCREEN = "/staff/stock";
  private static final String SAVE_STOCK = SCREEN;
  private static final String SAVE_ARRIVALS = "/staff/stock/arrivals";
  private static final String RESET_STOCK = "/staff/stock/reset";
  private static final String RESET_ARRIVALS = "/staff/stock/arrivals/reset";

  private static final String CONFLICT = "ほかの人が先に直していました。保存していません";
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");
  private static final DateTimeFormatter SHORT_TIME = DateTimeFormatter.ofPattern("M/d HH:mm");
  private static final Pattern GONE_ROW =
      Pattern.compile("data-testid=\"arrival-gone\"[^>]*>(.*?)</p>", Pattern.DOTALL);
  private static final Pattern AWAITING_ROW =
      Pattern.compile("data-testid=\"arrival-awaiting\"[^>]*>(.*?)</p>", Pattern.DOTALL);
  private static final Pattern CURRENT_ARRIVALS =
      Pattern.compile("data-testid=\"arrival-current\"[^>]*>(.*?)</div>", Pattern.DOTALL);
  private static final Pattern CURRENT_STOCK =
      Pattern.compile("data-testid=\"stock-current\"[^>]*>(.*?)</div>", Pattern.DOTALL);

  @Autowired Inventory inventory;
  @Autowired JapanClock clock;

  private EntryClient client;
  private OffsetDateTime now;
  private LocalDate today;
  private String materialId;

  @BeforeEach
  void logIn(TestInfo test) {
    String name = "arrival-" + test.getDisplayName().hashCode();
    client = newClient();
    client.login(name, registerStaff(name));
    now = clock.now();
    today = now.toLocalDate();
    materialId = registerMaterial("<b>" + name + "</b>");
  }

  @Test
  @DisplayName("予定がなければ「入荷予定はありません」と示す。花材名は文字として示す（BR10.5、NFR7.9）")
  void showsNoArrivals() {
    String page = open();

    assertThat(page)
        .contains(
            "<h1>在庫と入荷予定を入力する</h1>",
            "入荷予定はありません",
            "name=\"arrivalVersion\" value=\"0\"",
            "min=\"" + today + "\"",
            "&lt;b&gt;arrival-")
        .doesNotContain("入荷の確認待ち", "入荷した</button>", "<b>arrival-");
    assertThat(rows(page)).isZero();
  }

  @Test
  @DisplayName("過ぎた予定は日と本数を文字で示して「入荷の確認待ち」と付け、今日からの予定は欄で示す（BR10.4、BR10.5）")
  void showsAwaitingArrivals() {
    List<Arrival> saved =
        savedBefore(arrival(-1, "15"), arrival(0, "20"), arrival(2, "30")).arrivals();

    String page = open();

    assertThat(EntryClient.texts(AWAITING_ROW, page)).containsExactly(day(-1) + " 15 本 入荷の確認待ち");
    assertThat(rows(page)).isEqualTo(3);
    assertThat(page)
        .contains(
            "id=\"expectedOn-1\"",
            "id=\"expectedOn-2\"",
            "name=\"arrivalId\" value=\"" + saved.getFirst().arrivalId() + "\"")
        .doesNotContain("id=\"expectedOn-0\"");
  }

  @Test
  @DisplayName("在庫を最後に入力した日が今日でなければ「入力が古い」と示す。今日なら示さない（BR13.5）")
  void showsOldStock() {
    enterStock("8", now.minusDays(1));
    assertThat(open()).contains("入力が古い");

    inventory.replaceStock(materialId, List.of(), 1, now);
    assertThat(open()).doesNotContain("入力が古い");
  }

  @Test
  @DisplayName("入荷予定を保存すると、在庫の入力と版の番号は残り、在庫と、入力した日時は変わらない（BR13.2、AC4.2.1）")
  void savesArrivalsKeepingStockInput() {
    enterStock("8", now.minusDays(1));
    Form form =
        new Form().stock("1", today, "目印の本数").arrivals("0", "", today.plusDays(2), "730100037");

    HttpResponse<String> response = send(SAVE_ARRIVALS, form);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "入荷予定を保存しました",
            "name=\"arrivalVersion\" value=\"1\"",
            "value=\"目印の本数\"",
            "name=\"version\" value=\"1\"",
            "最後の入力：" + SHORT_TIME.format(now.minusDays(1)));
    assertThat(inventory.getArrivalPlan(materialId).arrivals())
        .extracting(Arrival::expectedOn, Arrival::quantity)
        .containsExactly(tuple(today.plusDays(2), 730100037));
    assertThat(inventory.getStock(materialId).orElseThrow().version()).isEqualTo(1);
    assertThat(logOf("replaceArrivalPlan"))
        .singleElement()
        .asString()
        .contains(" INFO ")
        .endsWith("op=replaceArrivalPlan kind=done material=" + materialId);
    assertThat(log()).doesNotContain("730100037");
  }

  @Test
  @DisplayName("在庫を保存すると、入荷予定の入力と版の番号は、誤った文字でもそのまま残る（BR13.2）")
  void savesStockKeepingArrivalInput() {
    savedBefore(arrival(3, "30"));
    Form form = new Form().stock("0", today, "12").arrivals("1", "", today.minusDays(3), "目印");

    HttpResponse<String> response = send(SAVE_STOCK, form);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "現在の在庫を保存しました",
            "name=\"version\" value=\"1\"",
            "name=\"arrivalVersion\" value=\"1\"",
            "value=\"目印\"",
            "name=\"openedArrivalQuantity\" value=\"30\"")
        .doesNotContain("か所を直してください");
    assertThat(inventory.getArrivalPlan(materialId).version()).isEqualTo(1);
  }

  @Test
  @DisplayName("入荷予定の誤りを、枠の先頭と欄のすぐ下に同じ文で示し、両方の枠の入力を残して、何も変えない（BR13.1、AC4.2.3）")
  void showsArrivalErrors() {
    Form form =
        new Form()
            .stock("0", today, "在庫の目印")
            .arrivals("0", "", null, "")
            .arrivals("0", "", today.minusDays(1), "-1");

    HttpResponse<String> response = send(SAVE_ARRIVALS, form);

    assertThat(response.statusCode()).isEqualTo(200);
    String page = response.body();
    assertThat(page)
        .contains("4 か所を直してください", "value=\"在庫の目印\"", "value=\"-1\"")
        .contains(
            "href=\"#expectedOn-0\">1 行目：入荷する日を選んでください",
            "href=\"#arrivalQuantity-0\">1 行目：本数は 0 以上の整数で入力してください",
            "href=\"#expectedOn-1\">2 行目：入荷する日は、今日からの日を選んでください")
        .containsPattern("id=\"error-expectedOn-1\"[^>]*>2 行目：入荷する日は、今日からの日を選んでください")
        .containsPattern("id=\"error-arrivalQuantity-1\"[^>]*>2 行目：本数は 0 以上の整数で入力してください")
        .contains("aria-describedby=\"error-arrivalQuantity-1\"");
    assertThat(page.split("aria-invalid=\"true\"", -1)).hasSize(5);
    assertThat(inventory.getArrivalPlan(materialId).version()).isZero();
    assertThat(logOf("replaceArrivalPlan")).isEmpty();
  }

  @Test
  @DisplayName("在庫の誤りも、欄のすぐ下に示す。入荷予定の入力は残す（AC4.1.3）")
  void showsStockErrorsBelowFields() {
    Form form = new Form().stock("0", today.plusDays(1), "x").arrivals("0", "", today, "予定の目印");

    assertThat(send(SAVE_STOCK, form).body())
        .contains("2 か所を直してください", "value=\"予定の目印\"")
        .containsPattern("id=\"error-arrivedOn-0\"[^>]*>1 行目：在庫の入荷日は、今日までの日を選んでください")
        .containsPattern("id=\"error-quantity-0\"[^>]*>1 行目：本数は 0 以上の整数で入力してください");
  }

  @Test
  @DisplayName("先の変更では、今の内容、日時、自分の入力、もうない行の印を並べ、保存し直すと、印の行を除いて保存する（BR12.2、BR12.3、W14）")
  void savesOwnInputAfterConflict() {
    List<Arrival> first = savedBefore(arrival(1, "20"), arrival(3, "30")).arrivals();
    Form form =
        new Form()
            .stock("0", today, "在庫の目印")
            .arrivals("1", first.get(0).arrivalId(), today.plusDays(1), "20")
            .arrivals("1", first.get(1).arrivalId(), today.plusDays(3), "25");
    save(1, input(first.get(1), "28"), arrival(4, "4"));

    HttpResponse<String> response = send(SAVE_ARRIVALS, form);

    String page = response.body();
    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(page)
        .contains(
            CONFLICT,
            "先に直された日時：" + SHORT_TIME.format(now),
            "今の入荷予定を読み込む",
            "自分の入力で保存し直す",
            "自分の入力にない行は消えます",
            "value=\"25\"",
            "value=\"在庫の目印\"",
            "name=\"arrivalVersion\" value=\"2\"");
    assertThat(EntryClient.texts(CURRENT_ARRIVALS, page))
        .containsExactly(day(3) + " 28 本 " + day(4) + " 4 本");
    assertThat(EntryClient.texts(GONE_ROW, page))
        .containsExactly(day(1) + " の 20 本は、もう在庫に移されたか、消されています。この行は保存しません");
    assertThat(logOf("replaceArrivalPlan"))
        .singleElement()
        .asString()
        .contains(" INFO ")
        .endsWith("op=replaceArrivalPlan kind=conflict material=" + materialId);

    HttpResponse<String> again = sendBack(page, SAVE_ARRIVALS, form);

    assertThat(again.statusCode()).isEqualTo(200);
    assertThat(again.body()).contains("入荷予定を保存しました").doesNotContain(CONFLICT);
    assertThat(inventory.getArrivalPlan(materialId).arrivals())
        .containsExactly(new Arrival(first.get(1).arrivalId(), today.plusDays(3), 25));
  }

  @Test
  @DisplayName("保存し直す間にまた変わっていたら、新しい今の内容と印で、もう一度知らせる（BR12.2）")
  void warnsAgainWhenChangedAgain() {
    List<Arrival> first = savedBefore(arrival(1, "20"), arrival(3, "30")).arrivals();
    Form form =
        new Form()
            .arrivals("1", first.get(0).arrivalId(), today.plusDays(1), "20")
            .arrivals("1", first.get(1).arrivalId(), today.plusDays(3), "25");
    save(1, input(first.get(1), "28"));
    String page = send(SAVE_ARRIVALS, form).body();
    save(2);

    HttpResponse<String> again = sendBack(page, SAVE_ARRIVALS, form);

    assertThat(again.statusCode()).isEqualTo(409);
    assertThat(again.body()).contains("name=\"arrivalVersion\" value=\"3\"");
    assertThat(EntryClient.texts(GONE_ROW, again.body())).hasSize(2);
    assertThat(EntryClient.texts(CURRENT_ARRIVALS, again.body())).containsExactly("入荷予定はありません");
    assertThat(inventory.getArrivalPlan(materialId).arrivals()).isEmpty();
  }

  @Test
  @DisplayName("保存し直した行に誤りがあれば、印の行も数えた番号で示し、知らせと印を残す（BR12.3、BR13.1）")
  void keepsConflictNoticeWithErrors() {
    List<Arrival> first = savedBefore(arrival(1, "20"), arrival(3, "30")).arrivals();
    Form form =
        new Form()
            .arrivals("1", first.get(0).arrivalId(), today.plusDays(1), "20")
            .arrivals("1", first.get(1).arrivalId(), today.plusDays(3), "x");
    save(1, input(first.get(1), "28"));
    form.arrivalVersion = "2";
    form.arrivalConflicted = true;

    String page = send(SAVE_ARRIVALS, form).body();

    assertThat(page).contains("1 か所を直してください", "2 行目：本数は 0 以上の整数で入力してください", CONFLICT);
    assertThat(EntryClient.texts(GONE_ROW, page)).hasSize(1);
    assertThat(inventory.getArrivalPlan(materialId).version()).isEqualTo(2);
  }

  @Test
  @DisplayName("在庫の先の変更を知らせている間に、入荷予定を保存しても、知らせは消えず、今の在庫と版の番号をそろえて示す（RD12、AC4.1.5）")
  void keepsStockConflictWhileSavingArrivals() {
    enterStock("8", now);
    Form form = new Form().stock("0", today, "99").arrivals("0", "", today, "5");
    HttpResponse<String> refused = send(SAVE_STOCK, form);
    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains(CONFLICT, "今の在庫を読み込む", "自分の入力で保存し直す", "value=\"99\"", "value=\"5\"");
    assertThat(EntryClient.texts(CURRENT_STOCK, refused.body()))
        .containsExactly(day(0) + " 入荷 8 本");
    assertThat(logOf("replaceStock"))
        .singleElement()
        .asString()
        .endsWith("op=replaceStock kind=conflict material=" + materialId);
    inventory.replaceStock(materialId, List.of(new LotInput(today.toString(), "6")), 1, now);

    String page = sendBack(refused.body(), SAVE_ARRIVALS, form).body();

    assertThat(page)
        .contains("入荷予定を保存しました", CONFLICT, "value=\"99\"", "name=\"version\" value=\"2\"");
    assertThat(EntryClient.texts(CURRENT_STOCK, page)).containsExactly(day(0) + " 入荷 6 本");

    form.arrivals.clear();
    assertThat(sendBack(page, SAVE_STOCK, form).body()).contains("現在の在庫を保存しました");
    assertThat(inventory.getStock(materialId).orElseThrow().lots().getFirst().quantity())
        .isEqualTo(99);
  }

  @Test
  @DisplayName("「入力を元に戻す」と「今の内容を読み込む」は、その枠だけを今の内容にし、もう片方の入力を残す（W10、W14）")
  void resetsOnlyOnePane() {
    enterStock("8", now);
    savedBefore(arrival(1, "20"));
    Form form = new Form().stock("0", today, "在庫の目印").arrivals("0", "", today, "予定の目印");
    form.arrivalConflicted = true;
    form.stockConflicted = true;

    String arrivalsReset = send(RESET_ARRIVALS, form).body();
    assertThat(arrivalsReset)
        .contains("value=\"在庫の目印\"", "name=\"arrivalVersion\" value=\"1\"", "今の在庫を読み込む")
        .doesNotContain("予定の目印", "今の入荷予定を読み込む");

    String stockReset = send(RESET_STOCK, form).body();
    assertThat(stockReset)
        .contains("value=\"予定の目印\"", "name=\"version\" value=\"1\"", "今の入荷予定を読み込む")
        .doesNotContain("在庫の目印", "今の在庫を読み込む");
    assertThat(inventory.getStock(materialId).orElseThrow().version()).isEqualTo(1);
    assertThat(inventory.getArrivalPlan(materialId).version()).isEqualTo(1);
  }

  @Test
  @DisplayName("入荷予定の保存先が故障したら、前の予定と両方の枠の入力を残し、もう一度試すように示す（NFR3.6、NFR11.8）")
  void keepsInputOnFault() {
    ArrivalPlanView before = savedBefore(arrival(1, "20"));
    Form form = new Form().stock("0", today, "在庫の目印").arrivals("1", "", today, "13");

    HttpResponse<String> response =
        whileRejecting13("planned_arrival", "quantity", () -> send(SAVE_ARRIVALS, form));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("保存できませんでした。もう一度お試しください", "value=\"13\"", "value=\"在庫の目印\"")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(before);
    String number = response.body().split("問い合わせの番号：")[1].substring(0, 8);
    assertThat(log().lines().filter(line -> line.contains("id=" + number)))
        .singleElement()
        .asString()
        .contains(" ERROR ", "op=replaceArrivalPlan kind=fault");
  }

  @ParameterizedTest
  @ValueSource(strings = {SAVE_STOCK, SAVE_ARRIVALS, RESET_STOCK, RESET_ARRIVALS})
  @DisplayName("ログインしていないか、確かめの値が合わなければ、在庫も入荷予定も変えない（NFR7.6）")
  void refusesWithoutLoginOrToken(String address) {
    Form form = new Form().stock("0", today, "1").arrivals("0", "", today, "1");
    EntryClient stranger = newClient();

    HttpResponse<String> withoutLogin =
        stranger.submit("/staff/login", address, form.fields(materialId));
    assertThat(withoutLogin.statusCode()).isEqualTo(303);
    assertThat(location(withoutLogin)).startsWith("/staff/login");
    assertThat(client.post(address, Map.of("_csrf", "x", "materialId", materialId)).statusCode())
        .isEqualTo(403);

    assertThat(inventory.getStock(materialId)).isEmpty();
    assertThat(inventory.getArrivalPlan(materialId).version()).isZero();
  }

  @Test
  @DisplayName("ほかの花材の番号、ない番号、2 行目の同じ番号を直接送っても、どれも「もうない」とし、何も変えない（SD9）")
  void refusesForeignNumbers() {
    String other = registerMaterial("ほかの花材 " + materialId);
    ArrivalPlanSaveResult otherPlan =
        inventory.replaceArrivalPlan(other, List.of(arrival(1, "7")), 0, now);
    String otherId =
        ((ArrivalPlanSaveResult.Saved) otherPlan).plan().arrivals().getFirst().arrivalId();
    ArrivalPlanView before = savedBefore(arrival(1, "20"));
    String mine = before.arrivals().getFirst().arrivalId();
    Form form =
        new Form()
            .arrivals("1", mine, today.plusDays(1), "20")
            .arrivals("1", otherId, today.plusDays(1), "7")
            .arrivals("1", "<script>", today.plusDays(1), "7")
            .arrivals("1", mine, today.plusDays(1), "20");

    String page = send(SAVE_ARRIVALS, form).body();

    assertThat(page)
        .contains("3 か所を直してください", "4 行目：この予定は、もう在庫に移されたか、消されています。行を除いてください")
        .doesNotContain("<script>\"");
    assertThat(inventory.getArrivalPlan(materialId)).isEqualTo(before);
    assertThat(inventory.getArrivalPlan(other).arrivals()).hasSize(1);
  }

  @Test
  @DisplayName("過ぎた行は、そのまま送れば残り、直して送ると断る。版の番号が読めなければ上書きしない（BR10.4、SD9）")
  void checksTamperedValues() {
    String past = savedBefore(arrival(-1, "15")).arrivals().getFirst().arrivalId();

    Form changed = new Form().arrivals("1", past, today.minusDays(1), "16");
    assertThat(send(SAVE_ARRIVALS, changed).body()).contains("1 行目：入荷する日は、今日からの日を選んでください");
    Form broken = new Form().arrivals("x", past, today.minusDays(1), "15");
    assertThat(send(SAVE_ARRIVALS, broken).statusCode()).isEqualTo(409);
    assertThat(inventory.getArrivalPlan(materialId).version()).isEqualTo(1);

    Form kept = new Form().arrivals("1", past, today.minusDays(1), "15");
    assertThat(send(SAVE_ARRIVALS, kept).body()).contains("入荷予定を保存しました", "入荷の確認待ち");
  }

  @ParameterizedTest
  @ValueSource(strings = {SAVE_ARRIVALS, RESET_STOCK, RESET_ARRIVALS})
  @DisplayName("登録のない花材では、見つからないと示し、届いた文字を記録に書かない（NFR11.9）")
  void explainsUnknownMaterial(String address) {
    materialId = "ない花材の目印";
    Form form = new Form().arrivals("0", "", today, "1");

    HttpResponse<String> response = send(address, form);

    assertThat(response.statusCode()).isEqualTo(404);
    assertThat(response.body())
        .contains("花材が見つかりません。選び直してください")
        .doesNotContain("入荷予定を保存する", materialId);
    assertThat(log()).doesNotContain(materialId);
  }

  private String open() {
    return client.get(SCREEN + "?materialId=" + materialId).body();
  }

  private HttpResponse<String> send(String address, Form form) {
    return client.submit(SCREEN, address, form.fields(materialId));
  }

  /** 返ってきた画面の版の番号と、先の変更の途中かを使い、同じ入力をもう一度送る。 */
  private HttpResponse<String> sendBack(String page, String address, Form form) {
    Map<String, String> hidden = EntryClient.hiddenFields(page);
    form.stockVersion = hidden.get("version");
    form.arrivalVersion = hidden.get("arrivalVersion");
    form.stockConflicted = hidden.get("stockConflicted").equals("true");
    form.arrivalConflicted = hidden.get("arrivalConflicted").equals("true");
    return send(address, form);
  }

  private void enterStock(String quantity, OffsetDateTime time) {
    inventory.replaceStock(
        materialId, List.of(new LotInput(time.toLocalDate().toString(), quantity)), 0, time);
  }

  /** 3 日前に保存したことにする。過ぎた予定も作れる。 */
  private ArrivalPlanView savedBefore(ArrivalInput... rows) {
    ArrivalPlanSaveResult result =
        inventory.replaceArrivalPlan(materialId, List.of(rows), 0, now.minusDays(3));
    assertThat(result).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    return ((ArrivalPlanSaveResult.Saved) result).plan();
  }

  private void save(int version, ArrivalInput... rows) {
    assertThat(inventory.replaceArrivalPlan(materialId, List.of(rows), version, now))
        .isInstanceOf(ArrivalPlanSaveResult.Saved.class);
  }

  private ArrivalInput arrival(int daysLater, String quantity) {
    return new ArrivalInput("", today.plusDays(daysLater).toString(), quantity);
  }

  private static ArrivalInput input(Arrival saved, String quantity) {
    return new ArrivalInput(saved.arrivalId(), saved.expectedOn().toString(), quantity);
  }

  private String day(int daysLater) {
    return SHORT_DATE.format(today.plusDays(daysLater));
  }

  /** この試験の花材についての、操作の記録。 */
  private List<String> logOf(String operation) {
    return log()
        .lines()
        .filter(line -> line.contains("op=" + operation + " ") && line.endsWith(materialId))
        .toList();
  }

  /** 足すときのひな型を除いた、入荷予定の行の数。 */
  private static int rows(String page) {
    return page.replaceAll("(?s)<template>.*?</template>", "")
            .split("name=\"arrivalId\"", -1)
            .length
        - 1;
  }

  /** 画面が送る、2 つの枠の入力。「入荷した」の試験でも使う。 */
  static final class Form {

    private String stockVersion = "0";
    private String arrivalVersion = "0";
    private boolean stockConflicted;
    private boolean arrivalConflicted;
    private final List<String> lots = new ArrayList<>();
    private final List<String> arrivals = new ArrayList<>();

    Form stock(String version, LocalDate arrivedOn, String quantity) {
      stockVersion = version;
      Collections.addAll(lots, "arrivedOn", arrivedOn.toString(), "quantity", quantity);
      Collections.addAll(lots, "openedArrivedOn", "", "openedQuantity", "");
      return this;
    }

    /** 番号のある行は、開いたときの値も同じとして送る。 */
    Form arrivals(String version, String arrivalId, LocalDate date, String quantity) {
      arrivalVersion = version;
      String expectedOn = date == null ? "" : date.toString();
      Collections.addAll(arrivals, "arrivalId", arrivalId, "expectedOn", expectedOn);
      Collections.addAll(arrivals, "arrivalQuantity", quantity);
      if (arrivalId.isEmpty()) {
        Collections.addAll(arrivals, "openedArrivalId", "other", "openedExpectedOn", "");
        Collections.addAll(arrivals, "openedArrivalQuantity", "30");
      } else {
        Collections.addAll(arrivals, "openedArrivalId", arrivalId);
        Collections.addAll(arrivals, "openedExpectedOn", expectedOn);
        Collections.addAll(arrivals, "openedArrivalQuantity", quantity);
      }
      return this;
    }

    /** 本数を直して、まだ保存していない行。 */
    Form changedArrival(String arrivalId, LocalDate date, String openedQuantity, String quantity) {
      Collections.addAll(arrivals, "arrivalId", arrivalId, "expectedOn", date.toString());
      Collections.addAll(arrivals, "arrivalQuantity", quantity);
      Collections.addAll(arrivals, "openedArrivalId", arrivalId);
      Collections.addAll(arrivals, "openedExpectedOn", date.toString());
      Collections.addAll(arrivals, "openedArrivalQuantity", openedQuantity);
      return this;
    }

    String[] fields(String materialId) {
      List<String> fields = new ArrayList<>();
      Collections.addAll(fields, "materialId", materialId, "version", stockVersion);
      Collections.addAll(fields, "stockConflicted", String.valueOf(stockConflicted));
      Collections.addAll(fields, "arrivalVersion", arrivalVersion);
      Collections.addAll(fields, "arrivalConflicted", String.valueOf(arrivalConflicted));
      fields.addAll(lots);
      fields.addAll(arrivals);
      return fields.toArray(String[]::new);
    }
  }
}
