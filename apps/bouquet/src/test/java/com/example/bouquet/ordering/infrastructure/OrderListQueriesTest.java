package com.example.bouquet.ordering.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("u5")
@DisplayName("受注の一覧と内容の読み取り")
class OrderListQueriesTest {

  /** 12/19 の朝。昨日は 12/18。 */
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");

  private static final LocalDate FIRST_SHIPPING = LocalDate.parse("2026-12-08");

  private static final OfferedBouquet SPRING =
      new OfferedBouquet(
          "b-spring",
          "春のバラの花束",
          5500,
          List.of(new RequiredMaterial("m-gypsophila", 3), new RequiredMaterial("m-rose", 5)));

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private OrderRepository orders;
  private TransactionTemplate unit;
  private final List<Order> added = new ArrayList<>();

  @BeforeEach
  void open() {
    dataSource = DatabaseFile.dataSource(varDir);
    JdbcClient client = JdbcClient.create(dataSource);
    new DatabaseSchema(client).prepare();
    orders = new JdbcOrderRepository(client);
    unit = new TransactionTemplate(new JdbcTransactionManager(dataSource));
  }

  @AfterEach
  void close() {
    dataSource.close();
  }

  /**
   * 場合ごとに、期待する出荷日の始まりと終わり（どちらも含む）と、出荷日の新しい順かを、決まりから直接書く。試験の対象の {@code OrderSearch}
   * からは取らない。始まりが終わりより後の場合は、当てはまる受注がない。
   */
  static Stream<Arguments> cases() {
    return Stream.of(
        Arguments.of("今日以降、絞り込みなし", false, null, null, "2026-12-19", "2026-12-29", false),
        Arguments.of(
            "今日以降、届け日 12/23", false, "2026-12-23", null, "2026-12-22", "2026-12-22", false),
        Arguments.of(
            "今日以降、出荷日 12/22", false, null, "2026-12-22", "2026-12-22", "2026-12-22", false),
        Arguments.of(
            "今日以降、届け日 12/23 と出荷日 12/22",
            false,
            "2026-12-23",
            "2026-12-22",
            "2026-12-22",
            "2026-12-22",
            false),
        Arguments.of(
            "今日以降、合わない届け日と出荷日",
            false,
            "2026-12-24",
            "2026-12-22",
            "2026-12-23",
            "2026-12-22",
            false),
        Arguments.of("今日以降、受注のない出荷日", false, null, "2026-12-31", "2026-12-31", "2026-12-31", false),
        Arguments.of("過去、絞り込みなし", true, null, null, "2026-12-08", "2026-12-18", true),
        Arguments.of("過去、届け日 12/15", true, "2026-12-15", null, "2026-12-14", "2026-12-14", true),
        Arguments.of("過去、出荷日 12/14", true, null, "2026-12-14", "2026-12-14", "2026-12-14", true),
        Arguments.of(
            "過去、届け日 12/15 と出荷日 12/14",
            true,
            "2026-12-15",
            "2026-12-14",
            "2026-12-14",
            "2026-12-14",
            true),
        Arguments.of(
            "過去、届け日 12/19（出荷日は昨日）", true, "2026-12-19", null, "2026-12-18", "2026-12-18", true));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cases")
  @DisplayName("すべてのページをつなぐと、範囲と絞り込みに合う受注を決まりの順に並べたものになる。件数はその数（PD23、BR29.2、BR29.5）")
  void readsEveryPage(
      String name,
      boolean past,
      String delivery,
      String shipping,
      String firstShipping,
      String lastShipping,
      boolean newestFirst) {
    addSample();
    OrderSearch search = search(past, delivery, shipping, 1);
    List<String> expected = expected(firstShipping, lastShipping, newestFirst);

    int count = orders.count(search);
    List<String> joined = new ArrayList<>();
    for (int page = 1; page <= OrderSearch.lastPage(count); page++) {
      List<ListedOrder> found = orders.findPage(search(past, delivery, shipping, page));
      assertThat(found).hasSizeLessThanOrEqualTo(OrderSearch.PAGE_SIZE);
      found.forEach(order -> joined.add(order.number().text()));
    }

    assertThat(count).isEqualTo(expected.size());
    assertThat(joined).isEqualTo(expected);
    assertThat(numbers(orders.findPage(withoutPage(search)))).isEqualTo(expected);
  }

  @Test
  @DisplayName("今日以降は 2 ページ。最後より大きいページは最後のページに丸めて読み、0 件では 1 ページ目が空")
  void roundsPageBeforeReading() {
    addSample();
    OrderSearch search = search(false, null, null, 9);
    int count = orders.count(search);

    List<ListedOrder> last = orders.findPage(search.onPageWithin(count));

    assertThat(OrderSearch.lastPage(count)).isEqualTo(2);
    assertThat(numbers(last))
        .isEqualTo(
            expected("2026-12-19", "2026-12-29", false).subList(OrderSearch.PAGE_SIZE, count));
    OrderSearch none = search(false, null, "2026-12-31", 5);
    assertThat(orders.count(none)).isZero();
    assertThat(orders.findPage(none.onPageWithin(0))).isEmpty();
  }

  @Test
  @DisplayName("今日の受注は今日以降に、昨日の受注は過去に入る。A-9999 の次に A-10000 が並ぶ")
  void splitsAtToday() {
    addSample();

    List<ListedOrder> upcoming = orders.findPage(withoutPage(search(false, null, null, 1)));
    List<ListedOrder> past = orders.findPage(withoutPage(search(true, null, null, 1)));

    assertThat(upcoming.getFirst().shippingDate()).isEqualTo(NOW.toLocalDate());
    assertThat(upcoming).allMatch(order -> !order.shippingDate().isBefore(NOW.toLocalDate()));
    assertThat(past.getFirst().shippingDate()).isEqualTo(NOW.toLocalDate().minusDays(1));
    assertThat(past).allMatch(order -> order.shippingDate().isBefore(NOW.toLocalDate()));
    assertThat(numbers(upcoming)).containsSubsequence("A-9999", "A-10000");
  }

  @Test
  @DisplayName(
      "並びは SQL で決まる。今日以降は出荷日の近い順、過去は新しい順で、同じ出荷日は受注日時の早い順、同じなら受注番号の数の順（BR29.2 の例。A-9999 の次が A-10000）")
  void sortsLikeExample() {
    unit.executeWithoutResult(_ -> {
      add(1, LocalDate.parse("2026-12-18"), at(0));
      add(2, LocalDate.parse("2026-12-17"), at(23));
      add(10_000, LocalDate.parse("2026-12-17"), at(0));
      add(3, LocalDate.parse("2026-12-16"), at(0));
      add(9_999, LocalDate.parse("2026-12-17"), at(0));
      add(11, LocalDate.parse("2026-12-21"), at(0));
      add(12, LocalDate.parse("2026-12-20"), at(23));
      add(10_010, LocalDate.parse("2026-12-20"), at(0));
      add(13, LocalDate.parse("2026-12-19"), at(0));
      add(9_910, LocalDate.parse("2026-12-20"), at(0));
    });

    assertThat(numbers(orders.findPage(search(true, null, null, 1))))
        .containsExactly("A-0001", "A-9999", "A-10000", "A-0002", "A-0003");
    assertThat(numbers(orders.findPage(search(false, null, null, 1))))
        .containsExactly("A-0013", "A-9910", "A-10010", "A-0012", "A-0011");
  }

  @Test
  @DisplayName("選べる出荷日は、範囲の中の重ならない出荷日を範囲の向きに並べたもの。もう一方の絞り込みに左右されない（BR29.4）")
  void listsShippingDates() {
    addSample();

    List<LocalDate> upcoming = orders.shippingDates(search(false, "2026-12-23", "2026-12-22", 1));
    List<LocalDate> past = orders.shippingDates(search(true, null, "2026-12-14", 1));

    assertThat(upcoming)
        .isEqualTo(
            IntStream.rangeClosed(19, 29).mapToObj(day -> LocalDate.of(2026, 12, day)).toList());
    assertThat(past)
        .isEqualTo(
            IntStream.iterate(18, day -> day >= 8, day -> day - 1)
                .mapToObj(day -> LocalDate.of(2026, 12, day))
                .toList());
  }

  @Test
  @DisplayName("過去の受注 1,000 件でも、1 ページは 50 行、件数は 1 つの数、選べる日は日の数だけを読む（SC15、NFR2.16）")
  void readsOnePageOfThousand() {
    unit.executeWithoutResult(_ -> {
      for (int number = 1; number <= 1_000; number++) {
        add(number, LocalDate.parse("2026-12-18").minusDays(number % 40), at(number % 5));
      }
    });
    OrderSearch search = search(true, null, null, 3);

    assertThat(orders.findPage(search)).hasSize(OrderSearch.PAGE_SIZE);
    assertThat(orders.count(search)).isEqualTo(1_000);
    assertThat(orders.shippingDates(search)).hasSize(40);
    assertThat(numbers(orders.findPage(search)))
        .isEqualTo(expected("2026-11-09", "2026-12-18", true).subList(100, 150));
  }

  @Test
  @Tag("u9")
  @DisplayName("受注を 1 件、注文時の花束と必要な花材を添えて読む。受け付けた受注の取り消した日時は空。ない番号は空（PD25、LC27）")
  void findsOneOrder() {
    addSample();

    Optional<FoundOrder> found = orders.find(new OrderNumber(10_000));

    assertThat(found).contains(new FoundOrder(added.get(120), "accepted", Optional.empty()));
    assertThat(found.orElseThrow().order().bouquet().materials())
        .containsExactly(
            new RequiredMaterial("m-gypsophila", 3), new RequiredMaterial("m-rose", 5));
    assertThat(orders.find(new OrderNumber(5_000))).isEmpty();
  }

  @Test
  @DisplayName("SQL とスクリプトの形の文字は値として保存し、そのまま読む。問い合わせは変わらない（SD29）")
  void keepsSymbolsAsValues() {
    String strange = "' OR '1'='1'; DROP TABLE orders; -- <script>alert(1)</script>";
    unit.executeWithoutResult(_ -> addNamed(1, strange));

    List<ListedOrder> found = orders.findPage(search(false, null, null, 1));

    assertThat(found).extracting(ListedOrder::recipientName).containsExactly(strange);
    assertThat(orders.find(new OrderNumber(1)).orElseThrow().order().recipient().name())
        .isEqualTo(strange);
    assertThat(orders.count(search(false, null, null, 1))).isEqualTo(1);
  }

  /** 12/08 から 12/29 に出荷する 120 件と、今日に出荷する A-9999 と A-10000。受注日時は 3 通りで、同じ出荷日、同じ受注日時の受注がある。 */
  private void addSample() {
    unit.executeWithoutResult(_ -> {
      for (int number = 1; number <= 120; number++) {
        add(number, FIRST_SHIPPING.plusDays(number % 22), at(number % 3));
      }
      add(10_000, NOW.toLocalDate(), at(0));
      add(9_999, NOW.toLocalDate(), at(0));
    });
  }

  private void add(int number, LocalDate shippingDate, OffsetDateTime orderedAt) {
    Order order =
        new Order(
            new OrderNumber(number),
            "key-" + number,
            "web",
            orderedAt,
            shippingDate.plusDays(1),
            SPRING,
            new Recipient("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new Customer("見本 花子", "000-0000-0001", ""));
    orders.add(order);
    added.add(order);
  }

  private void addNamed(int number, String recipientName) {
    orders.add(
        new Order(
            new OrderNumber(number),
            "key-" + number,
            "web",
            at(0),
            LocalDate.parse("2026-12-22"),
            SPRING,
            new Recipient(recipientName, "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new Customer("見本 花子", "000-0000-0001", "")));
  }

  /**
   * 試験の側で作る期待の並び。入れた受注のうち、出荷日が始まりから終わりまで（どちらも含む）のものを、BR29.2 のとおり並べる。出荷日の向きは {@code newestFirst}
   * で決め、同じ出荷日は受注日時の早い順、受注番号の数の順。
   */
  private List<String> expected(String firstShipping, String lastShipping, boolean newestFirst) {
    LocalDate first = LocalDate.parse(firstShipping);
    LocalDate last = LocalDate.parse(lastShipping);
    Comparator<Order> byShipping = Comparator.comparing(Order::shippingDate);
    Comparator<Order> order =
        (newestFirst ? byShipping.reversed() : byShipping)
            .thenComparing(Order::orderedAt)
            .thenComparingInt(found -> found.number().value());
    return added.stream()
        .filter(found -> !found.shippingDate().isBefore(first))
        .filter(found -> !found.shippingDate().isAfter(last))
        .sorted(order)
        .map(found -> found.number().text())
        .toList();
  }

  private static OrderSearch search(boolean past, String delivery, String shipping, int page) {
    Optional<LocalDate> deliveryDate = Optional.ofNullable(delivery).map(LocalDate::parse);
    Optional<LocalDate> shippingDate = Optional.ofNullable(shipping).map(LocalDate::parse);
    OptionalInt shown = OptionalInt.of(page);
    return past
        ? OrderSearch.past(NOW, deliveryDate, shippingDate, shown)
        : OrderSearch.upcoming(NOW, deliveryDate, shippingDate, shown);
  }

  private static OrderSearch withoutPage(OrderSearch search) {
    return new OrderSearch(
        search.scopeFirst(),
        search.scopeEnd(),
        search.first(),
        search.end(),
        search.newestFirst(),
        search.appliedDeliveryDate(),
        search.appliedShippingDate(),
        OptionalInt.empty());
  }

  private static OffsetDateTime at(int hours) {
    return OffsetDateTime.parse("2026-12-01T10:00:00+09:00").plusHours(hours);
  }

  private static List<String> numbers(List<ListedOrder> found) {
    return found.stream().map(order -> order.number().text()).toList();
  }
}
