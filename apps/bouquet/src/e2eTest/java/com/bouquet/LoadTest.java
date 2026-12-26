package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.net.http.HttpHeaders;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 20 人が同時に使うときの速さを測ります（NFR1.20、NFR1.27、NFR1.33、NFR1.41、NFR1.46）。
 *
 * <p>受注 9,000 件（1 日 100 件を 90 日分）、単品 200 件、花束 100 件がある状態で、20
 * 人が同時に、注文（U4）、在庫の表示と保存（U5）、グラフ入りの在庫推移（U6、U9）、電話注文の登録（U8）、 受注一覧（U4）を、30 回温めた後に 60 秒以上くり返します。本物の
 * HTTP で、アプリが応答を返し終えるまでの時間を測り、全体と画面ごとに、小さい順で 95 番目が 2 秒以内であることを確かめます。ブラウザーの描画の時間は含みません。ふだんのテストと CI
 * では動かしません。
 *
 * <p>名前や電話番号は、すべて例用の値です。
 */
@Tag("speed")
class LoadTest extends DatabaseTest {

  private static final int USERS = 20;
  private static final int WARM_UP_ROUNDS = 30;
  private static final int MEASURE_SECONDS = 60;
  private static final double LIMIT_MS = 2000;
  private static final int ITEMS = 200;
  private static final int BOUQUETS = 100;
  private static final int ORDERS = 9_000;
  private static final int STOCKED_ITEMS = 20;
  private static final List<String> STOCK_FIELDS =
      List.of(
          "version",
          "countedOn",
          "lotArrivedOn",
          "lotQuantity",
          "arrivalId",
          "arrivalDate",
          "arrivalQuantity");

  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  @BeforeEach
  void データを入れる() {
    jdbc.update(
        """
        insert into catalog.item
          (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
        select '単品 ' || n, 5, 10, 2, 'A 生花' from generate_series(1, ?) n
        """,
        ITEMS);
    jdbc.update(
        """
        insert into catalog.bouquet (name, price, sale_status)
        select '花束 ' || n, 3000 + n, 'ON_SALE' from generate_series(1, ?) n
        """,
        BOUQUETS);
    jdbc.update(
        """
        insert into catalog.bouquet_component (bouquet_id, line_no, item_id, quantity)
        select b, n, 1 + (b + n) %% %1$d, 10
        from generate_series(1, %2$d) b, generate_series(0, 49) n where n < 5 or b = %2$d
        """
            .formatted(ITEMS, BOUQUETS));
    accounts.customer("例 背景", "background@example.com");
    shop.ordersAcrossDays(ORDERS);
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        select n, date '2026-12-21', 1, ?, 1, '例 花子' from generate_series(1, ?) n
        """,
        TestClock.DEFAULT_NOW,
        STOCKED_ITEMS);
    jdbc.update(
        """
        insert into inventory.stock_lot (item_id, arrived_on, quantity)
        select i, date '2026-12-21' - n, case when n <= 3 then 10 else 0 end
        from generate_series(1, ?) i, generate_series(1, 50) n
        """,
        STOCKED_ITEMS);
    jdbc.update(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        select i, date '2026-12-21' + n, 5 from generate_series(1, ?) i, generate_series(0, 49) n
        """,
        STOCKED_ITEMS);
  }

  // ---- 判定の式：わざと遅くした処理で、失敗することを確かめます ----

  @Test
  void 判定の式は_95_番目が_2_秒を超えると失敗する() {
    assertThat(statsOf(durations(94, 10, 6, 2500)).within(LIMIT_MS)).isFalse();
    assertThat(statsOf(durations(95, 10, 5, 2500)).within(LIMIT_MS)).isTrue();
    assertThat(statsOf(durations(94, 10, 6, 2500)).p95()).isEqualTo(2500);
  }

  @Test
  void 判定の式は_誤りがあると失敗する() {
    List<Sample> samples = new ArrayList<>(durations(100, 10, 0, 0));
    samples.add(new Sample("誤り", 10, false));
    assertThat(statsOf(samples).within(LIMIT_MS)).isFalse();
  }

  @Test
  void わざと遅くした処理を測ると_判定が失敗する() throws Exception {
    Queue<Sample> samples =
        run(
            3,
            1,
            0,
            (user, probe) ->
                probe.time(
                    "遅い処理",
                    () -> {
                      sleep(2100);
                      return null;
                    },
                    page -> true));

    assertThat(statsOf(List.copyOf(samples)).within(LIMIT_MS)).isFalse();
    assertThat(samples).hasSize(3);
  }

  // ---- 本物の画面を、20 人で測ります ----

  @Test
  void _20_人が同時に使っても_画面と保存の_95_番目が_2_秒以内() throws Exception {
    List<User> users = new ArrayList<>();
    for (int i = 0; i < USERS; i++) {
      users.add(
          new User(
              i,
              new HttpBrowser(port)
                  .withSession(
                      accounts.loggedInCustomer("例 太郎 " + i, "load-" + i + "@example.com")),
              new HttpBrowser(port)
                  .withSession(accounts.loggedInStaff(Role.ORDER_CLERK, Role.PURCHASER))));
    }
    // 測る前に、グラフが出る状態であることを確かめます。出ていなければ、速さの数字に意味がない
    assertThat(users.get(0).staff().get("/staff/projection?itemId=1").body()).contains("<svg");

    Queue<Sample> samples =
        run(USERS, WARM_UP_ROUNDS, MEASURE_SECONDS, (user, probe) -> round(users.get(user), probe));

    report(List.copyOf(samples));
  }

  private void round(User user, Probe probe) {
    long bouquetId = 1 + user.number() % BOUQUETS;
    long itemId = 1 + user.number() % STOCKED_ITEMS;
    placeWebOrder(user, probe, bouquetId);
    saveStock(user, probe, itemId);
    probe.time(
        "S-07 在庫推移（グラフ入り）",
        () -> user.staff().get("/staff/projection?itemId=" + itemId),
        page -> page.status() == 200 && page.body().contains("<svg"));
    placePhoneOrder(user, probe, bouquetId);
    probe.time("S-03 受注一覧", () -> user.staff().get("/staff/orders"), page -> page.status() == 200);
  }

  private void placeWebOrder(User user, Probe probe, long bouquetId) {
    HttpBrowser customer = user.customer();
    String[] entry = TestShop.orderEntry(bouquetId);
    probe.time(
        "S-02a 注文の入力",
        () -> customer.get("/orders/new?bouquetId=" + bouquetId),
        page -> page.status() == 200);
    Page confirmation =
        probe.time(
            "S-02b 内容の確認へ進む",
            () -> customer.post("/orders/confirm?bouquetId=" + bouquetId, entry),
            page -> page.status() == 200 && !page.body().isEmpty());
    String key = valueOf(confirmation, "submissionKey");
    String[] placing = Arrays.copyOf(entry, entry.length + 4);
    placing[entry.length] = "submissionKey";
    placing[entry.length + 1] = key;
    placing[entry.length + 2] = "shownBouquet";
    placing[entry.length + 3] = "花束 " + bouquetId;
    Page placed =
        probe.time(
            "S-02c 注文を確定する",
            () -> customer.post("/orders", placing),
            page -> page.status() == 302 && page.location().startsWith("/orders/"));
    probe.time("S-02c 注文の完了", () -> customer.get(placed.location()), page -> page.status() == 200);
  }

  private void saveStock(User user, Probe probe, long itemId) {
    HttpBrowser staff = user.staff();
    Page form =
        probe.time(
            "S-06 在庫の入力",
            () -> staff.get("/staff/inventory/" + itemId),
            page -> page.status() == 200);
    probe.time("S-06 単品の一覧", () -> staff.get("/staff/inventory"), page -> page.status() == 200);
    String[] values = stockInputs(form.body());
    probe.time(
        "S-06 在庫を保存する（50 行、50 件）",
        () -> staff.post("/staff/inventory/" + itemId, values),
        page -> page.status() == 302 && page.location().contains("saved"));
  }

  private void placePhoneOrder(User user, Probe probe, long bouquetId) {
    HttpBrowser staff = user.staff();
    Page opened =
        probe.time(
            "S-12 電話注文を開く", () -> staff.get("/staff/orders/phone"), page -> page.status() == 200);
    String key = valueOf(opened, "submissionKey");
    String[] entry = {
      "submissionKey", key,
      "orderer.name", "例 電話子",
      "orderer.phone", "000-0000-0101",
      "bouquetId", String.valueOf(bouquetId),
      "deliveryDate", "2026-12-25",
      "recipientName", "例 花子",
      "recipientAddress", "東京都例区例町 1-2-3",
      "recipientPhone", "000-0000-0002",
      "message", "ひみつのお祝い"
    };
    probe.time(
        "S-12 電話注文を登録する",
        () -> staff.post("/staff/orders/phone", entry),
        page -> page.status() == 302 && page.location().startsWith("/staff/orders/"));
  }

  /** 画面の隠れた欄の値です。画面が開けなかったときは空の文字にして、次の操作を誤りとして数えます。 */
  private static String valueOf(Page page, String name) {
    try {
      return page.field(name);
    } catch (IllegalStateException e) {
      return "";
    }
  }

  /** 開いた画面の入力欄を、そのまま送る形にします。ひな形（template）の中の空の行は除きます。 */
  private static String[] stockInputs(String html) {
    String shown = html.replaceAll("(?s)<template.*?</template>", "");
    List<String> pairs = new ArrayList<>();
    Matcher input = Pattern.compile("<input\\b[^>]*>").matcher(shown);
    while (input.find()) {
      String tag = input.group();
      Matcher name = Pattern.compile("\\bname=\"([^\"]*)\"").matcher(tag);
      if (name.find() && STOCK_FIELDS.contains(name.group(1))) {
        Matcher value = Pattern.compile("\\bvalue=\"([^\"]*)\"").matcher(tag);
        pairs.add(name.group(1));
        pairs.add(value.find() ? value.group(1) : "");
      }
    }
    return pairs.toArray(String[]::new);
  }

  // ---- 20 人を同時に動かし、時間を集める仕組み ----

  /** 全員をいっせいに始め、温めの回を終えた後、決めた秒数の間、くり返します。測った記録を返します。 */
  private static Queue<Sample> run(int users, int warmUpRounds, int seconds, Round round)
      throws InterruptedException, ExecutionException {
    Queue<Sample> samples = new ConcurrentLinkedQueue<>();
    long[] endAt = new long[1];
    CyclicBarrier startLine = new CyclicBarrier(users);
    CyclicBarrier measuring =
        new CyclicBarrier(users, () -> endAt[0] = System.nanoTime() + seconds * 1_000_000_000L);
    try (ExecutorService executor = Executors.newFixedThreadPool(users)) {
      List<Future<?>> done = new ArrayList<>();
      for (int i = 0; i < users; i++) {
        int user = i;
        done.add(
            executor.submit(() -> {
              startLine.await();
              Probe warmUp = new Probe(new ConcurrentLinkedQueue<>());
              for (int r = 0; r < warmUpRounds; r++) {
                round.run(user, warmUp);
              }
              measuring.await();
              Probe probe = new Probe(samples);
              do {
                round.run(user, probe);
              } while (System.nanoTime() < endAt[0]);
              return null;
            }));
      }
      for (Future<?> future : done) {
        future.get();
      }
    }
    return samples;
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  @FunctionalInterface
  private interface Round {
    void run(int user, Probe probe);
  }

  private record User(int number, HttpBrowser customer, HttpBrowser staff) {}

  /** 1 つの操作にかかった時間を、操作の名前をつけて集めます。想定した答えでなければ、誤りとして数えます。 */
  private record Probe(Queue<Sample> samples) {

    private static final Page NOTHING =
        new Page(0, HttpHeaders.of(Map.of(), (name, value) -> true), "");

    Page time(String screen, Supplier<Page> operation, Predicate<Page> expected) {
      long start = System.nanoTime();
      Page page = NOTHING;
      boolean ok;
      try {
        page = operation.get();
        ok = expected.test(page);
      } catch (RuntimeException e) {
        ok = false;
      }
      samples.add(new Sample(screen, (System.nanoTime() - start) / 1_000_000.0, ok));
      return page;
    }
  }

  /** 1 回の操作の記録です。画面の名前、かかった時間、想定した答えだったかどうかです。 */
  record Sample(String screen, double millis, boolean ok) {}

  /** 時間の並びのまとめです。95 番目は、小さい順に並べたときの、全体の 95% の位置の値です。 */
  record Stats(int count, int errors, double median, double p95, double max) {

    boolean within(double limitMillis) {
      return errors == 0 && p95 <= limitMillis;
    }

    double errorRate() {
      return count == 0 ? 0 : (double) errors / count;
    }
  }

  static Stats statsOf(List<Sample> samples) {
    double[] sorted = samples.stream().mapToDouble(Sample::millis).sorted().toArray();
    int n = sorted.length;
    int errors = (int) samples.stream().filter(sample -> !sample.ok()).count();
    return new Stats(
        n, errors, sorted[(n + 1) / 2 - 1], sorted[(int) Math.ceil(n * 0.95) - 1], sorted[n - 1]);
  }

  private static List<Sample> durations(int fast, double fastMillis, int slow, double slowMillis) {
    List<Sample> samples = new ArrayList<>();
    for (int i = 0; i < fast; i++) {
      samples.add(new Sample("速い", fastMillis, true));
    }
    for (int i = 0; i < slow; i++) {
      samples.add(new Sample("遅い", slowMillis, true));
    }
    return samples;
  }

  private static void report(List<Sample> samples) {
    SoftAssertions softly = new SoftAssertions();
    Map<String, List<Sample>> byScreen = new TreeMap<>();
    samples.forEach(
        sample -> byScreen.computeIfAbsent(sample.screen(), _ -> new ArrayList<>()).add(sample));
    byScreen.forEach((screen, list) -> {
      Stats stats = statsOf(list);
      print("負荷 | " + screen, stats);
      softly.assertThat(stats.p95()).as(screen + " の 95 番目（ミリ秒）").isLessThanOrEqualTo(LIMIT_MS);
      softly.assertThat(stats.errors()).as(screen + " の誤り").isZero();
    });
    Stats all = statsOf(samples);
    print("負荷 | 全体（" + USERS + " 人、" + MEASURE_SECONDS + " 秒以上）", all);
    System.out.printf("負荷 | 全体の 1 秒あたりの操作 | %.1f 件%n", all.count() / (double) MEASURE_SECONDS);
    softly.assertThat(all.within(LIMIT_MS)).as("全体の判定").isTrue();
    softly.assertAll();
  }

  private static void print(String name, Stats stats) {
    System.out.printf(
        "%s | 件数 %d | 中央 %.0f ms | 95 番目 %.0f ms | 最大 %.0f ms | 誤り %d 件（%.2f%%）%n",
        name,
        stats.count(),
        stats.median(),
        stats.p95(),
        stats.max(),
        stats.errors(),
        stats.errorRate() * 100);
  }
}
