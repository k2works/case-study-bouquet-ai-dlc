package com.example.bouquet.inventory.application;

import static com.example.bouquet.shared.FieldError.Kind.DUPLICATE_DATE;
import static com.example.bouquet.shared.FieldError.Kind.FUTURE_DATE;
import static com.example.bouquet.shared.FieldError.Kind.NOT_NON_NEGATIVE_INTEGER;
import static com.example.bouquet.shared.FieldError.Kind.REQUIRED;
import static com.example.bouquet.shared.FieldError.inRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockRepository;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@Tag("u3")
@DisplayName("現在の在庫の決まり")
class InventoryTest {

  private static final String ROSE = "m-rose";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T08:50:00+09:00");
  private static final LocalDate TODAY = LocalDate.parse("2026-12-19");

  private final MemoryStocks stocks = new MemoryStocks();
  private final Inventory inventory = new Inventory(stocks, null, new OnlyRose());

  @Test
  @DisplayName("入力した行を、入荷日の早い順に並べ、入力した日時と版の番号を付けて保存する（AC4.1.1、BR6.3）")
  void savesCountedStock() {
    StockView saved =
        saved(inventory.replaceStock(ROSE, rows("2026-12-19", "20", "2026-12-18", "40"), 0, NOW));

    assertThat(saved)
        .isEqualTo(
            new StockView(
                ROSE,
                List.of(new StockView.Lot(TODAY.minusDays(1), 40), new StockView.Lot(TODAY, 20)),
                NOW,
                1));
    assertThat(inventory.getStock(ROSE)).contains(saved);
    assertThat(stocks.items.get(ROSE).changedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("もう一度保存すると、足し合わせずに入れ替わる（AC4.1.6、BR6.1）")
  void replacesPreviousStock() {
    inventory.replaceStock(ROSE, rows("2026-12-18", "40", "2026-12-19", "20"), 0, NOW);

    StockView second =
        saved(inventory.replaceStock(ROSE, rows("2026-12-18", "30"), 1, NOW.plusHours(1)));

    assertThat(second.lots()).containsExactly(new StockView.Lot(TODAY.minusDays(1), 30));
    assertThat(second.countedAt()).isEqualTo(NOW.plusHours(1));
    assertThat(second.version()).isEqualTo(2);
  }

  @Test
  @DisplayName("内容が同じでも、入力した日時と版の番号は進む（BR6.3）")
  void advancesEvenWhenSame() {
    inventory.replaceStock(ROSE, rows("2026-12-18", "40"), 0, NOW);

    StockView second =
        saved(inventory.replaceStock(ROSE, rows("2026-12-18", "40"), 1, NOW.plusHours(1)));

    assertThat(second.version()).isEqualTo(2);
    assertThat(second.countedAt()).isEqualTo(NOW.plusHours(1));
  }

  @Test
  @DisplayName("行なしでも本数 0 でも、0 本の記録を作る。記録のない花材だけが未入力（AC4.1.4、BR6.4）")
  void distinguishesZeroFromNotEntered() {
    assertThat(inventory.getStock(ROSE)).isEmpty();

    StockView noRows = saved(inventory.replaceStock(ROSE, List.of(), 0, NOW));
    assertThat(noRows.lots()).isEmpty();
    assertThat(inventory.getStock(ROSE)).contains(noRows);

    StockView zero = saved(inventory.replaceStock(ROSE, rows("2026-12-19", "0"), 1, NOW));
    assertThat(zero.lots()).containsExactly(new StockView.Lot(TODAY, 0));
  }

  @Test
  @DisplayName("すべての在庫には、入力した花材だけが入る（CT7）")
  void listsEnteredStocks() {
    assertThat(inventory.listStocks()).isEmpty();

    StockView saved = saved(inventory.replaceStock(ROSE, rows("2026-12-18", "40"), 0, NOW));

    assertThat(inventory.listStocks()).containsExactly(saved);
  }

  @Test
  @DisplayName("行の誤りを、行の番号を付けてすべて返し、前の在庫を変えない（BR6.2）")
  void returnsEveryRowError() {
    StockView before = saved(inventory.replaceStock(ROSE, rows("2026-12-18", "40"), 0, NOW));

    StockSaveResult result =
        inventory.replaceStock(
            ROSE,
            rows(
                "",
                " ",
                "2026-12-20",
                "-1",
                "2026-12-18",
                "1.5",
                "2026-12-18",
                "3",
                "2026-12-18",
                "x",
                "きのう",
                "1"),
            1,
            NOW);

    assertThat(result)
        .isEqualTo(
            new StockSaveResult.InvalidInput(
                List.of(
                    inRow(0, "arrivedOn", REQUIRED),
                    inRow(0, "quantity", REQUIRED),
                    inRow(1, "arrivedOn", FUTURE_DATE),
                    inRow(1, "quantity", NOT_NON_NEGATIVE_INTEGER),
                    inRow(2, "quantity", NOT_NON_NEGATIVE_INTEGER),
                    inRow(3, "arrivedOn", DUPLICATE_DATE),
                    inRow(4, "arrivedOn", DUPLICATE_DATE),
                    inRow(4, "quantity", NOT_NON_NEGATIVE_INTEGER),
                    inRow(5, "arrivedOn", REQUIRED))));
    assertThat(inventory.getStock(ROSE)).contains(before);
  }

  @Test
  @DisplayName("入荷日は、日本時間の今日まで選べる（BR9.3）")
  void acceptsTodayInJapan() {
    OffsetDateTime justAfterMidnight = OffsetDateTime.parse("2026-12-20T00:00:00+09:00");

    saved(inventory.replaceStock(ROSE, rows("2026-12-20", "1"), 0, justAfterMidnight));
    assertThat(inventory.replaceStock(ROSE, rows("2026-12-21", "1"), 1, justAfterMidnight))
        .isInstanceOf(StockSaveResult.InvalidInput.class);
  }

  @Test
  @DisplayName("版の番号が違えば何も変えず、今の在庫と、先に変えた日時を返す（BR6.5）")
  void refusesStaleVersion() {
    StockView first = saved(inventory.replaceStock(ROSE, rows("2026-12-18", "40"), 0, NOW));

    for (int stale : new int[] {-1, 0, 2}) {
      assertThat(inventory.replaceStock(ROSE, rows("2026-12-18", "1"), stale, NOW.plusHours(1)))
          .isEqualTo(new StockSaveResult.Conflict(Optional.of(first), Optional.of(NOW)));
    }
    assertThat(inventory.getStock(ROSE)).contains(first);
  }

  @Test
  @DisplayName("登録のない花材には保存しない。行に誤りがあれば、先にそれを返す（W5）")
  void refusesUnknownMaterial() {
    assertThat(inventory.replaceStock("ない花材", rows("2026-12-18", "1"), 0, NOW))
        .isEqualTo(new StockSaveResult.MaterialNotFound());
    assertThat(inventory.replaceStock("ない花材", rows("", "1"), 0, NOW))
        .isEqualTo(new StockSaveResult.InvalidInput(List.of(inRow(0, "arrivedOn", REQUIRED))));

    assertThat(stocks.items).isEmpty();
  }

  /** 入荷日と本数を交互に並べたものから、行を作る。 */
  private static List<LotInput> rows(String... values) {
    LotInput[] rows = new LotInput[values.length / 2];
    for (int i = 0; i < rows.length; i++) {
      rows[i] = new LotInput(values[2 * i], values[2 * i + 1]);
    }
    return List.of(rows);
  }

  private static StockView saved(StockSaveResult result) {
    assertThat(result).isInstanceOf(StockSaveResult.Saved.class);
    return ((StockSaveResult.Saved) result).stock();
  }

  /** 花材の部品の代わり。バラだけが登録されている。 */
  private static final class OnlyRose extends ProductCatalog {

    private OnlyRose() {
      super(null, null);
    }

    @Override
    public List<MaterialView> listMaterials() {
      return List.of(new MaterialView(ROSE, "バラ（赤）", 5, 1));
    }

    @Override
    public Set<String> lockMaterials(Collection<String> materialIds) {
      return materialIds.contains(ROSE) ? Set.of(ROSE) : Set.of();
    }
  }

  private static final class MemoryStocks implements StockRepository {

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
      return find(materialId);
    }

    @Override
    public boolean replace(Stock next) {
      int current = find(next.materialId()).map(Stock::version).orElse(0);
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
}
