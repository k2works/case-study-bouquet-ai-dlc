package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.RunningApp;
import com.example.bouquet.TestPasswords;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.bootstrap.StaffSeed;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 8 人の同時利用と、ログインの時間の差。ふだんの検査には入れず、bouquet:perf で動かす。 */
@DisplayName("同時の利用とログインの時間")
class ConcurrentUsePerf {

  private static final Duration RUNNING_TIME = Duration.ofMinutes(1);

  /** 1 つの操作のあと、次の操作までの間。人が使うより短くし、受注が 1,000 件から大きく増えないようにする。 */
  private static final Duration PAUSE = Duration.ofSeconds(1);

  private static final int CUSTOMERS = 5;
  private static final int STAFF = 3;
  private static final double REQUIRED_RATIO = 0.95;
  private static final int LOGIN_TIMES = 20;

  private static final Pattern ORDER_ADDRESS = Pattern.compile("/order\\?bouquetId=[0-9a-f-]+");
  private static final Pattern ORDER_NUMBER =
      Pattern.compile("data-testid=\"order-number\">(A-[0-9]+)<");
  private static final Pattern MATERIAL_ID = Pattern.compile("<option value=\"([0-9a-f-]+)\"");

  @TempDir Path varDir;

  private final PerfReport report = new PerfReport();
  private final int port = RunningApp.freePort();
  private final ConcurrentLinkedQueue<String> placedNumbers = new ConcurrentLinkedQueue<>();
  private final ConcurrentLinkedQueue<String> failures = new ConcurrentLinkedQueue<>();

  /** 先の変更として断られた操作。1 人ずつ別の花材を使うので、起きないはずである。失敗にも数える。 */
  private final ConcurrentLinkedQueue<String> conflicts = new ConcurrentLinkedQueue<>();

  @Test
  @DisplayName("8 人が 1 分間同時に使っても、操作ごとに 95% 以上が 2 秒以内で、失敗はなく、受注番号は重ならない（NFR2.1、NFR2.4）")
  void servesEightPeople() throws Exception {
    PerfSeed.insert(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    try (RunningApp _ = RunningApp.start(varDir, port);
        ExecutorService people = Executors.newFixedThreadPool(CUSTOMERS + STAFF)) {
      CountDownLatch ready = new CountDownLatch(CUSTOMERS + STAFF);
      List<Callable<Void>> work = new ArrayList<>();
      for (int person = 0; person < CUSTOMERS; person++) {
        work.add(() -> repeat(ready, this::order));
      }
      for (int person = 0; person < STAFF; person++) {
        StaffMember member = new StaffMember(password, person);
        work.add(() -> repeat(ready, member::work));
      }
      for (Future<Void> finished : people.invokeAll(work)) {
        finished.get();
      }
    }
    List<String> saved = PerfSeed.orderNumbers(varDir);
    report.note("得意先 5 人とスタッフ 3 人が 1 分間。操作と操作の間は 1 秒");
    report.note("失敗：%d 件（うち先の変更の断り：%d 件）".formatted(failures.size(), conflicts.size()));
    report.note(
        "受け付けた受注：%d 件、終わったあとの受注：%d 件、重なった受注番号：%d 件"
            .formatted(
                placedNumbers.size(),
                saved.size(),
                placedNumbers.size() - placedNumbers.stream().distinct().count()));
    report.write("concurrent.md", "8 人の同時利用（NFR2.1、NFR2.4）");

    assertThat(failures).isEmpty();
    assertThat(placedNumbers).doesNotHaveDuplicates().isNotEmpty();
    assertThat(saved)
        .hasSize(PerfSeed.ORDERS + placedNumbers.size())
        .doesNotHaveDuplicates()
        .containsAll(placedNumbers);
    assertThat(report.times()).hasSize(10);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  @Test
  @DisplayName("登録のあるログイン名とない名前で、断るまでの時間の真ん中の値の差が、短いほうの 20% 以内になる（NFR5.4）")
  void hidesWhetherLoginNameExists() {
    StaffSeed.register(varDir, "hanako", "架空 花子");
    try (RunningApp _ = RunningApp.start(varDir, port)) {
      EntryClient client = new EntryClient(port);
      // 起動した直後の遅さが片方にだけ入らないように、数えない回を先に動かし、数える回は交互に動かす
      for (int time = 0; time < 5; time++) {
        rejectLogin(client, "hanako");
        rejectLogin(client, "nobody");
      }
      for (int time = 0; time < LOGIN_TIMES; time++) {
        for (String loginName : List.of("hanako", "nobody")) {
          Map<String, String> fields = loginFields(client, loginName);
          HttpResponse<String> response =
              report.measure(
                  loginName.equals("hanako") ? "登録のある名前" : "登録のない名前",
                  () -> client.post("/staff/login", fields));
          assertThat(response.body()).contains("ログイン名かパスワードが違います");
        }
      }
    }
    double known = report.median("登録のある名前").toNanos();
    double unknown = report.median("登録のない名前").toNanos();
    double difference = Math.abs(known - unknown) / Math.min(known, unknown);
    report.note("真ん中の値の差：短いほうの %.1f%%（目標 20%% 以内）".formatted(difference * 100));
    report.write("login.md", "ログインの時間の差（NFR5.4）");

    assertThat(report.times().values()).allMatch(times -> times.size() == LOGIN_TIMES);
    assertThat(difference).isLessThanOrEqualTo(0.2);
  }

  private Void repeat(CountDownLatch ready, Runnable work) throws InterruptedException {
    ready.countDown();
    ready.await();
    long end = System.nanoTime() + RUNNING_TIME.toNanos();
    while (System.nanoTime() < end) {
      work.run();
    }
    return null;
  }

  /** 新しい得意先として、C1 から C4 までを 1 回進む。 */
  private void order() {
    EntryClient client = new EntryClient(port);
    String bouquets = open("C1 花束を選ぶ", 200, () -> client.get("/")).body();
    Matcher bouquet = ORDER_ADDRESS.matcher(bouquets);
    if (!bouquet.find()) {
      failures.add("C1 に花束がない");
      return;
    }
    String address = bouquet.group();
    String entry = open("C2 注文の入力", 200, () -> client.get(address)).body();
    Map<String, String> entered =
        Map.of(
            "deliveryDate", today().plusDays(5).toString(),
            "recipientName", "見本 一郎",
            "recipientAddress", "架空県見本市 1-2-3",
            "recipientPhone", "000-0000-0000",
            "customerName", "見本 花子",
            "customerPhone", "000-0000-0001");
    String confirmation =
        open("C3 内容の確認", 200, () -> client.sendBack(entry, "/order/confirm", entered)).body();
    Matcher number =
        ORDER_NUMBER.matcher(
            open("C4 注文の確定", 200, () -> client.sendBack(confirmation, "/order/place", Map.of()))
                .body());
    if (number.find()) {
      placedNumbers.add(number.group(1));
    } else {
      failures.add("C4 に受注番号がない");
    }
  }

  /** 時間を測って操作し、答えの番号を確かめ、少し休む。 */
  private HttpResponse<String> open(
      String operation, int status, Supplier<HttpResponse<String>> request) {
    HttpResponse<String> response = report.measure(operation, request);
    if (response.statusCode() != status) {
      failures.add(operation + " " + response.statusCode());
    }
    try {
      Thread.sleep(PAUSE);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
    return response;
  }

  private static void rejectLogin(EntryClient client, String loginName) {
    assertThat(client.post("/staff/login", loginFields(client, loginName)).statusCode())
        .isEqualTo(200);
  }

  private static Map<String, String> loginFields(EntryClient client, String loginName) {
    return Map.of(
        "_csrf",
        client.csrf("/staff/login"),
        "loginName",
        loginName,
        "password",
        TestPasswords.random(16));
  }

  private static LocalDate today() {
    return LocalDate.now(ZoneId.of("Asia/Tokyo"));
  }

  /** スタッフ 1 人。ほかの人とは別の花材の、在庫と入荷予定を保存し、届いた花材を移す。 */
  private final class StaffMember {

    private static final String STOCK = "/staff/stock";

    private final EntryClient client = new EntryClient(port);
    private final String stockAddress;

    private StaffMember(String password, int person) {
      assertThat(client.login("hanako", password).statusCode()).isEqualTo(303);
      Matcher material = MATERIAL_ID.matcher(client.get(STOCK).body());
      for (int skipped = 0; skipped <= person; skipped++) {
        assertThat(material.find()).isTrue();
      }
      stockAddress = STOCK + "?materialId=" + material.group(1);
    }

    private void work() {
      open("S2 受注一覧", 200, () -> client.get("/staff/orders"));
      open("S3 在庫推移", 200, () -> client.get("/staff/projection"));
      String stock = client.get(stockAddress).body();
      Map<String, String> entered = Map.of("arrivedOn", today().toString(), "quantity", "100");
      open("在庫の保存", 200, () -> client.sendBack(stock, STOCK, entered));
      saveArrivals(open("S4 在庫と入荷予定", 200, () -> client.get(stockAddress)).body());
      receiveArrival(client.get(stockAddress).body());
    }

    /** 今の予定に 1 行足して保存する。次の「入荷した」で減る分を補う。 */
    private void saveArrivals(String page) {
      List<String> fields = new ArrayList<>(versions(page));
      List<String> ids = EntryClient.hiddenValues(page, "openedArrivalId");
      List<String> dates = EntryClient.hiddenValues(page, "openedExpectedOn");
      List<String> quantities = EntryClient.hiddenValues(page, "openedArrivalQuantity");
      for (int row = 0; row < ids.size(); row++) {
        addRow(fields, ids.get(row), dates.get(row), quantities.get(row));
      }
      addRow(fields, "", today().plusDays(6).toString(), "10");
      send("入荷予定の保存", STOCK + "/arrivals", page, fields, "入荷予定を保存しました");
    }

    /** いちばん上の予定を、今日届いたものとして移す。在庫は今日入力したので、答えも送る。 */
    private void receiveArrival(String page) {
      List<String> fields = new ArrayList<>(versions(page));
      Collections.addAll(
          fields,
          "receivedArrivalId",
          EntryClient.hiddenValues(page, "openedArrivalId").getFirst(),
          "receivedOn",
          today().toString(),
          "receivedQuantity",
          "10",
          "alreadyCounted",
          "no");
      send("入荷した", STOCK + "/arrivals/receive", page, fields, "10 本を在庫に移しました");
    }

    private void send(
        String operation, String address, String page, List<String> fields, String notice) {
      String csrf = EntryClient.csrfIn(page);
      HttpResponse<String> response =
          open(
              operation,
              200,
              () -> client.postInOrder(address, csrf, fields.toArray(String[]::new)));
      if (response.statusCode() == 409) {
        conflicts.add(operation);
      } else if (!response.body().contains(notice)) {
        failures.add(operation + " の知らせがない");
      }
    }

    private static void addRow(List<String> fields, String id, String date, String quantity) {
      Collections.addAll(fields, "arrivalId", id, "expectedOn", date, "arrivalQuantity", quantity);
    }

    private static List<String> versions(String page) {
      Map<String, String> hidden = EntryClient.hiddenFields(page);
      return Stream.of("materialId", "version", "arrivalVersion")
          .flatMap(name -> Stream.of(name, hidden.get(name)))
          .toList();
    }
  }
}
