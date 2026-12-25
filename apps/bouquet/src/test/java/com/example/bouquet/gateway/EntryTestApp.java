package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.bootstrap.BouquetApplication;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.ordering.infrastructure.BreakableOrders;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.BreakableCatalog;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.PhotoSeats;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffui.BreakablePendingPhotos;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.ModelAndView;

/** 入り口の試験の土台。本物のアプリを、一時のフォルダーと空いている番号で動かす。 */
@SpringBootTest(
    classes = {BouquetApplication.class, EntryTestApp.Probes.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class EntryTestApp {

  static final Path VAR_DIR = temporaryFolder();

  /** アプリが時計を読んだ回数。 */
  static final AtomicInteger CLOCK_READS = new AtomicInteger();

  @LocalServerPort int port;
  @Autowired StaffAccess staffAccess;
  @Autowired ProductCatalog catalog;
  @Autowired Ordering ordering;
  @Autowired JdbcClient database;

  EntryClient newClient() {
    return new EntryClient(port);
  }

  /** 新しいスタッフを登録し、そのパスワードを返す。 */
  String registerStaff(String loginName) {
    String password = TestPasswords.random(16);
    staffAccess.registerStaff(
        loginName,
        "架空 " + loginName,
        SecretText.of(password),
        OffsetDateTime.parse("2026-12-19T12:00:00+09:00"));
    return password;
  }

  /** 花材を登録し、その番号を返す。 */
  String registerMaterial(String name) {
    CatalogSaveResult<MaterialView> result = catalog.registerMaterial(name, "5");
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<MaterialView>) result).item().materialId();
  }

  /** 花材 1 種類でできた、「出す」の花束を登録し、その番号を返す。価格は 5,500 円。 */
  String registerBouquet(String name, String quantity) {
    BouquetInput.Line line = new BouquetInput.Line(registerMaterial(name + "の花材"), quantity);
    CatalogSaveResult<BouquetView> result =
        catalog.registerBouquet(new BouquetInput(name, "5500", List.of(line), true));
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<BouquetView>) result).item().bouquetId();
  }

  /** 決めた日に出荷する注文を、決めた日時に受け付けたことにして確定し、受注番号を返す。届け日は出荷日の翌日。 */
  String placeOrder(String bouquetId, LocalDate shippingDate, OffsetDateTime now) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            shippingDate.plusDays(1).toString(),
            new OrderInput.RecipientInput("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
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

  /** 保存先から読めない故障の代わりに、表の名前を変えている間に、操作を動かす。 */
  <T> T whileMissing(String table, Supplier<T> operation) {
    database.sql("ALTER TABLE " + table + " RENAME TO hidden_table").update();
    try {
      return operation.get();
    } finally {
      database.sql("ALTER TABLE hidden_table RENAME TO " + table).update();
    }
  }

  /** 決めた列が 13 の行だけを保存先が断る間に、操作を動かす。ほかの試験が残した 13 の行は調べない。 */
  <T> T whileRejecting13(String table, String column, Supplier<T> operation) {
    String alter = "ALTER TABLE " + table;
    database.sql(alter + " ADD CONSTRAINT reject_13 CHECK (" + column + " <> 13) NOCHECK").update();
    try {
      return operation.get();
    } finally {
      database.sql(alter + " DROP CONSTRAINT reject_13").update();
    }
  }

  /** 移り先のアドレス。PC の中の、どのアプリかを示す部分は除く。 */
  static String location(HttpResponse<String> response) {
    return response.headers().firstValue("Location").orElse("").replaceFirst("^http://[^/]+", "");
  }

  static String log() {
    try {
      return Files.readString(VAR_DIR.resolve("log").resolve("bouquet.log"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path temporaryFolder() {
    try {
      Path folder = Files.createTempDirectory(Path.of("target"), "entry-").toAbsolutePath();
      // 記録の置き場所は起動のいちばん初めに決まるので、試験の設定ではなく、その前に渡す
      System.setProperty("bouquet.var-dir", folder.toString());
      return folder;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** 得意先の画面の代わり。ログインなしで開ける一覧に、試験のときだけ足す。 */
  @TestConfiguration
  static class Probes {

    @Bean
    @Primary
    PublicAddresses addressesWithProbes() {
      List<String> addresses = new ArrayList<>(PublicAddresses.ALL);
      addresses.add("/probe/open/**");
      return new PublicAddresses(addresses);
    }

    @Bean
    @Primary
    JapanClock countedClock() {
      return new JapanClock(new CountedClock(Clock.systemUTC()).withZone(ZoneOffset.UTC));
    }

    @Bean
    @Primary
    SteppedMonotonicClock steppedMonotonicClock() {
      return new SteppedMonotonicClock();
    }

    @Bean
    @Primary
    BreakablePendingPhotos breakablePendingPhotos() {
      return new BreakablePendingPhotos();
    }

    @Bean
    @Primary
    BreakableOrders breakableOrders(JdbcClient client) {
      return new BreakableOrders(client);
    }

    @Bean
    @Primary
    BreakableCatalog breakableCatalog(
        MaterialRepository materials,
        BouquetRepository bouquets,
        PhotoSeats seats,
        PlatformTransactionManager transactionManager) {
      return new BreakableCatalog(materials, bouquets, seats, transactionManager);
    }
  }

  /** 写真の預かりが故障する間に、操作を動かす。 */
  <T> T whilePhotoHoldingBreaks(Supplier<T> operation) {
    return whileSet(BreakablePendingPhotos.BROKEN, operation);
  }

  /** 受注の保存が故障する間に、操作を動かす（RD36）。 */
  <T> T whileOrderSavingBreaks(Supplier<T> operation) {
    return whileSet(BreakableOrders.BROKEN, operation);
  }

  /** 受注の保存の前に待たせる間に、操作を動かす（RD36、OD10）。 */
  <T> T whileOrderSavingWaits(Duration wait, Supplier<T> operation) {
    BreakableOrders.DELAY.set(wait);
    try {
      return operation.get();
    } finally {
      BreakableOrders.DELAY.set(Duration.ZERO);
    }
  }

  /** 「出す」の花束の一覧を読めない間に、操作を動かす（RD36）。 */
  <T> T whileBouquetListBreaks(Supplier<T> operation) {
    return whileSet(BreakableCatalog.LIST_BROKEN, operation);
  }

  /** 花束を 1 つ読めない間に、操作を動かす（RD36）。 */
  <T> T whileBouquetReadingBreaks(Supplier<T> operation) {
    return whileSet(BreakableCatalog.GET_BROKEN, operation);
  }

  /** 受注の一覧を読めない間に、操作を動かす（RD43）。 */
  <T> T whileOrderListBreaks(Supplier<T> operation) {
    return whileSet(BreakableOrders.LIST_BROKEN, operation);
  }

  /** 受注 1 件を読めない間に、操作を動かす（RD43）。 */
  <T> T whileOrderReadingBreaks(Supplier<T> operation) {
    return whileSet(BreakableOrders.FIND_BROKEN, operation);
  }

  /** 受注の取り消しが故障する間に、操作を動かす（RD69）。 */
  <T> T whileOrderCancelBreaks(Supplier<T> operation) {
    return whileSet(BreakableOrders.CANCEL_BROKEN, operation);
  }

  /** 受注の状態の読み直しが故障する間に、操作を動かす（RD69）。 */
  <T> T whileOrderStateBreaks(Supplier<T> operation) {
    return whileSet(BreakableOrders.STATE_BROKEN, operation);
  }

  /** 花材の一覧を読めない間に、操作を動かす（RD43）。 */
  <T> T whileMaterialListBreaks(Supplier<T> operation) {
    return whileSet(BreakableCatalog.MATERIALS_BROKEN, operation);
  }

  private static <T> T whileSet(AtomicBoolean broken, Supplier<T> operation) {
    broken.set(true);
    try {
      return operation.get();
    } finally {
      broken.set(false);
    }
  }

  /** 時計が決まった時刻を返す間に、操作を動かす（日付の境目の試験。RD39）。 */
  <T> T at(OffsetDateTime when, Supplier<T> operation) {
    FIXED_INSTANT.set(when.toInstant());
    try {
      return operation.get();
    } finally {
      FIXED_INSTANT.set(null);
    }
  }

  /**
   * 試験の方法の間ずっと、時計を決まった時刻にする。止めるときは {@link #releaseClock} を呼ぶ。今日以降の受注を残すと U1 の一覧の試験（全件が 1
   * ページに収まる前提）を崩すので、過去の時刻で受注を入れて操作する試験に使う（U9 の Q18）。
   */
  void fixClock(OffsetDateTime when) {
    FIXED_INSTANT.set(when.toInstant());
  }

  /** {@link #fixClock} で決めた時刻をやめ、時計を元に戻す。 */
  void releaseClock() {
    FIXED_INSTANT.set(null);
  }

  /** 決まっていれば、時計はこの時刻を返す。 */
  private static final AtomicReference<Instant> FIXED_INSTANT = new AtomicReference<>();

  /** 読んだ回数を数える時計。 */
  private record CountedClock(Clock clock) implements InstantSource {

    @Override
    public Instant instant() {
      CLOCK_READS.incrementAndGet();
      Instant fixed = FIXED_INSTANT.get();
      return fixed == null ? clock.instant() : fixed;
    }
  }

  /** 試験だけの受け付け。アプリと同じまとまりにあるので、部品として自動で見つかる。 */
  @RestController
  static class ProbeController {

    private final JdbcClient database;

    ProbeController(JdbcClient database) {
      this.database = database;
    }

    @PostMapping("/probe/open/form")
    String receiveForm(@RequestParam String text) {
      return "受け取った文字の数=" + text.length();
    }

    /** 保存先の故障。H2 が作る例外の文には、渡した値が入る。 */
    @GetMapping("/probe/open/fault")
    String breakStorage(@RequestParam String text) {
      return database
          .sql("SELECT CAST(:text AS INT)")
          .param("text", text)
          .query(String.class)
          .single();
    }

    /** 共通の部品を並べた、試験だけの画面。誤りは、欄の番号と直し方の組で渡す。 */
    @GetMapping("/probe/open/parts")
    ModelAndView showParts() {
      Map<String, String> errors = new LinkedHashMap<>();
      errors.put("first", "1 つめの欄を入力してください");
      errors.put("second", "2 つめの欄を入力してください");
      return new ModelAndView("probe/parts", Map.of("errors", errors));
    }

    @GetMapping("/probe/forgotten")
    String forgottenAddress() {
      return "一覧に書き忘れた画面の中身";
    }
  }
}
