package com.example.bouquet.inventory.application;

import static com.example.bouquet.shared.FieldError.Kind.ARRIVAL_GONE;
import static com.example.bouquet.shared.FieldError.Kind.NOT_NON_NEGATIVE_INTEGER;
import static com.example.bouquet.shared.FieldError.Kind.PAST_DATE;
import static com.example.bouquet.shared.FieldError.Kind.REQUIRED;
import static com.example.bouquet.shared.FieldError.inRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.ArrivalPlanView.Arrival;
import com.example.bouquet.inventory.domain.ArrivalPlan;
import com.example.bouquet.inventory.domain.ArrivalPlanRepository;
import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockRepository;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
@DisplayName("入荷予定の決まり")
class ArrivalPlanTest {

  private static final String ROSE = "m-rose";
  private static final String TULIP = "m-tulip";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T08:50:00+09:00");
  private static final OffsetDateTime TOMORROW = NOW.plusDays(1);

  private final MemoryPlans plans = new MemoryPlans();
  private final CountedOnce stocks = new CountedOnce();
  private final Inventory inventory = new Inventory(stocks, plans, new RoseAndTulip());

  @Test
  @DisplayName("保存した行を、日の早い順に、新しい番号を付けて返す。在庫には触れず、入力した日時も変えない（BR10.3、AC4.2.1）")
  void savesNewRows() {
    ArrivalPlanView saved =
        saved(save(0, NOW, added("2026-12-21", "30"), added(" 2026-12-19 ", " 20 ")));

    assertThat(saved.arrivals())
        .extracting(Arrival::expectedOn, Arrival::quantity)
        .containsExactly(tuple("2026-12-19", 20), tuple("2026-12-21", 30));
    assertThat(saved.arrivals()).extracting(Arrival::arrivalId).doesNotContain("");
    assertThat(saved.arrivals()).extracting(Arrival::arrivalId).doesNotHaveDuplicates();
    assertThat(saved.changedAt()).contains(NOW);
    assertThat(saved.version()).isEqualTo(1);
    assertThat(inventory.getArrivalPlan(ROSE)).isEqualTo(saved);
    assertThat(inventory.getStock(ROSE).orElseThrow().countedAt()).isEqualTo(CountedOnce.COUNTED);
    assertThat(stocks.replaced).isFalse();
  }

  @Test
  @DisplayName("まだ保存がなければ、行も日時もなく、版の番号は 0。一覧には、保存した花材だけが入る（CT7）")
  void readsPlans() {
    assertThat(inventory.getArrivalPlan(ROSE))
        .isEqualTo(new ArrivalPlanView(ROSE, List.of(), Optional.empty(), 0));
    assertThat(inventory.listArrivalPlans()).isEmpty();

    ArrivalPlanView saved = saved(save(0, NOW, added("2026-12-19", "20")));

    assertThat(inventory.listArrivalPlans()).containsExactly(saved);
  }

  @Test
  @DisplayName("番号のある行は番号を変えずに直し、送らなかった行を消し、新しい行を足す。1 行もなければ予定がなくなる（BR10.3、AC4.2.2）")
  void replacesRows() {
    List<Arrival> first =
        saved(save(0, NOW, added("2026-12-19", "20"), added("2026-12-21", "30"))).arrivals();

    ArrivalPlanView second =
        saved(
            save(
                1,
                TOMORROW,
                new ArrivalInput(first.get(1).arrivalId(), "2026-12-22", "25"),
                added("2026-12-23", "5")));

    assertThat(second.arrivals()).hasSize(2);
    assertThat(second.arrivals().getFirst())
        .isEqualTo(new Arrival(first.get(1).arrivalId(), LocalDate.parse("2026-12-22"), 25));
    assertThat(second.changedAt()).contains(TOMORROW);
    assertThat(second.version()).isEqualTo(2);

    assertThat(saved(save(2, TOMORROW)))
        .isEqualTo(new ArrivalPlanView(ROSE, List.of(), Optional.of(TOMORROW), 3));
  }

  @Test
  @DisplayName("同じ日の行は、誤りにも、足し合わせにもせず、別々の予定にする（BR10.2）")
  void keepsRowsOfSameDay() {
    ArrivalPlanView saved =
        saved(save(0, NOW, added("2026-12-21", "30"), added("2026-12-21", "30")));

    assertThat(saved.arrivals()).extracting(Arrival::quantity).containsExactly(30, 30);
  }

  @Test
  @DisplayName("行の誤りを、行の番号を付けてすべて返し、何も変えない（BR10.1、AC4.2.3）")
  void returnsEveryRowError() {
    ArrivalPlanSaveResult result =
        save(
            0,
            NOW,
            added("", ""),
            added("2026-12-19", "0"),
            added("2026-12-18", "-1"),
            added("12/21", "1.5"));

    assertThat(errors(result))
        .containsExactly(
            inRow(0, "expectedOn", REQUIRED),
            inRow(0, "quantity", REQUIRED),
            inRow(2, "expectedOn", PAST_DATE),
            inRow(2, "quantity", NOT_NON_NEGATIVE_INTEGER),
            inRow(3, "expectedOn", REQUIRED),
            inRow(3, "quantity", NOT_NON_NEGATIVE_INTEGER));
    assertThat(plans.items).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"-1", "1.5", "1,000", "１０", "2147483648", "本"})
  @DisplayName("0 以上の整数でない本数は受け付けない")
  void refusesOtherQuantities(String quantity) {
    assertThat(errors(save(0, NOW, added("2026-12-19", quantity))))
        .containsExactly(inRow(0, "quantity", NOT_NON_NEGATIVE_INTEGER));
  }

  @ParameterizedTest
  @CsvSource({
    "2026-12-19T00:00:00+09:00, 2026-12-18, false",
    "2026-12-19T00:00:00+09:00, 2026-12-19, true",
    "2026-12-19T23:59:59+09:00, 2026-12-18, false",
    "2026-12-19T23:59:59+09:00, 2026-12-19, true",
    "2026-12-19T23:59:59+09:00, 2026-12-20, true",
    "2026-12-20T00:00:00+09:00, 2026-12-19, false",
    "2026-12-31T23:59:59+09:00, 2026-12-31, true",
    "2027-01-01T00:00:00+09:00, 2026-12-31, false",
    "2027-01-01T00:00:00+09:00, 2027-01-01, true"
  })
  @DisplayName("新しい行は、渡された日時の日本の日付から先だけを受け付ける（BR10.1、NFR14.4、NFR14.5）")
  void acceptsFromToday(OffsetDateTime now, String expectedOn, boolean accepted) {
    ArrivalPlanSaveResult result = save(0, now, added(expectedOn, "1"));

    if (accepted) {
      assertThat(result).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    } else {
      assertThat(errors(result)).containsExactly(inRow(0, "expectedOn", PAST_DATE));
    }
  }

  @Test
  @DisplayName("日を過ぎた行は、前と同じなら受け付ける。ほかの行は直せる（BR10.4）")
  void keepsUnchangedPastRow() {
    String past = saved(save(0, NOW, added("2026-12-19", "20"))).arrivals().getFirst().arrivalId();

    ArrivalPlanView saved =
        saved(
            save(
                1,
                TOMORROW,
                new ArrivalInput(past, "2026-12-19", "020"),
                added("2026-12-20", "5")));

    assertThat(saved.arrivals().getFirst())
        .isEqualTo(new Arrival(past, LocalDate.parse("2026-12-19"), 20));
  }

  @ParameterizedTest
  @CsvSource({"2026-12-19, 21", "2026-12-18, 20", "2026-12-25, 20"})
  @DisplayName("日を過ぎた行は、本数だけ、日だけのどちらを直しても断る。先の日に直しても断る（BR10.4）")
  void refusesChangedPastRow(String expectedOn, String quantity) {
    ArrivalPlanView before = saved(save(0, NOW, added("2026-12-19", "20")));
    String past = before.arrivals().getFirst().arrivalId();

    assertThat(errors(save(1, TOMORROW, new ArrivalInput(past, expectedOn, quantity))))
        .containsExactly(inRow(0, "expectedOn", PAST_DATE));
    assertThat(inventory.getArrivalPlan(ROSE)).isEqualTo(before);
  }

  @Test
  @DisplayName("これからの予定を、過ぎた日には直せない（BR10.1）")
  void refusesMovingToPast() {
    String arrivalId =
        saved(save(0, NOW, added("2026-12-21", "20"))).arrivals().getFirst().arrivalId();

    assertThat(errors(save(1, TOMORROW, new ArrivalInput(arrivalId, "2026-12-19", "20"))))
        .containsExactly(inRow(0, "expectedOn", PAST_DATE));
  }

  @Test
  @DisplayName("もうない番号、ほかの花材の番号、形の違う番号、2 行目の同じ番号は、どれも「もうない」とし、何も保存しない（BR10.6、SD9）")
  void refusesNumbersThatAreGone() {
    String tulip =
        ((ArrivalPlanSaveResult.Saved)
                inventory.replaceArrivalPlan(TULIP, List.of(added("2026-12-21", "7")), 0, NOW))
            .plan()
            .arrivals()
            .getFirst()
            .arrivalId();
    List<Arrival> first =
        saved(save(0, NOW, added("2026-12-21", "20"), added("2026-12-22", "30"))).arrivals();
    ArrivalPlanView before = saved(save(1, NOW, row(first.get(0), "20")));

    ArrivalPlanSaveResult result =
        save(
            2,
            NOW,
            row(first.get(0), "20"),
            row(first.get(1), "30"),
            new ArrivalInput(tulip, "2026-12-21", "7"),
            new ArrivalInput("' OR 1=1", "2026-12-21", "x"),
            row(first.get(0), "20"));

    assertThat(errors(result))
        .containsExactly(
            inRow(1, "arrivalId", ARRIVAL_GONE),
            inRow(2, "arrivalId", ARRIVAL_GONE),
            inRow(3, "arrivalId", ARRIVAL_GONE),
            inRow(3, "quantity", NOT_NON_NEGATIVE_INTEGER),
            inRow(4, "arrivalId", ARRIVAL_GONE));
    assertThat(inventory.getArrivalPlan(ROSE)).isEqualTo(before);
    assertThat(inventory.getArrivalPlan(TULIP).arrivals()).hasSize(1);
  }

  @Test
  @DisplayName("版の番号が違えば何も変えず、今の入荷予定と、先に変えた日時を返す（BR12.1、AC4.2.4）")
  void refusesStaleVersion() {
    ArrivalPlanView first = saved(save(0, NOW, added("2026-12-21", "20")));

    for (int stale : new int[] {-1, 0, 2}) {
      assertThat(save(stale, TOMORROW, added("2026-12-25", "1")))
          .isEqualTo(new ArrivalPlanSaveResult.Conflict(first));
    }
    assertThat(inventory.getArrivalPlan(ROSE)).isEqualTo(first);
    assertThat(save(-1, NOW)).isInstanceOf(ArrivalPlanSaveResult.Conflict.class);
  }

  @Test
  @DisplayName("読んだあとに、ほかの人が初めての記録を足していたら、先の変更として返す（RD10）")
  void refusesWhenFirstRecordsOverlap() {
    plans.addedByOther =
        Optional.of(new ArrivalPlan(ROSE, List.of(), OffsetDateTime.parse("2026-12-19T08:49Z"), 1));

    assertThat(save(0, NOW, added("2026-12-21", "20")))
        .isEqualTo(new ArrivalPlanSaveResult.Conflict(inventory.getArrivalPlan(ROSE)));
  }

  @Test
  @DisplayName("版の番号が違うときは、ほかの人が直したための違いを誤りにしない。行そのものの誤りは、先に返す（W12、BR10.4、BR10.6）")
  void checksSavedRowsOnlyForSameVersion() {
    List<Arrival> first = saved(save(0, NOW, added("2026-12-19", "20"))).arrivals();
    saved(save(1, NOW));

    assertThat(save(1, TOMORROW, row(first.getFirst(), "21")))
        .isInstanceOf(ArrivalPlanSaveResult.Conflict.class);
    assertThat(errors(save(1, TOMORROW, row(first.getFirst(), "x"), added("2026-12-19", "1"))))
        .containsExactly(
            inRow(0, "quantity", NOT_NON_NEGATIVE_INTEGER), inRow(1, "expectedOn", PAST_DATE));
  }

  @Test
  @DisplayName("登録のない花材には保存しない。確かめる順番は、行の誤り、花材、版の番号（W12）")
  void refusesUnknownMaterial() {
    assertThat(inventory.replaceArrivalPlan("ない花材", List.of(added("", "1")), 9, NOW))
        .isEqualTo(
            new ArrivalPlanSaveResult.InvalidInput(List.of(inRow(0, "expectedOn", REQUIRED))));
    assertThat(inventory.replaceArrivalPlan("ない花材", List.of(added("2026-12-19", "1")), 9, NOW))
        .isEqualTo(new ArrivalPlanSaveResult.MaterialNotFound());
    assertThat(plans.items).isEmpty();
  }

  private ArrivalPlanSaveResult save(int version, OffsetDateTime now, ArrivalInput... rows) {
    return inventory.replaceArrivalPlan(ROSE, List.of(rows), version, now);
  }

  private static ArrivalInput added(String expectedOn, String quantity) {
    return new ArrivalInput("", expectedOn, quantity);
  }

  private static ArrivalInput row(Arrival saved, String quantity) {
    return new ArrivalInput(saved.arrivalId(), saved.expectedOn().toString(), quantity);
  }

  private static org.assertj.core.groups.Tuple tuple(String date, int quantity) {
    return org.assertj.core.groups.Tuple.tuple(LocalDate.parse(date), quantity);
  }

  private static ArrivalPlanView saved(ArrivalPlanSaveResult result) {
    assertThat(result).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    return ((ArrivalPlanSaveResult.Saved) result).plan();
  }

  private static List<FieldError> errors(ArrivalPlanSaveResult result) {
    assertThat(result).isInstanceOf(ArrivalPlanSaveResult.InvalidInput.class);
    return ((ArrivalPlanSaveResult.InvalidInput) result).errors();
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

  /** 入荷予定の保存先の代わり。 */
  private static final class MemoryPlans implements ArrivalPlanRepository {

    private final Map<String, ArrivalPlan> items = new HashMap<>();

    /** 押さえて読んだあと、書く前に、ほかの人が足す記録。 */
    private Optional<ArrivalPlan> addedByOther = Optional.empty();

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
      return find(materialId);
    }

    @Override
    public boolean replace(ArrivalPlan next) {
      addedByOther.ifPresent(other -> items.put(other.materialId(), other));
      int current = find(next.materialId()).map(ArrivalPlan::version).orElse(0);
      if (current != next.version() - 1) {
        return false;
      }
      items.put(next.materialId(), next);
      return true;
    }

    @Override
    public void remove(String materialId) {
      items.remove(materialId);
    }
  }

  /** 在庫の保存先の代わり。バラだけ入力してあり、書き換えられたかを覚える。 */
  private static final class CountedOnce implements StockRepository {

    private static final OffsetDateTime COUNTED = NOW.minusDays(1);

    private boolean replaced;

    @Override
    public Optional<Stock> find(String materialId) {
      return Optional.of(new Stock(ROSE, List.of(), COUNTED, COUNTED, 1));
    }

    @Override
    public List<Stock> findAll() {
      return List.of();
    }

    @Override
    public Optional<Stock> findForUpdate(String materialId) {
      return find(materialId);
    }

    @Override
    public boolean replace(Stock next) {
      replaced = true;
      return true;
    }

    @Override
    public void remove(String materialId) {
      replaced = true;
    }
  }
}
