package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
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
            "架空のデータから作り直しました（花材 5 件、花束 4 件、受注 4 件）。",
            "スタッフも消えました。npx gulp bouquet:staff で登録してください。");
    assertThat(schema.count("staff_account")).isZero();
    assertThat(catalog.listMaterials())
        .extracting(MaterialView::name)
        .containsExactly("カスミソウ", "バラ（赤）", "チューリップ", "ガーベラ", "ユリ（白）");
    assertThatCode(schema::prepare).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("架空のデータには、「出す」と「出さない」の花束があり、在庫の入荷日は動かした日までにある")
  void insertsUsableSampleData() {
    run(new FakeTerminal(true, "はい"));

    assertThat(catalog.listBouquets()).extracting(BouquetView::listed).contains(true, false);
    assertThat(catalog.listBouquets()).allSatisfy(b -> assertThat(b.recipe()).isNotEmpty());
    Inventory inventory = context.getBean(Inventory.class);
    List<LocalDate> arrivals =
        catalog.listMaterials().stream()
            .map(material -> inventory.getStock(material.materialId()).orElseThrow())
            .map(StockView::lots)
            .flatMap(List::stream)
            .map(StockView.Lot::arrivedOn)
            .toList();
    LocalDate today = context.getBean(JapanClock.class).now().toLocalDate();
    assertThat(arrivals).contains(today).allMatch(arrivedOn -> !arrivedOn.isAfter(today));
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
  @DisplayName("架空の受注は、画面からの注文と同じ決まりを通り、今日と明日に出荷するものを含む。次の受注番号は続きになる")
  void insertsSampleOrders() {
    run(new FakeTerminal(true, "はい"));

    LocalDate today = context.getBean(JapanClock.class).now().toLocalDate();
    List<LocalDate> deliveryDates =
        client
            .sql("SELECT delivery_date FROM orders ORDER BY order_number")
            .query(LocalDate.class)
            .list();
    assertThat(deliveryDates)
        .contains(today.plusDays(1), today.plusDays(2))
        .allMatch(date -> date.isAfter(today));
    assertThat(
            client.sql("SELECT last_number FROM order_number_counter").query(Long.class).single())
        .isEqualTo(schema.count("orders"));
  }

  @Test
  @DisplayName("作り直したデータで、スタッフを登録し、注文を足し、在庫推移まで読める（NFR13.1）")
  void rebuiltDataWorksThroughProjection() {
    run(new FakeTerminal(true, "はい"));
    StaffSeed.register(varDir, "hanako", "架空 花子");
    assertThat(schema.count("staff_account")).isEqualTo(1);

    // バラは 60 本。架空の受注が、今日とあさってに 5 本ずつ使う
    assertThat(availableRoses()).containsExactly(55L, 55L, 50L, 50L, 50L, 50L, 50L);

    orderRosesForDeliveryIn(3);

    assertThat(availableRoses()).containsExactly(55L, 55L, 45L, 45L, 45L, 45L, 45L);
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
    assertThat(catalog.listMaterials()).hasSize(5);
  }

  @Test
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
    assertThat(catalog.listMaterials()).hasSize(5);
  }

  private List<Long> availableRoses() {
    InventoryProjection projection =
        new InventoryProjection(
            catalog, context.getBean(Inventory.class), context.getBean(Ordering.class));
    List<MaterialProjection> materials =
        projection.getProjection(7, context.getBean(JapanClock.class).now());
    assertThat(materials).hasSize(5).allMatch(MaterialProjection::stockEntered);
    return materials.stream()
        .filter(material -> material.name().equals("バラ（赤）"))
        .flatMap(material -> material.days().stream())
        .map(day -> day.available().orElseThrow())
        .toList();
  }

  private void orderRosesForDeliveryIn(int days) {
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
    assertThat(
            ordering.placeOrder(
                input,
                ((OrderCheckResult.Ok) checked).quote(),
                UUID.randomUUID().toString(),
                OrderChannel.WEB,
                now))
        .isInstanceOf(PlacementResult.Placed.class);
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
            context.getBean(JapanClock.class),
            context.getBean(OperationLog.class))
        .run();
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
