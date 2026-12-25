package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection;
import com.example.bouquet.inventoryprojection.application.Projections;
import com.example.bouquet.ordering.application.CancelOutcome;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.OrderQuery;
import com.example.bouquet.ordering.application.OrderScope;
import com.example.bouquet.ordering.application.OrderStatus;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("作り直しのコマンド")
class ResetCommandTest {

  @TempDir Path varDir;

  private AnnotationConfigApplicationContext context;
  private JdbcClient client;
  private DatabaseSchema schema;
  private ProductCatalog catalog;

  @BeforeEach
  void openStorage() {
    context = StaffSeed.open(varDir, ResetConfiguration.class);
    client = context.getBean(JdbcClient.class);
    catalog = context.getBean(ProductCatalog.class);
    schema = new DatabaseSchema(client);
  }

  @AfterEach
  void closeStorage() {
    context.close();
  }

  @Test
  @Tag("u3")
  @DisplayName("対象の場所と消える件数を示し、「はい」なら、架空のデータだけの状態に作り直して、スタッフの登録を案内する（NFR13.1）")
  void rebuildsWhenConfirmed() {
    addOldData();
    FakeTerminal terminal = new FakeTerminal(true, "はい");

    assertThat(run(terminal)).isTrue();

    assertThat(terminal.questions).containsExactly("作り直しますか？ 進めるときは「はい」と打ってください: ");
    assertThat(terminal.shown)
        .containsExactly(
            "作り直すデータ: " + DatabaseFile.location(varDir) + ".mv.db",
            "今のデータ（花材 1 件、花束 0 件、受注 0 件、スタッフ 1 人と、その在庫とログイン）は、すべて消えます。",
            "架空のデータから作り直しました（花材 6 件、花束 4 件、受注 7 件）。",
            "スタッフも消えました。npx gulp bouquet:staff で登録してください。");
    assertThat(schema.count("staff_account")).isZero();
    assertThat(schema.count("orders")).isEqualTo(StaffSeed.SAMPLE_ORDERS);
    assertThat(catalog.listMaterials())
        .extracting(MaterialView::name)
        .containsExactly("カスミソウ", "バラ（赤）", "チューリップ", "ガーベラ", "ユリ（白）", "スイートピー");
    assertThatCode(schema::prepare).doesNotThrowAnyException();
  }

  @Test
  @Tag("u6")
  @DisplayName("架空のデータには、「出す」と「出さない」の花束があり、入力してある在庫の入荷日は動かした日までにある")
  void insertsUsableSampleData() {
    run(new FakeTerminal(true, "はい"));

    assertThat(catalog.listBouquets()).extracting(BouquetView::listed).contains(true, false);
    assertThat(catalog.listBouquets()).allSatisfy(b -> assertThat(b.recipe()).isNotEmpty());
    Inventory inventory = context.getBean(Inventory.class);
    List<LocalDate> arrivals =
        catalog.listMaterials().stream()
            .flatMap(material -> inventory.getStock(material.materialId()).stream())
            .map(StockView::lots)
            .flatMap(List::stream)
            .map(StockView.Lot::arrivedOn)
            .toList();
    LocalDate today = context.getBean(JapanClock.class).now().toLocalDate();
    assertThat(arrivals).contains(today).allMatch(arrivedOn -> !arrivedOn.isAfter(today));
  }

  @Test
  @Tag("u4")
  @DisplayName("架空のデータには、構成が複数行の「出す」の花束と、「出さない」の花束があり、形の番号は 6 のまま（RD39、NFR13.9）")
  void insertsBouquetsForWebOrder() {
    run(new FakeTerminal(true, "はい"));

    assertThat(catalog.listBouquets())
        .anySatisfy(bouquet -> {
          assertThat(bouquet.listed()).isTrue();
          assertThat(bouquet.recipe()).hasSizeGreaterThan(1);
        })
        .anySatisfy(bouquet -> assertThat(bouquet.listed()).isFalse());
    assertThat(DatabaseSchema.VERSION).isEqualTo(6);
  }

  @Test
  @Tag("u2")
  @DisplayName("架空の入荷予定には、確認待ちのもの、今日のもの、これからのもの、同じ日の 2 行がある（NFR13.3）")
  void insertsSampleArrivals() {
    run(new FakeTerminal(true, "はい"));

    Inventory inventory = context.getBean(Inventory.class);
    LocalDate today = context.getBean(JapanClock.class).now().toLocalDate();
    List<ArrivalPlanView> plans = inventory.listArrivalPlans();
    assertThat(plans.stream().flatMap(plan -> expectedDates(plan).stream()).toList())
        .contains(today)
        .anyMatch(date -> date.isBefore(today))
        .anyMatch(date -> date.isAfter(today));
    assertThat(plans)
        .map(ResetCommandTest::expectedDates)
        .anyMatch(dates -> Set.copyOf(dates).size() < dates.size());
  }

  private static List<LocalDate> expectedDates(ArrivalPlanView plan) {
    return plan.arrivals().stream().map(ArrivalPlanView.Arrival::expectedOn).toList();
  }

  @Test
  @DisplayName(
      "架空の受注は、画面からの注文と同じ決まりを通り、今日と明日に出荷するもの 4 件と、過去に出荷したもの 3 件がある。過去の 1 件はメールアドレスもメッセージもない。次の受注番号は続きになる（RD46）")
  void insertsSampleOrders() {
    run(new FakeTerminal(true, "はい"));

    LocalDate today = context.getBean(JapanClock.class).now().toLocalDate();
    List<LocalDate> deliveryDates =
        client
            .sql("SELECT delivery_date FROM orders ORDER BY order_number")
            .query(LocalDate.class)
            .list();
    assertThat(deliveryDates.subList(0, 4))
        .contains(today.plusDays(1), today.plusDays(2))
        .allMatch(date -> date.isAfter(today));
    assertThat(deliveryDates.subList(4, 7))
        .containsExactly(today.minusDays(4), today.minusDays(4), today.minusDays(5));
    assertThat(
            client
                .sql(
                    "SELECT COUNT(*) FROM orders"
                        + " WHERE customer_email IS NULL AND message IS NULL"
                        + " AND delivery_date < :today")
                .param("today", today)
                .query(Long.class)
                .single())
        .isEqualTo(1);
    // 受注を足しても、表の形の番号は U3 の 6 のまま（NFR13.10）
    assertThat(client.sql("SELECT version FROM schema_version").query(Integer.class).list())
        .containsExactly(DatabaseSchema.VERSION);
    assertThat(DatabaseSchema.VERSION).isEqualTo(6);
    assertThat(
            client.sql("SELECT last_number FROM order_number_counter").query(Long.class).single())
        .isEqualTo(schema.count("orders"));
  }

  @Test
  @Tag("u6")
  @Tag("u3")
  @DisplayName("作り直したデータで、スタッフを登録し、注文を足し、在庫推移まで読める（NFR13.1）")
  void rebuiltDataWorksThroughProjection() {
    run(new FakeTerminal(true, "はい"));
    StaffSeed.register(varDir, "hanako", "架空 花子");
    assertThat(schema.count("staff_account")).isEqualTo(1);

    // バラは昨日の 40 本と今日の 20 本。今日 10 本、あさって 30 本、4 日後 20 本が入荷する。
    // 架空の受注が、今日とあさってに 5 本ずつ、古い昨日の分から使う。
    // 昨日の分の残り 30 本は 5 日後に、今日の分 20 本と今日の入荷 10 本は 6 日後に廃棄になる
    assertThat(availableRoses()).containsExactly(65L, 65L, 90L, 90L, 110L, 80L, 50L);

    orderRosesForDeliveryIn(3);

    // あさっての出荷が 5 本増え、昨日の分の残りは 25 本になる
    assertThat(availableRoses()).containsExactly(65L, 65L, 85L, 85L, 105L, 80L, 50L);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "2026-12-23T09:00:00+09:00",
        "2026-12-31T23:30:00+09:00",
        "2028-02-28T08:00:00+09:00"
      })
  @Tag("u6")
  @Tag("u3")
  @DisplayName("作り直した日がいつでも、7 日間の在庫推移に、不足、廃棄、期限切れ、入荷の確認待ち、在庫が未入力で出庫予定のある花材が見える（RD22、NFR13.5）")
  void showsEveryMarkWhateverDay(String rebuiltAt) {
    OffsetDateTime now = OffsetDateTime.parse(rebuiltAt);
    SampleData sampleData =
        new SampleData(catalog, context.getBean(Inventory.class), context.getBean(Ordering.class));

    assertThat(run(new FakeTerminal(true, "はい"), _ -> sampleData.insert(now))).isTrue();

    List<MaterialProjection> materials = projection().getProjection(7, false, now).materials();
    assertThat(materials)
        .extracting(MaterialProjection::name)
        .containsExactly("カスミソウ", "バラ（赤）", "チューリップ", "ガーベラ", "ユリ（白）", "スイートピー");
    assertThat(materials.get(0).days()).anyMatch(day -> day.shortage().orElseThrow() > 0);
    assertThat(materials.get(1).days()).anyMatch(day -> day.discard().orElseThrow() > 0);
    assertThat(materials.get(2).unconfirmedArrivals()).isNotEmpty();
    MaterialProjection gerbera = materials.get(3);
    assertThat(gerbera.stockEntered()).isFalse();
    assertThat(gerbera.days()).anyMatch(day -> day.demand() > 0);
    MaterialProjection lily = materials.get(4);
    assertThat(lily.expired()).hasValue(8);
    assertThat(lily.stale()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"いいえ", "", "y", "yes", "はいはい"})
  @DisplayName("「はい」のほかの答えでは、何も変えない")
  void keepsDataUnlessConfirmed(String answer) {
    addOldData();
    FakeTerminal terminal = new FakeTerminal(true, answer);

    assertThat(run(terminal)).isTrue();

    assertThat(terminal.questions).hasSize(1);
    assertThat(terminal.shown).last().isEqualTo("作り直しませんでした。何も変わっていません。");
    assertOldDataIsKept();
  }

  @Test
  @DisplayName("端末につながっていなければ、尋ねず、何も変えない")
  void refusesWithoutTerminal() {
    addOldData();
    FakeTerminal terminal = new FakeTerminal(false, "はい");

    assertThat(run(terminal)).isFalse();

    assertThat(terminal.questions).isEmpty();
    assertThat(terminal.shown).last().isEqualTo("この端末では確かめられないため、作り直しませんでした。ふつうの端末の画面から動かしてください。");
    assertOldDataIsKept();
  }

  @Test
  @Tag("u3")
  @DisplayName("前の版の形のデータも、作り直せる")
  void rebuildsOldShape() {
    client.sql("CREATE TABLE schema_version (version INT PRIMARY KEY)").update();
    client.sql("INSERT INTO schema_version VALUES (1)").update();
    client.sql("CREATE TABLE staff_account (login_name VARCHAR PRIMARY KEY)").update();
    client.sql("CREATE TABLE old_table (n VARCHAR REFERENCES staff_account)").update();
    FakeTerminal terminal = new FakeTerminal(true, "はい");

    assertThat(run(terminal)).isTrue();

    assertThat(terminal.shown).element(1).asString().contains("花材 0 件、花束 0 件、受注 0 件、スタッフ 0 人");
    assertThatCode(schema::prepare).doesNotThrowAnyException();
    assertThat(catalog.listMaterials()).hasSize(6);
  }

  @Test
  @Tag("u3")
  @DisplayName("途中で止まったら、起動のときに作り直しを求め、もう一度動かせば作り直せる（RD6）")
  void canBeRunAgainAfterFault() {
    addOldData();
    FakeTerminal terminal = new FakeTerminal(true, "はい");

    boolean done =
        run(
            terminal,
            now -> {
              catalog.registerMaterial("途中まで", "1");
              throw new IllegalStateException("試験のための失敗");
            });

    assertThat(done).isFalse();
    assertThat(terminal.shown)
        .last()
        .asString()
        .startsWith("作り直しが途中で止まりました。もう一度、npx gulp bouquet:reset を動かしてください。")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}$")
        .doesNotContain("試験のための失敗");
    assertThatThrownBy(schema::prepare)
        .isInstanceOf(StartupProblem.class)
        .hasMessageContaining("bouquet:reset");

    assertThat(run(new FakeTerminal(true, "はい"))).isTrue();
    assertThat(catalog.listMaterials()).hasSize(6);
  }

  private InventoryProjection projection() {
    return Projections.over(
        catalog, context.getBean(Inventory.class), context.getBean(Ordering.class));
  }

  private List<Long> availableRoses() {
    List<MaterialProjection> materials =
        projection().getProjection(7, false, context.getBean(JapanClock.class).now()).materials();
    assertThat(materials).hasSize(6);
    return materials.stream()
        .filter(material -> material.name().equals("バラ（赤）"))
        .flatMap(material -> material.days().stream())
        .map(day -> day.available().orElseThrow())
        .toList();
  }

  @Test
  @Tag("u8")
  @DisplayName(
      "作り直した架空のデータの受注はどれも web で、作り直したあとに電話の受注を 1 件受け付けると、S2 の読む受注に phone で載る（RD64、NFR13.12）")
  void acceptsPhoneOrderAfterRebuilding() {
    run(new FakeTerminal(true, "はい"));
    assertThat(client.sql("SELECT DISTINCT channel FROM orders").query(String.class).list())
        .containsExactly("web");

    String number = orderRosesForDeliveryIn(3, OrderChannel.PHONE);

    OffsetDateTime now = context.getBean(JapanClock.class).now();
    assertThat(context.getBean(Ordering.class).getOrder(number, now))
        .hasValueSatisfying(
            detail -> assertThat(detail.summary().channel()).isEqualTo(OrderChannel.PHONE));
    assertThat(
            client
                .sql("SELECT channel FROM orders WHERE order_number = :number")
                .param("number", number)
                .query(String.class)
                .single())
        .isEqualTo("phone");
  }

  @Test
  @Tag("u9")
  @DisplayName(
      "作り直した架空のデータに取り消した受注はなく、作り直したあとに受注を 1 件取り消すと、S2 の読む受注に取り消しで残り、在庫推移の出庫予定から外れる（RD74、NFR13.13）")
  void cancelsOrderAfterRebuilding() {
    run(new FakeTerminal(true, "はい"));
    assertThat(client.sql("SELECT DISTINCT status FROM orders").query(String.class).list())
        .containsExactly("accepted");
    assertThat(
            client
                .sql("SELECT COUNT(*) FROM orders WHERE cancelled_at IS NOT NULL")
                .query(Long.class)
                .single())
        .isZero();
    List<Long> before = availableRoses();
    String number = orderRosesForDeliveryIn(3, OrderChannel.WEB);
    assertThat(availableRoses()).isNotEqualTo(before);

    Ordering ordering = context.getBean(Ordering.class);
    OffsetDateTime now = context.getBean(JapanClock.class).now();
    assertThat(ordering.cancelOrder(number, now)).isEqualTo(new CancelOutcome.Cancelled(number));

    assertThat(availableRoses()).isEqualTo(before);
    OrderQuery upcoming =
        new OrderQuery(
            OrderScope.UPCOMING, Optional.empty(), Optional.empty(), OptionalInt.empty());
    assertThat(ordering.listOrders(upcoming, now).orders())
        .filteredOn(order -> order.orderNumber().equals(number))
        .singleElement()
        .satisfies(order -> assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED));
  }

  private void orderRosesForDeliveryIn(int days) {
    orderRosesForDeliveryIn(days, OrderChannel.WEB);
  }

  /** 春のバラの花束を、決めた経路で days 日後に届ける注文を受け付け、受注番号を返す。 */
  private String orderRosesForDeliveryIn(int days, OrderChannel channel) {
    Ordering ordering = context.getBean(Ordering.class);
    OffsetDateTime now = context.getBean(JapanClock.class).now();
    String roses =
        catalog.listBouquets().stream()
            .filter(bouquet -> bouquet.name().equals("春のバラの花束"))
            .map(BouquetView::bouquetId)
            .findFirst()
            .orElseThrow();
    OrderInput input =
        new OrderInput(
            roses,
            now.toLocalDate().plusDays(days).toString(),
            new OrderInput.RecipientInput("見本 一郎", "架空県見本市見本町 1-2-3", "000-0000-0000"),
            "",
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
    OrderCheckResult checked = ordering.checkOrder(input, now);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input,
            ((OrderCheckResult.Ok) checked).quote(),
            UUID.randomUUID().toString(),
            channel,
            now);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  private boolean run(Terminal terminal) {
    SampleData sampleData =
        new SampleData(catalog, context.getBean(Inventory.class), context.getBean(Ordering.class));
    return run(terminal, sampleData::insert);
  }

  private boolean run(Terminal terminal, Consumer<OffsetDateTime> sampleData) {
    return new ResetCommand(
            terminal,
            DatabaseFile.location(varDir),
            schema,
            sampleData,
            new DatabaseCompaction(context.getBean(HikariDataSource.class)),
            context.getBean(JapanClock.class),
            context.getBean(OperationLog.class))
        .run();
  }

  @Test
  @Tag("u3")
  @DisplayName("「はい」と答えたあとにだけ、移し替えの控えと書きかけを消す。答える前と「いいえ」では消さない（RD29）")
  void removesMigrationBackupsOnlyWhenConfirmed() throws IOException {
    addOldData();
    Path backup = Path.of(DatabaseFile.location(varDir) + ".mv.db.migrating");
    Path partial = Path.of(backup + ".part");
    Files.write(backup, new byte[] {1});
    Files.write(partial, new byte[] {2});

    assertThat(run(new FakeTerminal(true, "いいえ"))).isTrue();
    assertThat(backup).exists();
    assertThat(partial).exists();

    assertThat(run(new FakeTerminal(true, "はい"))).isTrue();
    assertThat(backup).doesNotExist();
    assertThat(partial).doesNotExist();
  }

  @Test
  @Tag("u3")
  @DisplayName("移し替えの控えを消せなければ、場所を示して、何も変えずに止まる（RD29）")
  void keepsDataWhenBackupCannotBeRemoved() throws IOException {
    addOldData();
    Path backup = Path.of(DatabaseFile.location(varDir) + ".mv.db.migrating");
    Files.createDirectories(backup.resolve("消せない中身"));
    FakeTerminal terminal = new FakeTerminal(true, "はい");

    assertThat(run(terminal)).isFalse();

    assertThat(terminal.shown).last().asString().contains(backup.toString(), "消せません");
    assertOldDataIsKept();
  }

  @Test
  @Tag("u3")
  @DisplayName("作り直すと形の番号は 6 になり、写真のない花束、「出さない」の花束、受注のある花束、使われていない花材が入る（RD29）")
  void insertsSampleDataOfUnit3() {
    run(new FakeTerminal(true, "はい"));

    assertThat(client.sql("SELECT version FROM schema_version").query(Integer.class).single())
        .isEqualTo(6);
    assertThat(catalog.listBouquets()).extracting(BouquetView::listed).contains(true, false);
    Set<String> used =
        catalog.listBouquets().stream()
            .flatMap(bouquet -> bouquet.recipe().stream())
            .map(BouquetView.Line::materialId)
            .collect(Collectors.toSet());
    Inventory inventory = context.getBean(Inventory.class);
    assertThat(catalog.listMaterials())
        .filteredOn(material -> !used.contains(material.materialId()))
        .filteredOn(material -> inventory.getStock(material.materialId()).isEmpty())
        .filteredOn(material -> inventory.getArrivalPlan(material.materialId()).version() == 0)
        .extracting(MaterialView::name)
        .containsExactly("スイートピー");
    assertThat(
            client
                .sql("SELECT COUNT(DISTINCT bouquet_id) FROM orders")
                .query(Integer.class)
                .single())
        .isPositive();
    // 写真のある花束と、ない花束。写真はコードで色と図形から作ったもの（SD22）
    assertThat(catalog.listBouquets()).anySatisfy(bouquet -> assertThat(bouquet.photo()).isEmpty());
    BouquetView roses =
        catalog.listBouquets().stream()
            .filter(bouquet -> bouquet.name().equals("春のバラの花束"))
            .findFirst()
            .orElseThrow();
    assertThat(roses.photo())
        .hasValueSatisfying(photo -> assertThat(photo.format()).isEqualTo("jpeg"));
    assertThat(catalog.getPhoto(roses.bouquetId()))
        .hasValueSatisfying(photo -> assertThat(photo.bytes()).isEqualTo(SamplePhotos.roses()));
  }

  @Test
  @Tag("u3")
  @DisplayName("架空のデータを入れる途中で失敗すると、ひとまとまりの仕組みがあっても、形の番号がない（RD24、RD6）")
  void leavesNoVersionWhenSampleDataFails() {
    addOldData();

    boolean done =
        run(
            new FakeTerminal(true, "はい"),
            now -> {
              catalog.registerMaterial("途中まで", "1");
              throw new IllegalStateException("試験のための失敗");
            });

    assertThat(done).isFalse();
    assertThat(client.sql("SELECT COUNT(*) FROM schema_version").query(Integer.class).single())
        .isZero();
    assertThat(catalog.listMaterials()).extracting(MaterialView::name).containsExactly("途中まで");
  }

  @Test
  @Tag("u3")
  @DisplayName("作り直しの最後にファイルを詰める。写真 50 枚を取り替えたファイルが、作り直しのあとに小さくなる（SC10）")
  void compactsAfterRebuilding() {
    addOldData();
    client
        .sql(
            """
            INSERT INTO bouquet (bouquet_id, name, price, listed, version)
            SELECT 'b' || x, '架空の花束', 1000, TRUE, 1 FROM SYSTEM_RANGE(1, 50)
            """)
        .update();
    for (int round = 0; round < 2; round++) {
      client.sql("DELETE FROM bouquet_photo").update();
      client
          .sql(
              """
              INSERT INTO bouquet_photo
              SELECT 'b' || x, 'png', SECURE_RAND(200000), 200000, 1, 1, '架空'
                FROM SYSTEM_RANGE(1, 50)
              """)
          .update();
    }
    long before = fileSize();

    assertThat(run(new FakeTerminal(true, "はい"))).isTrue();

    assertThat(fileSize()).isLessThan(before / 4);
    assertThat(catalog.listMaterials()).isNotEmpty();
  }

  private long fileSize() {
    try {
      return Files.size(Path.of(DatabaseFile.location(varDir) + ".mv.db"));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void addOldData() {
    schema.prepare();
    client.sql("INSERT INTO staff_account VALUES ('hanako', '架空 花子', 'x', TRUE)").update();
    catalog.registerMaterial("前の花材", "3");
  }

  private void assertOldDataIsKept() {
    assertThat(catalog.listMaterials()).extracting(MaterialView::name).containsExactly("前の花材");
    assertThat(schema.count("staff_account")).isEqualTo(1);
    assertThatCode(schema::prepare).doesNotThrowAnyException();
  }
}
