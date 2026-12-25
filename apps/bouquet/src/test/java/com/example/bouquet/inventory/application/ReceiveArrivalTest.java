package com.example.bouquet.inventory.application;

import static com.example.bouquet.shared.FieldError.Kind.FUTURE_DATE;
import static com.example.bouquet.shared.FieldError.Kind.NOT_NON_NEGATIVE_INTEGER;
import static com.example.bouquet.shared.FieldError.Kind.REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.domain.ArrivalPlan;
import com.example.bouquet.inventory.domain.ArrivalPlanRepository;
import com.example.bouquet.inventory.domain.Lot;
import com.example.bouquet.inventory.domain.PlannedArrival;
import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockRepository;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u2")
@Tag("u3")
@DisplayName("「入荷した」の決まり")
class ReceiveArrivalTest {

  private static final String ROSE = "m-rose";
  private static final String TULIP = "m-tulip";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");
  private static final OffsetDateTime COUNTED = OffsetDateTime.parse("2026-12-18T09:00:00+09:00");
  private static final OffsetDateTime CHANGED = OffsetDateTime.parse("2026-12-18T17:00:00+09:00");
  private static final int STOCK_VERSION = 3;
  private static final int PLAN_VERSION = 5;

  /** 行を押さえた順。 */
  private final List<String> locked = new ArrayList<>();

  private final MemoryStocks stocks = new MemoryStocks();
  private final MemoryPlans plans = new MemoryPlans();
  private final Inventory inventory = new Inventory(stocks, plans, new RoseAndTulip());

  ReceiveArrivalTest() {
    enterStock(COUNTED, lot("2026-12-17", 5), lot("2026-12-18", 40));
    plans.items.put(
        ROSE,
        new ArrivalPlan(
            ROSE,
            List.of(arrival("today", "2026-12-19", 15), arrival("later", "2026-12-21", 30)),
            CHANGED,
            PLAN_VERSION));
    plans.items.put(
        TULIP,
        new ArrivalPlan(TULIP, List.of(arrival("tulip", "2026-12-19", 7)), CHANGED, PLAN_VERSION));
  }

  @Test
  @DisplayName("入荷分を足して予定を消し、在庫を入力した日時は変えない。両方の変えた日時と版の番号は新しくなる（BR11.1、BR11.2、AC4.3.1）")
  void movesArrivalIntoStock() {
    ReceiveArrivalResult.Received received = received(receive("2026-12-19", "15", ""));

    assertThat(stocks.items.get(ROSE))
        .isEqualTo(
            new Stock(
                ROSE,
                List.of(lot("2026-12-17", 5), lot("2026-12-18", 40), lot("2026-12-19", 15)),
                COUNTED,
                NOW,
                STOCK_VERSION + 1));
    assertThat(plans.items.get(ROSE))
        .isEqualTo(
            new ArrivalPlan(
                ROSE, List.of(arrival("later", "2026-12-21", 30)), NOW, PLAN_VERSION + 1));
    assertThat(received.stock()).isEqualTo(inventory.getStock(ROSE).orElseThrow());
    assertThat(received.plan()).isEqualTo(inventory.getArrivalPlan(ROSE));
    assertThat(locked).containsExactly("stock", "plan");
  }

  @Test
  @DisplayName("同じ入荷日の入荷分があれば、その本数に足す。予定と違う日でも本数でも、予定は残さず全部消す（BR11.1）")
  void addsToLotOfSameDay() {
    received(receive("2026-12-18", " 12 ", "no"));

    assertThat(stocks.items.get(ROSE).lots())
        .containsExactly(lot("2026-12-17", 5), lot("2026-12-18", 52));
    assertThat(plans.items.get(ROSE).arrivals())
        .extracting(PlannedArrival::arrivalId)
        .containsExactly("later");
  }

  @ParameterizedTest
  @CsvSource({
    // 入力した日より後の日に届いた：尋ねずに足す。要らない答えは使わない
    "2026-12-18T09:00:00+09:00, 2026-12-19, 15, '',  ADDED",
    "2026-12-18T09:00:00+09:00, 2026-12-19, 15, no,  ADDED",
    "2026-12-18T09:00:00+09:00, 2026-12-19, 15, yes, ADDED",
    // 入力した日に届いた：答えで決める。知らない答えは、答えがないものとする
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, '',  ASKED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, no,  ADDED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, yes, UNCHANGED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, ' yes ', UNCHANGED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, , ASKED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, YES, ASKED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 15, はい, ASKED",
    // 入力した日より前の日に届いた：答えで決める
    "2026-12-18T09:00:00+09:00, 2026-12-17, 1,  '',  ASKED",
    "2026-12-18T09:00:00+09:00, 2026-12-17, 1,  no,  ADDED",
    "2026-12-18T09:00:00+09:00, 2026-12-17, 1,  yes, UNCHANGED",
    // 0 本：尋ねずに、予定だけを消す
    "2026-12-18T09:00:00+09:00, 2026-12-18, 0,  '',  UNCHANGED",
    "2026-12-18T09:00:00+09:00, 2026-12-18, 0,  no,  UNCHANGED",
    "2026-12-18T09:00:00+09:00, 2026-12-19, 0,  '',  UNCHANGED",
    // 日が変わる前後に入力した在庫
    "2026-12-18T23:59:59+09:00, 2026-12-18, 15, '',  ASKED",
    "2026-12-18T23:59:59+09:00, 2026-12-19, 15, '',  ADDED",
    "2026-12-19T00:00:00+09:00, 2026-12-18, 15, '',  ASKED",
    "2026-12-19T00:00:00+09:00, 2026-12-19, 15, '',  ASKED"
  })
  @DisplayName("在庫に足すかどうかは、本数、入荷日と在庫を入力した日、答えで決まる（BR11.3、BR11.5、NFR7.8、NFR14.4、RD9）")
  void decidesWhetherToAdd(
      OffsetDateTime countedAt, String arrivedOn, String quantity, String answer, Outcome outcome) {
    Stock stock = enterStock(countedAt, lot("2026-12-16", 40));
    ArrivalPlan plan = plans.items.get(ROSE);

    ReceiveArrivalResult result = receive(arrivedOn, quantity, answer);

    if (outcome == Outcome.ASKED) {
      assertThat(result).isEqualTo(new ReceiveArrivalResult.CountedAnswerRequired(countedAt));
      assertThat(stocks.items).containsEntry(ROSE, stock);
      assertThat(plans.items).containsEntry(ROSE, plan);
      return;
    }
    assertThat(received(result).stock().countedAt()).isEqualTo(countedAt);
    assertThat(received(result).plan().version()).isEqualTo(PLAN_VERSION + 1);
    assertThat(plans.items.get(ROSE).arrivals()).hasSize(1);
    if (outcome == Outcome.UNCHANGED) {
      assertThat(received(result).stock()).isEqualTo(StockView.of(stock));
      assertThat(stocks.items).containsEntry(ROSE, stock);
    } else {
      assertThat(received(result).stock().lots())
          .contains(new StockView.Lot(LocalDate.parse(arrivedOn), Integer.parseInt(quantity)));
    }
  }

  @Test
  @DisplayName("入荷日と本数の誤りをまとめて返し、何も変えない（BR11.4）")
  void returnsEveryError() {
    assertThat(errors(receive("", " ", "")))
        .containsExactly(error("arrivedOn", REQUIRED), error("quantity", REQUIRED));
    assertThat(errors(receive("12/19", "-1", "")))
        .containsExactly(error("arrivedOn", REQUIRED), error("quantity", NOT_NON_NEGATIVE_INTEGER));
    assertNothingChanged();
  }

  @ParameterizedTest
  @ValueSource(strings = {"1.5", "1,000", "１５", "2147483648", "本"})
  @DisplayName("0 以上の整数でない本数は受け付けない（BR11.4）")
  void refusesOtherQuantities(String quantity) {
    assertThat(errors(receive("2026-12-19", quantity, "")))
        .containsExactly(error("quantity", NOT_NON_NEGATIVE_INTEGER));
  }

  @ParameterizedTest
  @CsvSource({
    "2026-12-19T23:59:59+09:00, 2026-12-19, true",
    "2026-12-19T23:59:59+09:00, 2026-12-20, false",
    "2026-12-20T00:00:00+09:00, 2026-12-20, true",
    "2026-12-31T23:59:59+09:00, 2027-01-01, false",
    "2027-01-01T00:00:00+09:00, 2027-01-01, true"
  })
  @DisplayName("入荷日は、渡された日時の日本の日付まで受け付ける（BR11.4、NFR14.4）")
  void acceptsUntilToday(OffsetDateTime now, String arrivedOn, boolean accepted) {
    ReceiveArrivalResult result =
        inventory.receiveArrival(input(ROSE, "today", arrivedOn, "15", ""), now);

    if (accepted) {
      received(result);
    } else {
      assertThat(errors(result)).containsExactly(error("arrivedOn", FUTURE_DATE));
    }
  }

  @Test
  @DisplayName("在庫が未入力なら、移さずにそう返す（BR11.6）")
  void refusesWithoutStock() {
    stocks.items.clear();

    assertThat(receive("2026-12-19", "15", ""))
        .isEqualTo(new ReceiveArrivalResult.StockNotEntered());
    assertThat(stocks.items).isEmpty();
    assertThat(plans.items.get(ROSE).version()).isEqualTo(PLAN_VERSION);
  }

  @ParameterizedTest
  @ValueSource(strings = {"moved", "tulip", "", "' OR 1=1"})
  @DisplayName("もうない番号、ほかの花材の番号、形の違う番号では、何も変えずに「もうない」と返す（BR11.7、NFR7.7）")
  void refusesGoneArrival(String arrivalId) {
    assertThat(inventory.receiveArrival(input(ROSE, arrivalId, "2026-12-19", "15", ""), NOW))
        .isEqualTo(new ReceiveArrivalResult.ArrivalGone());
    assertNothingChanged();
  }

  @Test
  @DisplayName("入荷予定を一度も保存していない花材でも、「もうない」と返す")
  void refusesWithoutPlan() {
    plans.items.remove(ROSE);

    assertThat(receive("2026-12-19", "15", "")).isEqualTo(new ReceiveArrivalResult.ArrivalGone());
  }

  @Test
  @DisplayName("どちらかの版の番号が違えば何も変えず、先に変わっていたほうの今の内容を返す。両方なら両方（BR11.8、BR12.1）")
  void refusesStaleVersions() {
    StockSaveResult.Conflict stock =
        new StockSaveResult.Conflict(inventory.getStock(ROSE), Optional.of(CHANGED));
    ArrivalPlanSaveResult.Conflict plan =
        new ArrivalPlanSaveResult.Conflict(inventory.getArrivalPlan(ROSE));

    assertThat(receiveOpenedAt(STOCK_VERSION - 1, PLAN_VERSION))
        .isEqualTo(new ReceiveArrivalResult.Conflict(Optional.of(stock), Optional.empty()));
    assertThat(receiveOpenedAt(STOCK_VERSION, PLAN_VERSION + 1))
        .isEqualTo(new ReceiveArrivalResult.Conflict(Optional.empty(), Optional.of(plan)));
    assertThat(receiveOpenedAt(0, -1))
        .isEqualTo(new ReceiveArrivalResult.Conflict(Optional.of(stock), Optional.of(plan)));
    assertNothingChanged();
  }

  @Test
  @DisplayName("足した本数が扱える上限ちょうどなら移し、1 本でも超えるなら本数の誤りにする。足さないときは調べない（BR11.4、RD9）")
  void checksUpperLimitOnlyWhenAdding() {
    enterStock(COUNTED, lot("2026-12-18", Integer.MAX_VALUE - 15));

    assertThat(errors(receive("2026-12-18", "16", "no")))
        .containsExactly(error("quantity", NOT_NON_NEGATIVE_INTEGER));
    assertThat(receive("2026-12-18", "16", ""))
        .isInstanceOf(ReceiveArrivalResult.CountedAnswerRequired.class);
    assertThat(plans.items.get(ROSE).version()).isEqualTo(PLAN_VERSION);

    assertThat(received(receive("2026-12-18", "15", "no")).stock().lots())
        .containsExactly(new StockView.Lot(LocalDate.parse("2026-12-18"), Integer.MAX_VALUE));
  }

  @Test
  @DisplayName("足さない答えなら、足すと上限を超える本数でも、予定だけを消す（RD9）")
  void ignoresUpperLimitWhenNotAdding() {
    enterStock(COUNTED, lot("2026-12-18", Integer.MAX_VALUE));

    assertThat(received(receive("2026-12-18", "16", "yes")).stock().version())
        .isEqualTo(STOCK_VERSION);
  }

  @Test
  @DisplayName("確かめる順番は、入力の誤り、花材、在庫の未入力、予定の番号、版の番号、答え（RD9）")
  void checksInOrder() {
    ReceiptInput wrong = new ReceiptInput("ない花材", "moved", "2026-12-18", "x", "", 9, 9);

    assertThat(errors(inventory.receiveArrival(wrong, NOW))).hasSize(1);
    assertThat(inventory.receiveArrival(input("ない花材", "moved", "2026-12-18", "15", ""), NOW))
        .isEqualTo(new ReceiveArrivalResult.MaterialNotFound());
    assertThat(
            inventory.receiveArrival(
                new ReceiptInput(TULIP, "moved", "2026-12-18", "15", "", 9, 9), NOW))
        .isEqualTo(new ReceiveArrivalResult.StockNotEntered());
    assertThat(
            inventory.receiveArrival(
                new ReceiptInput(ROSE, "moved", "2026-12-18", "15", "", 9, 9), NOW))
        .isEqualTo(new ReceiveArrivalResult.ArrivalGone());
    assertThat(
            inventory.receiveArrival(
                new ReceiptInput(ROSE, "today", "2026-12-18", "15", "", 9, 9), NOW))
        .isInstanceOf(ReceiveArrivalResult.Conflict.class);
    assertNothingChanged();
  }

  /** 移したあとの在庫。 */
  private enum Outcome {
    ADDED,
    UNCHANGED,
    ASKED
  }

  private ReceiveArrivalResult receive(String arrivedOn, String quantity, String answer) {
    return inventory.receiveArrival(input(ROSE, "today", arrivedOn, quantity, answer), NOW);
  }

  private ReceiveArrivalResult receiveOpenedAt(int stockVersion, int planVersion) {
    return inventory.receiveArrival(
        new ReceiptInput(ROSE, "today", "2026-12-19", "15", "", stockVersion, planVersion), NOW);
  }

  private static ReceiptInput input(
      String materialId, String arrivalId, String arrivedOn, String quantity, String answer) {
    return new ReceiptInput(
        materialId, arrivalId, arrivedOn, quantity, answer, STOCK_VERSION, PLAN_VERSION);
  }

  private Stock enterStock(OffsetDateTime countedAt, Lot... lots) {
    Stock stock = new Stock(ROSE, List.of(lots), countedAt, CHANGED, STOCK_VERSION);
    stocks.items.put(ROSE, stock);
    return stock;
  }

  private void assertNothingChanged() {
    assertThat(stocks.items.get(ROSE).version()).isEqualTo(STOCK_VERSION);
    assertThat(plans.items.values()).extracting(ArrivalPlan::version).containsOnly(PLAN_VERSION);
  }

  private static ReceiveArrivalResult.Received received(ReceiveArrivalResult result) {
    assertThat(result).isInstanceOf(ReceiveArrivalResult.Received.class);
    return (ReceiveArrivalResult.Received) result;
  }

  private static List<FieldError> errors(ReceiveArrivalResult result) {
    assertThat(result).isInstanceOf(ReceiveArrivalResult.InvalidInput.class);
    return ((ReceiveArrivalResult.InvalidInput) result).errors();
  }

  private static FieldError error(String field, FieldError.Kind kind) {
    return new FieldError(field, OptionalInt.empty(), kind, OptionalInt.empty());
  }

  private static Lot lot(String arrivedOn, int quantity) {
    return new Lot(LocalDate.parse(arrivedOn), quantity);
  }

  private static PlannedArrival arrival(String arrivalId, String expectedOn, int quantity) {
    return new PlannedArrival(arrivalId, LocalDate.parse(expectedOn), quantity);
  }

  /** 花材の部品の代わり。バラとチューリップだけが登録されている。 */
  private static final class RoseAndTulip extends ProductCatalog {

    private RoseAndTulip() {
      super(null, null);
    }

    @Override
    public List<MaterialView> listMaterials() {
      return List.of(
          new MaterialView(ROSE, "バラ（赤）", 5, 1), new MaterialView(TULIP, "チューリップ", 5, 1));
    }

    @Override
    public Set<String> lockMaterials(Collection<String> materialIds) {
      return listMaterials().stream()
          .map(MaterialView::materialId)
          .filter(materialIds::contains)
          .collect(Collectors.toSet());
    }
  }

  /** 在庫の保存先の代わり。 */
  private final class MemoryStocks implements StockRepository {

    private final Map<String, Stock> items = new HashMap<>();

    @Override
    public Optional<Stock> find(String materialId) {
      return Optional.ofNullable(items.get(materialId));
    }

    @Override
    public List<Stock> findAll() {
      return List.copyOf(items.values());
    }

    @Override
    public Optional<Stock> findForUpdate(String materialId) {
      locked.add("stock");
      return find(materialId);
    }

    @Override
    public boolean replace(Stock next) {
      items.put(next.materialId(), next);
      return true;
    }

    @Override
    public void remove(String materialId) {
      items.remove(materialId);
    }
  }

  /** 入荷予定の保存先の代わり。 */
  private final class MemoryPlans implements ArrivalPlanRepository {

    private final Map<String, ArrivalPlan> items = new HashMap<>();

    @Override
    public Optional<ArrivalPlan> find(String materialId) {
      return Optional.ofNullable(items.get(materialId));
    }

    @Override
    public List<ArrivalPlan> findAll() {
      return List.copyOf(items.values());
    }

    @Override
    public Optional<ArrivalPlan> findForUpdate(String materialId) {
      locked.add("plan");
      return find(materialId);
    }

    @Override
    public boolean replace(ArrivalPlan next) {
      items.put(next.materialId(), next);
      return true;
    }

    @Override
    public void remove(String materialId) {
      items.remove(materialId);
    }
  }
}
