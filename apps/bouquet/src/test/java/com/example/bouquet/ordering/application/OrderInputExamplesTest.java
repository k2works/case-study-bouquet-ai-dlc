package com.example.bouquet.ordering.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.OrderInputExamples;
import com.example.bouquet.ordering.OrderInputExamples.Expected;
import com.example.bouquet.ordering.OrderInputExamples.Row;
import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.MaterialDemand;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.OrderState;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** 入力の例の表の、比べ方 (1)（SD24、NFR7.20、NFR12.13）。 */
@Tag("u4")
@DisplayName("入力の例の表と、Ordering の確かめ")
class OrderInputExamplesTest {

  private static final String BOUQUET = "b-examples";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");
  private static final Quote QUOTE =
      new Quote("見本の花束", 5_500, List.of(new Quote.Material("m-rose", "バラ（赤）", 5)));
  private static final List<Row> ROWS = OrderInputExamples.load(NOW.toLocalDate());

  private final MemoryOrders orders = new MemoryOrders();
  private final Ordering ordering = new Ordering(orders, new Shop());

  static Stream<Row> rows() {
    return ROWS.stream();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("rows")
  @DisplayName("checkOrder の答えの、欄と誤りの種類の並びが、表のとおり")
  void checksLikeTheTable(Row row) {
    OrderCheckResult result = ordering.checkOrder(row.input(BOUQUET), NOW);

    assertThat(errorsOf(result)).as(row.note()).isEqualTo(row.expected());
    assertThat(orders.items).isEmpty();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("rows")
  @DisplayName("placeOrder の答えが、表から Q9 の手順で作った期待のとおり。行ごとに新しい submissionKey で呼ぶ")
  void placesLikeTheTable(Row row) {
    List<Expected> rest =
        row.expected().stream().filter(error -> !"outOfRange".equals(error.kind())).toList();
    boolean outOfRange = rest.size() < row.expected().size();

    PlacementResult result =
        ordering.placeOrder(row.input(BOUQUET), QUOTE, "key-" + row.id(), OrderChannel.WEB, NOW);

    if (!rest.isEmpty()) {
      assertThat(result)
          .isInstanceOfSatisfying(
              PlacementResult.InvalidInput.class,
              invalid ->
                  assertThat(invalid.errors().stream().map(Expected::of).toList()).isEqualTo(rest));
    } else if (outOfRange) {
      assertThat(result).isInstanceOf(PlacementResult.DeliveryDateOutOfRange.class);
    } else {
      assertThat(result).isInstanceOf(PlacementResult.Placed.class);
    }
  }

  @Test
  @DisplayName("(a) 表と答えに出る組は、getInputRules から作った「欄ごとに出てよい種類」の中にあり、一覧の組はどれも表に 1 回以上出る")
  void usesEveryAllowedPair() {
    Set<Expected> allowed = allowedPairs(ordering.getInputRules());
    Set<Expected> seen = new LinkedHashSet<>();
    for (Row row : ROWS) {
      seen.addAll(row.expected());
      seen.addAll(errorsOf(ordering.checkOrder(row.input(BOUQUET), NOW)));
    }

    assertThat(allowed).containsAll(seen);
    assertThat(seen).containsAll(allowed);
  }

  @Test
  @DisplayName("(b) 誤りにならない行が、上限ちょうど、数字 10 個と 11 個、20 文字の電話番号、改行を含む住所とメッセージ、幅のない文字と絵文字の合わせ字の名前を含む")
  void hasRowsWithoutErrors() {
    List<Row> fine = ROWS.stream().filter(row -> row.expected().isEmpty()).toList();

    assertThat(fine)
        .extracting(Row::id)
        .contains(
            "ok-name-50",
            "ok-name-heavy-50",
            "ok-name-zero-width-and-emoji",
            "ok-address-message-200-with-breaks",
            "ok-message-heavy-200",
            "ok-phone-10-digits",
            "ok-phone-11-digits-20-chars",
            "ok-email-254");
    assertThat(fine)
        .anySatisfy(row -> assertThat(row.values().get("recipient.phone")).hasSize(20))
        .anySatisfy(row -> assertThat(row.values().get("recipient.address")).contains("\n"))
        .anySatisfy(row -> assertThat(row.values().get("message")).contains("\n"))
        .anySatisfy(row -> assertThat(row.values().get("recipient.name")).contains("\u200b"));
  }

  @Test
  @DisplayName("表の行が足りる。欄ごとに 1 行以上で値を変え、serverOnly の行には理由がある。行の名前は重ならない")
  void hasEnoughRows() {
    for (String field : OrderInputExamples.FIELDS) {
      assertThat(ROWS)
          .as(field)
          .anySatisfy(
              row -> assertThat(row.expected()).extracting(Expected::field).contains(field));
    }
    assertThat(ROWS)
        .filteredOn(row -> !row.onScreen())
        .allSatisfy(row -> assertThat(row.note()).contains("画面から"));
    assertThat(ROWS).extracting(Row::scope).containsOnly("both", "serverOnly");
    assertThat(ROWS).extracting(Row::id).doesNotHaveDuplicates();
    assertThat(ROWS)
        .filteredOn(row -> !row.expected().isEmpty())
        .allSatisfy(row ->
            assertThat(row.messages().keySet())
                .containsExactlyInAnyOrderElementsOf(
                    row.expected().stream().map(Expected::field).toList()));
  }

  /** getInputRules から、欄ごとに出てよい種類の一覧を作る。届け日の範囲は FieldRule にないので足す。 */
  private static Set<Expected> allowedPairs(InputRuleSet rules) {
    Set<Expected> allowed = new LinkedHashSet<>();
    for (FieldRule rule : rules.fields()) {
      if (rule.required()) {
        allowed.add(new Expected(rule.field(), "required"));
      }
      if (rule.maxLength().isPresent() && !"phone".equals(rule.format())) {
        allowed.add(new Expected(rule.field(), "tooLong"));
      }
      if (rule.maxLength().isPresent()) {
        allowed.add(new Expected(rule.field(), "badFormat"));
      }
    }
    allowed.add(new Expected("deliveryDate", "outOfRange"));
    return allowed;
  }

  private static List<Expected> errorsOf(OrderCheckResult result) {
    return result instanceof OrderCheckResult.InvalidInput invalid
        ? invalid.errors().stream().map(Expected::of).toList()
        : List.of();
  }

  /** 商品の部品の代わり。「出す」の花束を 1 つだけ持つ。 */
  private static final class Shop extends ProductCatalog {

    private Shop() {
      super(null, null);
    }

    @Override
    public Optional<BouquetView> getBouquet(String bouquetId) {
      return Optional.of(
              new BouquetView(
                  BOUQUET, "見本の花束", 5_500, List.of(new BouquetView.Line("m-rose", 5)), true, 1))
          .filter(found -> found.bouquetId().equals(bouquetId));
    }

    @Override
    public List<MaterialView> listMaterials() {
      return List.of(new MaterialView("m-rose", "バラ（赤）", 5, 1));
    }

    @Override
    public Optional<BouquetView> lockBouquet(String bouquetId) {
      return getBouquet(bouquetId);
    }

    @Override
    public Set<String> lockMaterials(Collection<String> materialIds) {
      return Set.copyOf(materialIds);
    }
  }

  /** 受注の保存先の代わり。 */
  private static final class MemoryOrders implements OrderRepository {

    private final List<Order> items = new ArrayList<>();

    @Override
    public OrderNumber lockLastNumber() {
      return items.isEmpty() ? new OrderNumber(0) : items.getLast().number();
    }

    @Override
    public Optional<Order> findBySubmissionKey(String submissionKey) {
      return items.stream()
          .filter(order -> order.submissionKey().equals(submissionKey))
          .findFirst();
    }

    @Override
    public void add(Order order) {
      items.add(order);
    }

    @Override
    public List<ListedOrder> findPage(OrderSearch search) {
      return List.of();
    }

    @Override
    public int count(OrderSearch search) {
      return 0;
    }

    @Override
    public List<LocalDate> shippingDates(OrderSearch search) {
      return List.of();
    }

    @Override
    public Optional<FoundOrder> find(OrderNumber number) {
      return Optional.empty();
    }

    @Override
    public int cancel(OrderNumber number, LocalDate today, OffsetDateTime cancelledAt) {
      return 0;
    }

    @Override
    public Optional<OrderState> findState(OrderNumber number) {
      return Optional.empty();
    }

    @Override
    public List<MaterialDemand> sumDemand(LocalDate from, LocalDate to) {
      return List.of();
    }

    @Override
    public int countUsingBouquet(String bouquetId) {
      return 0;
    }

    @Override
    public int countUsingMaterial(String materialId) {
      return 0;
    }
  }
}
