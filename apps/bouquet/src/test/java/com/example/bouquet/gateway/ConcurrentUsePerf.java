package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfPhotos;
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
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.util.HtmlUtils;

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

  /** 時間の差を測るときに、数えずに先に動かす回の数。 */
  private static final int WARM_UP = 5;

  private static final String MONTH = "S3 在庫推移（30 日間）";
  private static final String CHOOSE_PHOTO = "写真を選ぶ（5 MB 近く、プログレッシブでない 1,200 万画素の JPEG）";
  private static final String SAVE_BOUQUET = "花束の保存（預かった写真を付ける）";
  private static final Pattern EDIT_ADDRESS =
      Pattern.compile("href=\"(/staff/bouquets\\?edit=[0-9a-f-]+)\"");
  private static final Pattern DETAIL_ADDRESS =
      Pattern.compile("href=\"(/staff/orders\\?order=A-[0-9]+)\"");
  private static final Pattern PENDING_ID =
      Pattern.compile("name=\"pendingPhotoId\" value=\"([0-9a-f]{32})\"");
  private static final Pattern SELECTED_MATERIAL =
      Pattern.compile("<option value=\"([0-9a-f-]{36})\" selected=\"selected\"");
  private static final Pattern QUANTITY =
      Pattern.compile("name=\"quantity\"[^>]*value=\"([0-9]*)\"");
  private static final Pattern NAME =
      Pattern.compile("id=\"name\" name=\"name\"[^>]*value=\"([^\"]*)\"");

  private static final Pattern SENT_PRICE = Pattern.compile("name=\"price\" value=\"[0-9]+\"");
  private static final Pattern ORDER_ADDRESS = Pattern.compile("/order\\?bouquetId=[0-9a-f-]+");
  private static final Pattern ORDER_NUMBER =
      Pattern.compile("data-testid=\"order-number\">(A-[0-9]+)<");
  private static final Pattern MATERIAL_ID = Pattern.compile("<option value=\"([0-9a-f-]+)\"");

  private static final String PHONE_NEW = "/staff/phone-orders/new";
  private static final String PHONE_OPEN = "S7 電話の注文を開く";
  private static final String PHONE_CHECK = "S7 確認";
  private static final String PHONE_PLACE = "S7 受け付け";
  private static final Pattern PHONE_BOUQUET =
      Pattern.compile("<option value=\"([0-9a-f-]{36})\"[^>]*>[^<]*（税込");
  private static final Pattern PHONE_MOVED =
      Pattern.compile("order=(A-[0-9]+)&phoneOrder=(?:placed|resent)");

  private static final String CANCEL_OPEN = "S2 取り消す受注を開く";
  private static final String CANCEL_CHECK = "S2 この受注を取り消す";
  private static final String CANCEL_DONE = "S2 はい、取り消す";
  private static final String CANCEL_CHECK_ADDRESS = "/staff/orders/cancel-check";

  @TempDir Path varDir;

  private final PerfReport report = new PerfReport();
  private final int port = RunningApp.freePort();
  private final ConcurrentLinkedQueue<String> placedNumbers = new ConcurrentLinkedQueue<>();
  private final ConcurrentLinkedQueue<String> failures = new ConcurrentLinkedQueue<>();

  /** 先の変更として断られた操作。1 人ずつ別の花材を使うので、起きないはずである。失敗にも数える。 */
  private final ConcurrentLinkedQueue<String> conflicts = new ConcurrentLinkedQueue<>();

  /** スタッフが、30 日間の在庫推移も開くか。 */
  private volatile boolean month;

  /** スタッフが、写真を選んで花束を保存するか（U3 の SC11、NFR2.8）。 */
  private volatile boolean photos;

  /** スタッフが、S2 の範囲、絞り込み、ページ、内容を使うか（U5 の SC14）。 */
  private volatile boolean orderDesk;

  /** スタッフが、S7 で電話の注文を受け付けるか（U8 の SC19、NFR2.22）。 */
  private volatile boolean phoneOrders;

  /** S7 で受け付けた受注の番号。placedNumbers にも入れる。 */
  private final ConcurrentLinkedQueue<String> phoneNumbers = new ConcurrentLinkedQueue<>();

  /** スタッフが、S7 で受け付けた受注を S2 で取り消すか（U9 の SC21、NFR2.24）。 */
  private volatile boolean cancelOrders;

  /** 移った先のアドレスが cancel=done だった受注の番号。 */
  private final ConcurrentLinkedQueue<String> cancelledNumbers = new ConcurrentLinkedQueue<>();

  @Test
  @DisplayName(
      "8 人が 1 分間同時に使い、スタッフ 3 人が写真を選んで花束を保存し、電話の注文を受け付けて取り消しても、操作ごとに 95% 以上が 2 秒以内で、メモリー不足と行き詰まり、故障と待ちすぎを含めて失敗はなく、受注番号は重ならず、経路が合い、取り消した数が合う（NFR2.1、NFR2.4、U3 の NFR2.8、U8 の NFR2.22、NFR2.23、U9 の NFR2.24、NFR2.25）")
  void servesEightPeople() throws Exception {
    PerfSeed.insert(varDir);
    long cancelledBefore = PerfSeed.cancelledCount(varDir);
    photos = true;
    orderDesk = true;
    phoneOrders = true;
    cancelOrders = true;
    serveEightPeople(
        "concurrent.md",
        "8 人の同時利用（NFR2.1、NFR2.4、U3 の NFR2.8、U5 の NFR2.15、U8 の NFR2.22、U9 の NFR2.24）");
    // U5 で、S2 の範囲の切り替え、絞り込み、ページの移動、内容を開くの 4 つを、U7 でログインまわりの 4 つを、
    // U8 で S7 を開く、確認、受け付けの 3 つを、U9 で S2 の取り消しの 3 つを足した
    assertThat(report.times())
        .hasSize(29)
        .containsKeys(
            CHOOSE_PHOTO,
            SAVE_BOUQUET,
            "ログイン",
            "延ばさない確かめ",
            PHONE_PLACE,
            CANCEL_OPEN,
            CANCEL_CHECK,
            CANCEL_DONE);
    assertThat(cancelledNumbers).isNotEmpty().doesNotHaveDuplicates();
    assertThat(PerfSeed.cancelledCount(varDir) - cancelledBefore)
        .as("cancelled に変わった数が、cancel=done の数と同じ")
        .isEqualTo(cancelledNumbers.size());
    assertThat(phoneNumbers).isNotEmpty();
    Map<String, String> channels = PerfSeed.orderChannels(varDir);
    phoneNumbers.forEach(number -> assertThat(channels).containsEntry(number, "phone"));
    placedNumbers.stream()
        .filter(number -> !phoneNumbers.contains(number))
        .forEach(number -> assertThat(channels).containsEntry(number, "web"));
    assertThat(channels.values().stream().filter("phone"::equals).count())
        .isEqualTo(PerfSeed.ORDERS / PerfSeed.PHONE_EVERY + phoneNumbers.size());
  }

  @Test
  @DisplayName(
      "在庫推移を測るデータで、スタッフが 30 日間の在庫推移も繰り返し開きながら 8 人が 1 分間同時に使っても、操作ごとに 95% 以上が 2 秒以内で、待ちすぎを含めて失敗がない（NFR2.6、NFR2.7、SC6）")
  void servesEightPeopleWithMonthProjection() throws Exception {
    PerfSeed.insertForProjection(varDir, 30);
    month = true;
    serveEightPeople("concurrent-projection.md", "在庫推移の 30 日間を含む、8 人の同時利用（NFR2.6、NFR2.7）");
    assertThat(report.times()).hasSize(18).containsKey(MONTH);
  }

  /** 得意先 5 人とスタッフ 3 人で 1 分間使い、失敗、受注番号、時間を確かめる。 */
  private void serveEightPeople(String fileName, String title) throws Exception {
    List<Map.Entry<String, String>> staff =
        List.copyOf(StaffSeed.registerMany(varDir, "staff", STAFF).entrySet());
    // 起動の手順（bouquet:start）と同じ、512 MB のメモリーで動かす（U4 の NFR2.12）
    try (RunningApp app = RunningApp.start(varDir, port, Map.of("JAVA_TOOL_OPTIONS", "-Xmx512m"));
        ExecutorService people = Executors.newFixedThreadPool(CUSTOMERS + STAFF)) {
      CountDownLatch ready = new CountDownLatch(CUSTOMERS + STAFF);
      List<Callable<Void>> work = new ArrayList<>();
      for (int person = 0; person < CUSTOMERS; person++) {
        work.add(() -> repeat(ready, this::order));
      }
      for (int person = 0; person < STAFF; person++) {
        Map.Entry<String, String> account = staff.get(person);
        StaffMember member = new StaffMember(account.getKey(), account.getValue(), person);
        work.add(() -> repeat(ready, member::work));
      }
      for (Future<Void> finished : people.invokeAll(work)) {
        finished.get();
      }
      // メモリー不足と、行き詰まり（H2 の待ちの輪）と、確定の故障と待ちすぎ（U8 の NFR2.22）を、動作の記録から探す
      String output = app.output();
      for (String fault :
          List.of(
              "OutOfMemoryError",
              "Deadlock",
              "deadlock",
              "op=placeOrder kind=fault",
              "op=cancelOrder kind=fault")) {
        if (output.contains(fault)) {
          failures.add("記録に " + fault);
        }
      }
      // 強制で止めると、すぐあとに開くデータのファイルが壊れていることがあるので、普通に終わらせてから開く（Q35）
      assertThat(app.stop()).as("アプリを普通に終わらせた").isZero();
    }
    List<String> saved = PerfSeed.orderNumbers(varDir);
    report.note("得意先 5 人とスタッフ 3 人が 1 分間。操作と操作の間は 1 秒。アプリは -Xmx512m");
    report.note("得意先は、確認のあと入力に戻って直し、確定を断られてから、もう一度確定する");
    report.note("失敗：%d 件（うち先の変更の断り：%d 件）".formatted(failures.size(), conflicts.size()));
    report.note(
        "受け付けた受注：%d 件、終わったあとの受注：%d 件、重なった受注番号：%d 件"
            .formatted(
                placedNumbers.size(),
                saved.size(),
                placedNumbers.size() - placedNumbers.stream().distinct().count()));
    report.write(fileName, title);

    assertThat(failures).isEmpty();
    assertThat(placedNumbers).doesNotHaveDuplicates().isNotEmpty();
    assertThat(saved)
        .hasSize(PerfSeed.ORDERS + placedNumbers.size())
        .doesNotHaveDuplicates()
        .containsAll(placedNumbers);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  @Test
  @DisplayName("登録のあるログイン名とない名前で、断るまでの時間の真ん中の値の差が、短いほうの 20% 以内になる（NFR5.4）")
  void hidesWhetherLoginNameExists() {
    // U7 から 5 回の誤りで止まるので、登録のある名前は 1 人 1 回、登録のない名前は回ごとに違う名前にする（Q11）
    Map<String, String> known = StaffSeed.registerMany(varDir, "known", WARM_UP + LOGIN_TIMES);
    measureRejections(
        List.of(
            new Rejection("登録のある名前", knownNames(known), _ -> TestPasswords.random(16)),
            new Rejection("登録のない名前", unknownNames("nobody"), _ -> TestPasswords.random(16))),
        "ログイン名かパスワードが違います");
    assertWithinTwentyPercent("login.md", "ログインの時間の差（NFR5.4）");
  }

  @Test
  @DisplayName(
      "断る理由（登録のない名前、パスワードだけが違う、利用を止めた人）で、断るまでの時間の真ん中の値の差が、どの組も短いほうの 20% 以内になる（NFR5.7、SD41）")
  void hidesWhyLoginIsRejected() {
    Map<String, String> mistyped = StaffSeed.registerMany(varDir, "typo", WARM_UP + LOGIN_TIMES);
    Map<String, String> disabled = StaffSeed.registerMany(varDir, "gone", WARM_UP + LOGIN_TIMES);
    disabled.keySet().forEach(loginName -> StaffSeed.disable(varDir, loginName));
    measureRejections(
        List.of(
            new Rejection("登録のない名前", unknownNames("nobody"), _ -> TestPasswords.random(16)),
            new Rejection("パスワードだけが違う", knownNames(mistyped), _ -> TestPasswords.random(16)),
            new Rejection("利用を止めた人（正しいパスワード）", knownNames(disabled), disabled::get)),
        "ログイン名かパスワードが違います");
    assertWithinTwentyPercent("login-rejected.md", "断る理由ごとのログインの時間の差（NFR5.7）");
  }

  @Test
  @DisplayName("止めている名前で、登録のある名前とない名前の、答えるまでの時間の真ん中の値の差が、短いほうの 20% 以内になる（NFR5.7、AC5.1.3）")
  void hidesWhetherSuspendedNameExists() {
    String password = StaffSeed.register(varDir, "held", "架空 止め");
    try (RunningApp _ = RunningApp.start(varDir, port)) {
      EntryClient client = new EntryClient(port);
      for (String loginName : List.of("held", "ghost")) {
        for (int time = 0; time < 5; time++) {
          rejectLogin(client, loginName);
        }
      }
      measureAlternately(
          client,
          List.of(
              new Rejection("止めている、登録のある名前", _ -> "held", _ -> password),
              new Rejection("止めている、登録のない名前", _ -> "ghost", _ -> TestPasswords.random(16))),
          "続けて誤ったため、しばらくログインできません");
    }
    assertWithinTwentyPercent("login-suspended.md", "止めている名前のログインの時間の差（NFR5.7）");
  }

  /** 断る場合ごとの、回の番号からログイン名とパスワードを決める方法。 */
  private record Rejection(
      String operation, IntFunction<String> loginName, UnaryOperator<String> password) {}

  private void measureRejections(List<Rejection> rejections, String expected) {
    try (RunningApp _ = RunningApp.start(varDir, port)) {
      measureAlternately(new EntryClient(port), rejections, expected);
    }
  }

  /** 起動した直後の遅さが 1 つにだけ入らないように、数えない回を先に動かし、数える回は順に交互に動かす。 */
  private void measureAlternately(EntryClient client, List<Rejection> rejections, String expected) {
    for (int time = 0; time < WARM_UP + LOGIN_TIMES; time++) {
      for (Rejection rejection : rejections) {
        String loginName = rejection.loginName().apply(time);
        Map<String, String> fields =
            loginFields(client, loginName, rejection.password().apply(loginName));
        Supplier<HttpResponse<String>> send = () -> client.post("/staff/login", fields);
        HttpResponse<String> response =
            time < WARM_UP ? send.get() : report.measure(rejection.operation(), send);
        assertThat(response.body()).contains(expected);
      }
    }
  }

  /** 測ったどの 2 つの組も、真ん中の値の差が短いほうの 20% 以内かを確かめ、結果を書く。 */
  private void assertWithinTwentyPercent(String fileName, String title) {
    List<String> operations = List.copyOf(report.times().keySet());
    double largest = 0;
    for (int first = 0; first < operations.size(); first++) {
      for (int second = first + 1; second < operations.size(); second++) {
        double one = report.median(operations.get(first)).toNanos();
        double other = report.median(operations.get(second)).toNanos();
        largest = Math.max(largest, Math.abs(one - other) / Math.min(one, other));
      }
    }
    report.note("いちばん大きい真ん中の値の差：短いほうの %.1f%%（目標 20%% 以内）".formatted(largest * 100));
    report.note("登録のある名前は 1 人 1 回ずつ、登録のない名前は回ごとに違う名前を使った（数えない回 %d 回を含む）".formatted(WARM_UP));
    report.write(fileName, title);

    assertThat(report.times().values()).allMatch(times -> times.size() == LOGIN_TIMES);
    assertThat(largest).isLessThanOrEqualTo(0.2);
  }

  private static IntFunction<String> knownNames(Map<String, String> staff) {
    List<String> names = List.copyOf(staff.keySet());
    return names::get;
  }

  private static IntFunction<String> unknownNames(String prefix) {
    return time -> prefix + "-" + time;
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
    String first =
        open("C3 内容の確認", 200, () -> client.sendBack(entry, "/order/confirm", entered)).body();
    // U4：戻って直し、確定を断られてから、新しい内容でもう一度確定する（SC12、NFR2.12）。
    // 断りは、確認したときと違う価格を送って起こす。スタッフが価格を直すと、ほかの得意先の答えまで変わるため
    String edited =
        open(
                "C2 戻る操作",
                200,
                () ->
                    client.sendBack(
                        formOf(first, "/order/edit"), "/order/edit", Map.of("purpose", "edit")))
            .body();
    String confirmation =
        open("C3 戻ったあとの確認", 200, () -> client.sendBack(edited, "/order/confirm", entered)).body();
    String refused =
        open(
                "確定の断り（quoteChanged）",
                409,
                () ->
                    client.sendBack(
                        SENT_PRICE
                            .matcher(formOf(confirmation, "/order/place"))
                            .replaceFirst("name=\"price\" value=\"1\""),
                        "/order/place",
                        Map.of()))
            .body();
    Matcher number =
        ORDER_NUMBER.matcher(
            open(
                    "C4 注文の確定",
                    200,
                    () ->
                        client.sendBack(formOf(refused, "/order/place"), "/order/place", Map.of()))
                .body());
    if (number.find()) {
      placedNumbers.add(number.group(1));
    } else {
      failures.add("C4 に受注番号がない");
    }
  }

  /** C3 の 2 つのフォームのうち、決めた送り先のフォームだけ。2 つとも同じ見えない欄を持つので、1 つだけを送る。 */
  private static String formOf(String page, String action) {
    Matcher form =
        Pattern.compile("(?s)<form[^>]*action=\"" + Pattern.quote(action) + "\".*?</form>")
            .matcher(page);
    return form.find() ? form.group() : page;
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
    return loginFields(client, loginName, TestPasswords.random(16));
  }

  private static Map<String, String> loginFields(
      EntryClient client, String loginName, String password) {
    return Map.of(
        "_csrf", client.csrf("/staff/login"), "loginName", loginName, "password", password);
  }

  private static LocalDate today() {
    return LocalDate.now(ZoneId.of("Asia/Tokyo"));
  }

  /** スタッフ 1 人。ほかの人とは別の花材の、在庫と入荷予定を保存し、届いた花材を移す。 */
  private final class StaffMember {

    private static final String STOCK = "/staff/stock";

    private final EntryClient client = new EntryClient(port);
    private final String stockAddress;
    private final String bouquetAddress;

    private final String loginName;
    private final String password;

    private StaffMember(String loginName, String password, int person) {
      this.loginName = loginName;
      this.password = password;
      assertThat(client.login(loginName, password).statusCode()).isEqualTo(303);
      Matcher material = MATERIAL_ID.matcher(client.get(STOCK).body());
      Matcher bouquet = EDIT_ADDRESS.matcher(client.get("/staff/bouquets").body());
      for (int skipped = 0; skipped <= person; skipped++) {
        assertThat(material.find()).isTrue();
        assertThat(bouquet.find()).isTrue();
      }
      stockAddress = STOCK + "?materialId=" + material.group(1);
      bouquetAddress = bouquet.group(1);
    }

    private void work() {
      String orders = open("S2 受注一覧", 200, () -> client.get("/staff/orders")).body();
      if (orderDesk) {
        useOrderDesk(orders);
      }
      open("S3 在庫推移", 200, () -> client.get("/staff/projection"));
      if (month) {
        open(MONTH, 200, () -> client.get("/staff/projection?days=30"));
      }
      String stock = client.get(stockAddress).body();
      Map<String, String> entered = Map.of("arrivedOn", today().toString(), "quantity", "100");
      open("在庫の保存", 200, () -> client.sendBack(stock, STOCK, entered));
      saveArrivals(open("S4 在庫と入荷予定", 200, () -> client.get(stockAddress)).body());
      receiveArrival(client.get(stockAddress).body());
      if (photos) {
        saveBouquetWithPhoto(client.get(bouquetAddress).body());
      }
      if (phoneOrders) {
        placePhoneOrder();
      }
      useSession();
    }

    /** S7 を開き、最初の花束で確認し、受け付ける（U8 の SC19）。受け付けの答えは S2 へ移す 303。 */
    private void placePhoneOrder() {
      String entry = open(PHONE_OPEN, 200, () -> client.get(PHONE_NEW)).body();
      Matcher bouquet = PHONE_BOUQUET.matcher(entry);
      if (!bouquet.find()) {
        failures.add("S7 に花束がない");
        return;
      }
      Map<String, String> entered =
          Map.of(
              "bouquetId", bouquet.group(1),
              "deliveryDate", today().plusDays(5).toString(),
              "recipientName", "見本 電話",
              "recipientAddress", "架空県見本市 4-5-6",
              "recipientPhone", "000-0000-0002",
              "customerName", "見本 受付",
              "customerPhone", "000-0000-0003");
      String confirmation =
          open(PHONE_CHECK, 200, () -> client.sendBack(entry, "/staff/phone-orders/check", entered))
              .body();
      HttpResponse<String> placed =
          open(
              PHONE_PLACE,
              303,
              () ->
                  client.sendBack(
                      formOf(confirmation, "/staff/phone-orders/place"),
                      "/staff/phone-orders/place",
                      Map.of()));
      Matcher number = PHONE_MOVED.matcher(placed.headers().firstValue("Location").orElse(""));
      if (!number.find()) {
        failures.add("S7 の受け付けの移る先に受注番号がない");
        return;
      }
      phoneNumbers.add(number.group(1));
      placedNumbers.add(number.group(1));
      if (cancelOrders) {
        cancel(number.group(1));
      }
    }

    /** S2 で受注を開き、「この受注を取り消す」で確かめ、「はい、取り消す」で取り消す（U9 の SC21）。受け付けたばかりの、この人だけの受注を使うので、回ごとに別の受注になる。 */
    private void cancel(String number) {
      String detail =
          open(CANCEL_OPEN, 200, () -> client.get("/staff/orders?order=" + number)).body();
      String checked =
          open(
                  CANCEL_CHECK,
                  200,
                  () ->
                      client.sendBack(
                          formOf(detail, CANCEL_CHECK_ADDRESS), CANCEL_CHECK_ADDRESS, Map.of()))
              .body();
      if (!checked.contains("data-testid=\"cancel-dialog\"")) {
        failures.add(CANCEL_CHECK + " で確認の窓が開かない");
        return;
      }
      HttpResponse<String> moved =
          open(
              CANCEL_DONE,
              303,
              () ->
                  client.sendBack(
                      formOf(checked, CANCEL_CHECK_ADDRESS), "/staff/orders/cancel", Map.of()));
      if (moved.headers().firstValue("Location").orElse("").endsWith("&cancel=done")) {
        cancelledNumbers.add(number);
      } else {
        failures.add(CANCEL_DONE + " の移る先が cancel=done でない");
      }
    }

    /** 「続けて使う」、延ばさない確かめ、ログアウト、もう一度のログイン（U7 の SC16、NFR2.19）。3 人は別の名前で同時にログインしている。 */
    private void useSession() {
      open("「続けて使う」", 204, () -> client.get("/staff/session"));
      HttpResponse<String> expiry =
          open("延ばさない確かめ", 200, () -> client.get("/staff/session/expiry"));
      if (!expiry.body().contains("\"active\"")) {
        failures.add("延ばさない確かめが active でない: " + expiry.body());
      }
      String csrf = client.csrf("/staff/orders");
      open("ログアウト", 303, () -> client.post("/staff/logout", Map.of("_csrf", csrf)));
      open("ログイン", 303, () -> client.login(loginName, password));
    }

    /** S2 の範囲の切り替え、絞り込み、ページの移動、内容を開く（U5 の SC14）。一部の入れ替えは、app.js が送るのと同じアドレスへの GET として送る。 */
    private void useOrderDesk(String orders) {
      open("S2 範囲の切り替え", 200, () -> client.get("/staff/orders?scope=past"));
      open("S2 絞り込み", 200, () -> client.get("/staff/orders?shippingDate=" + today().plusDays(1)));
      open("S2 ページの移動", 200, () -> client.get("/staff/orders?page=2"));
      Matcher number = DETAIL_ADDRESS.matcher(orders);
      if (number.find()) {
        open("S2 内容を開く", 200, () -> client.get(HtmlUtils.htmlUnescape(number.group(1))));
      } else {
        failures.add("S2 に受注番号のリンクがない");
      }
    }

    /** 1 人ずつ別の花束に、写真を預けてから、その写真を付けて保存する。 */
    private void saveBouquetWithPhoto(String page) {
      String csrf = EntryClient.csrfIn(page);
      HttpResponse<String> held =
          open(
              CHOOSE_PHOTO,
              200,
              () ->
                  client.postBytes(
                      "/staff/bouquets/photos",
                      PerfPhotos.normalJpeg(),
                      "X-XSRF-TOKEN",
                      csrf,
                      "X-Photo-Name",
                      "photo.jpg"));
      Matcher pending = PENDING_ID.matcher(held.body());
      if (!pending.find()) {
        failures.add(CHOOSE_PHOTO + " の預かりの番号がない");
        return;
      }
      List<String> fields = new ArrayList<>();
      Map<String, String> hidden = EntryClient.hiddenFields(page);
      for (String name : List.of("bouquetId", "version", "submissionKey")) {
        Collections.addAll(fields, name, hidden.get(name));
      }
      EntryClient.hiddenValues(page, "opened")
          .forEach(value -> Collections.addAll(fields, "opened", value));
      Matcher name = NAME.matcher(page);
      assertThat(name.find()).isTrue();
      Collections.addAll(
          fields,
          "photoChange",
          "replace",
          "pendingPhotoId",
          pending.group(1),
          "name",
          HtmlUtils.htmlUnescape(name.group(1)),
          "price",
          "5500",
          "photoDescription",
          "同時の利用で付けた架空の写真",
          "listed",
          "true");
      List<String> materials =
          SELECTED_MATERIAL.matcher(page).results().map(found -> found.group(1)).toList();
      List<String> quantities =
          QUANTITY.matcher(page).results().map(found -> found.group(1)).toList();
      for (int line = 0; line < materials.size(); line++) {
        Collections.addAll(
            fields, "materialId", materials.get(line), "quantity", quantities.get(line));
      }
      HttpResponse<String> saved =
          open(
              SAVE_BOUQUET,
              303,
              () -> client.postInOrder("/staff/bouquets", csrf, fields.toArray(String[]::new)));
      if (saved.statusCode() == 409) {
        conflicts.add(SAVE_BOUQUET);
      }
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
