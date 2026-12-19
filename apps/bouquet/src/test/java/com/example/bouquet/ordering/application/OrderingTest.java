package com.example.bouquet.ordering.application;

import static com.example.bouquet.shared.FieldError.outOfRange;
import static com.example.bouquet.shared.FieldError.required;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderInput.CustomerInput;
import com.example.bouquet.ordering.application.OrderInput.RecipientInput;
import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.MaterialDemand;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("注文の決まり")
class OrderingTest {

  private static final String SPRING = "b-spring";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");
  private static final BouquetView.Line ROSES = new BouquetView.Line("m-rose", 5);
  private static final BouquetView.Line GYPSOPHILAS = new BouquetView.Line("m-gypsophila", 3);
  private static final BouquetView SPRING_NOW =
      new BouquetView(SPRING, "春のバラの花束", 5_500, List.of(ROSES, GYPSOPHILAS), true, 1);
  private static final Quote SPRING_QUOTE =
      new Quote(
          "春のバラの花束",
          5_500,
          List.of(
              new Quote.Material("m-rose", "バラ（赤）", 5),
              new Quote.Material("m-gypsophila", "カスミソウ", 3)));

  private final Shop shop = new Shop();
  private final MemoryOrders orders = new MemoryOrders();
  private final Ordering ordering = new Ordering(orders, shop);

  @ParameterizedTest
  @CsvSource({
    "2026-12-19T00:00:00+09:00, 2026-12-22, 2027-01-18",
    "2026-12-19T23:59:59+09:00, 2026-12-22, 2027-01-18",
    "2026-12-20T00:00:00+09:00, 2026-12-23, 2027-01-19",
    "2028-01-30T12:00:00+09:00, 2028-02-02, 2028-02-29",
    "2027-01-30T12:00:00+09:00, 2027-02-02, 2027-03-01"
  })
  @DisplayName("届け日は、日本時間の注文日の 3 日後から 30 日後まで。年末とうるう日をまたいでも同じ（BR3.2、AC2.2.1、NFR14.2）")
  void offersTwentyEightDays(OffsetDateTime now, LocalDate first, LocalDate last) {
    assertThat(ordering.getDeliveryRange(now)).isEqualTo(new DeliveryRange(first, last));
  }

  @ParameterizedTest
  @CsvSource({
    "2026-12-19T09:40:00+09:00, 2026-12-22, 2026-12-21",
    "2026-12-19T09:40:00+09:00, 2027-01-01, 2026-12-31",
    "2026-12-19T09:40:00+09:00, 2027-01-18, 2027-01-17",
    "2028-02-10T09:40:00+09:00, 2028-03-01, 2028-02-29"
  })
  @DisplayName("正しい注文には、花束の今の内容と、届け日の前日の出荷日を返し、何も保存しない（BR3.3、AC2.2.2）")
  void quotesCurrentBouquet(OffsetDateTime now, String deliveryDate, LocalDate shippingDate) {
    OrderCheckResult result = ordering.checkOrder(input(SPRING, " " + deliveryDate + " "), now);

    assertThat(result)
        .isEqualTo(
            new OrderCheckResult.Ok(SPRING_QUOTE, LocalDate.parse(deliveryDate), shippingDate));
    assertThat(orders.items).isEmpty();
  }

  @Test
  @DisplayName("空か空白だけの必須の欄を、画面の順にすべて返す。メッセージとメールアドレスは空でよい（BR3.1、AC2.2.3）")
  void returnsEveryMissingField() {
    OrderInput blank =
        new OrderInput(
            SPRING, "", new RecipientInput(" ", "　", null), " ", new CustomerInput("", "\n", null));

    assertThat(ordering.checkOrder(blank, NOW))
        .isEqualTo(
            new OrderCheckResult.InvalidInput(
                List.of(
                    required("deliveryDate"),
                    required("recipient.name"),
                    required("recipient.address"),
                    required("recipient.phone"),
                    required("customer.name"),
                    required("customer.phone"))));
    assertThat(ordering.checkOrder(input(SPRING, "あさって"), NOW))
        .isEqualTo(new OrderCheckResult.InvalidInput(List.of(required("deliveryDate"))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"2026-12-21", "2027-01-19", "2026-12-19", "2025-12-22"})
  @DisplayName("届け日が範囲の外なら、ほかの誤りと一緒に返す（BR3.2）")
  void refusesDatesOutOfRange(String deliveryDate) {
    OrderInput input =
        new OrderInput(
            SPRING,
            deliveryDate,
            new RecipientInput("見本 一郎", "", "000-0000-0000"),
            "",
            new CustomerInput("見本 花子", "000-0000-0001", ""));

    assertThat(ordering.checkOrder(input, NOW))
        .isEqualTo(
            new OrderCheckResult.InvalidInput(
                List.of(outOfRange("deliveryDate"), required("recipient.address"))));
  }

  @Test
  @DisplayName("花束が「出さない」か、ないときは注文できない。入力の誤りがあれば、先にそれを返す")
  void refusesUnavailableBouquet() {
    assertThat(ordering.checkOrder(input("ない花束", "2026-12-22"), NOW))
        .isEqualTo(new OrderCheckResult.NotOrderable());

    shop.bouquet = changed("春のバラの花束", 5_500, false, ROSES, GYPSOPHILAS);

    assertThat(ordering.checkOrder(input(SPRING, "2026-12-22"), NOW))
        .isEqualTo(new OrderCheckResult.NotOrderable());
    assertThat(ordering.checkOrder(input(SPRING, ""), NOW))
        .isInstanceOf(OrderCheckResult.InvalidInput.class);
  }

  @Test
  @DisplayName("確定すると受注番号を返し、注文時の花束名、価格、本数を写し、文字の前後の空白を除いて保存する（BR4.5、AC2.4.1）")
  void placesOrder() {
    OrderInput input =
        new OrderInput(
            SPRING,
            "2026-12-22",
            new RecipientInput(" 見本　一郎 ", "架空県見本市 1-2-3\r\n見本ビル 4 階　", " 000-0000-0000"),
            "　",
            new CustomerInput("見本 花子 ", "000-0000-0001 ", " "));

    PlacementResult result = place(input, SPRING_QUOTE, "key-1");

    assertThat(result)
        .isEqualTo(
            new PlacementResult.Placed("A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false));
    assertThat(orders.items)
        .containsExactly(
            new Order(
                new OrderNumber(1),
                "key-1",
                "web",
                NOW,
                LocalDate.parse("2026-12-22"),
                new OfferedBouquet(
                    SPRING,
                    "春のバラの花束",
                    5_500,
                    List.of(
                        new RequiredMaterial("m-rose", 5),
                        new RequiredMaterial("m-gypsophila", 3))),
                new Recipient("見本　一郎", "架空県見本市 1-2-3\n見本ビル 4 階", "000-0000-0000"),
                "",
                new Customer("見本 花子", "000-0000-0001", "")));
  }

  @Test
  @DisplayName("確定のときは、必須、届け日、花束、価格と構成の順に確かめ直し、最初の理由だけを返す（BR4.3、AC2.4.3）")
  void checksAgainInOrder() {
    Quote oldQuote = new Quote("春のバラの花束", 5_000, SPRING_QUOTE.materials());
    OrderInput missing =
        new OrderInput(
            "ない花束",
            "2026-12-21",
            new RecipientInput("", "住所", "000-0000-0000"),
            "",
            new CustomerInput("見本 花子", "", ""));

    assertThat(place(missing, oldQuote, "key-1"))
        .isEqualTo(
            new PlacementResult.InvalidInput(
                List.of(required("recipient.name"), required("customer.phone"))));
    assertThat(place(input("ない花束", "2026-12-21"), oldQuote, "key-1"))
        .isEqualTo(
            new PlacementResult.DeliveryDateOutOfRange(
                new DeliveryRange(LocalDate.parse("2026-12-22"), LocalDate.parse("2027-01-18"))));
    assertThat(place(input("ない花束", "2026-12-22"), oldQuote, "key-1"))
        .isEqualTo(new PlacementResult.NotOrderable());
    assertThat(place(input(SPRING, "2026-12-22"), oldQuote, "key-1"))
        .isEqualTo(new PlacementResult.QuoteChanged(oldQuote, SPRING_QUOTE));

    assertThat(orders.items).isEmpty();
    assertThat(place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1"))
        .as("断った注文では、番号を増やさない")
        .isInstanceOfSatisfying(
            PlacementResult.Placed.class,
            placed -> assertThat(placed.orderNumber()).isEqualTo("A-0001"));
  }

  @Test
  @DisplayName("確認のあとに「出さない」になっていたら、受注を作らない")
  void refusesBouquetHiddenAfterCheck() {
    shop.bouquet = changed("春のバラの花束", 5_500, false, ROSES, GYPSOPHILAS);

    assertThat(place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1"))
        .isEqualTo(new PlacementResult.NotOrderable());
    assertThat(orders.items).isEmpty();
  }

  @Test
  @DisplayName("本数か花材が変わっていたら、前と今を返す。今の内容を渡せば確定できる")
  void returnsChangedQuote() {
    BouquetView.Line oneMoreRose = new BouquetView.Line("m-rose", 6);
    for (BouquetView now :
        List.of(
            changed("春のバラの花束", 5_500, true, oneMoreRose, GYPSOPHILAS),
            changed("春のバラの花束", 5_500, true, ROSES),
            changed("春のバラの花束", 5_500, true, ROSES, new BouquetView.Line("m-tulip", 3)))) {
      shop.bouquet = now;

      PlacementResult result = place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

      assertThat(result).isInstanceOf(PlacementResult.QuoteChanged.class);
      assertThat(((PlacementResult.QuoteChanged) result).before()).isEqualTo(SPRING_QUOTE);
    }
    assertThat(orders.items).isEmpty();

    PlacementResult.QuoteChanged last =
        (PlacementResult.QuoteChanged) place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    assertThat(place(input(SPRING, "2026-12-22"), last.current(), "key-1"))
        .isInstanceOf(PlacementResult.Placed.class);
  }

  @Test
  @DisplayName("構成の並びと名前だけの違いは、変わったとみなさず、今の花束名を写す（BR4.3）")
  void ignoresOrderOfRecipeAndNames() {
    shop.bouquet = changed("春いちばんの花束", 5_500, true, GYPSOPHILAS, ROSES);
    shop.roseName = "赤いバラ";

    assertThat(place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1"))
        .isEqualTo(
            new PlacementResult.Placed("A-0001", "春いちばんの花束", LocalDate.parse("2026-12-22"), false));
  }

  @Test
  @DisplayName("同じ値の送り直しは、ほかの確かめをせずに、受け付けた受注を返す。新しい受注は作らない（BR4.1、AC2.4.2）")
  void returnsAcceptedOrderForSameKey() {
    OrderInput input = input(SPRING, "2026-12-22");
    PlacementResult first = place(input, SPRING_QUOTE, "key-1");
    shop.bouquet = changed("別の名前", 9_999, false, ROSES);

    PlacementResult second =
        ordering.placeOrder(input, SPRING_QUOTE, "key-1", OrderChannel.WEB, NOW.plusDays(20));

    assertThat(first).isInstanceOf(PlacementResult.Placed.class);
    assertThat(second).isEqualTo(first);
    assertThat(orders.items).hasSize(1);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8})
  @DisplayName("送り直した内容が 1 つでも違えば、受け付けた内容のまま「違う」の印だけを付ける（BR4.2）")
  void marksDifferentContents(int changedField) {
    String[] accepted = {
      SPRING,
      "2026-12-22",
      "見本 一郎",
      "架空県見本市 1-2-3",
      "000-0000-0000",
      "おめでとう",
      "見本 花子",
      "000-0000-0001",
      "mihon@example.com"
    };
    place(input(accepted), SPRING_QUOTE, "key-1");
    String[] corrected = accepted.clone();
    corrected[changedField] = changedField == 1 ? "2026-12-25" : "";

    assertThat(place(input(corrected), SPRING_QUOTE, "key-1"))
        .isEqualTo(
            new PlacementResult.Placed("A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), true));
    assertThat(orders.items).hasSize(1);
    assertThat(orders.items.getFirst().deliveryDate()).isEqualTo("2026-12-22");
  }

  @Test
  @DisplayName("前後の空白と、改行の送られ方だけの違いには、「違う」の印を付けない（BR4.2）")
  void ignoresSpacesAndLineBreaks() {
    place(
        input(SPRING, "2026-12-22", "一郎", "住所 1\r\n住所 2", "0", "1 行目\r\n2 行目", "花子", "1", ""),
        SPRING_QUOTE,
        "key-1");

    PlacementResult again =
        place(
            input(SPRING, " 2026-12-22", "一郎 ", "住所 1\n住所 2", "0", "1 行目\n2 行目\n", "　花子", "1", " "),
            SPRING_QUOTE,
            "key-1");

    assertThat(again)
        .isInstanceOfSatisfying(
            PlacementResult.Placed.class,
            placed -> assertThat(placed.differsFromAccepted()).isFalse());
  }

  @Test
  @DisplayName("文字にしても、個人情報は出ない（BR9.1）")
  void hidesPersonalInformation() {
    String mark = "目印";
    OrderInput input = input(SPRING, "2026-12-22", mark, mark, mark, mark, mark, mark, mark);
    place(input, SPRING_QUOTE, "key-1");

    assertThat(orders.items).hasSize(1);
    Order order = orders.items.getFirst();
    assertThat(
            List.of(
                input,
                input.recipient(),
                input.customer(),
                order,
                order.recipient(),
                order.customer()))
        .allSatisfy(value -> assertThat(value.toString()).doesNotContain(mark));
  }

  @Test
  @DisplayName("今日以降の一覧は、日本時間の今日に出荷する受注から始まり、件数を添える。文字にしても届け先の名前は出ない（BR5.1、CT5、BR9.1）")
  void listsUpcomingOrders() {
    orders.listed.add(listed(1, "2026-12-19"));
    orders.listed.add(listed(2, "2026-12-20"));
    OffsetDateTime lastSecond = OffsetDateTime.parse("2026-12-19T23:59:59+09:00");

    OrderList today = ordering.listOrders(OrderScope.UPCOMING, lastSecond);
    OrderList tomorrow = ordering.listOrders(OrderScope.UPCOMING, lastSecond.plusSeconds(1));

    assertThat(today.totalCount()).isEqualTo(2);
    assertThat(today.orders())
        .containsExactly(
            new OrderSummary(
                "A-0001",
                NOW,
                "春のバラの花束",
                LocalDate.parse("2026-12-19"),
                LocalDate.parse("2026-12-20"),
                "目印",
                OrderChannel.WEB,
                OrderStatus.ACCEPTED),
            new OrderSummary(
                "A-0002",
                NOW,
                "春のバラの花束",
                LocalDate.parse("2026-12-20"),
                LocalDate.parse("2026-12-21"),
                "目印",
                OrderChannel.WEB,
                OrderStatus.ACCEPTED));
    assertThat(tomorrow.orders()).extracting(OrderSummary::orderNumber).containsExactly("A-0002");
    assertThat(tomorrow.totalCount()).isEqualTo(1);
    assertThat(today.toString()).doesNotContain("目印");
  }

  @Test
  @DisplayName("出庫予定は、決めた日の範囲のものを返す（CT6）")
  void returnsDemand() {
    LocalDate date = LocalDate.parse("2026-12-21");
    orders.demand.add(new MaterialDemand("m-rose", date, 5));

    assertThat(ordering.getDemand(date, date)).containsExactly(new Demand("m-rose", date, 5));
    assertThat(ordering.getDemand(date.plusDays(1), date.plusDays(2))).isEmpty();
  }

  private static ListedOrder listed(int number, String shippingDate) {
    LocalDate date = LocalDate.parse(shippingDate);
    return new ListedOrder(
        new OrderNumber(number), NOW, "春のバラの花束", date, date.plusDays(1), "目印", "web", "accepted");
  }

  private PlacementResult place(OrderInput input, Quote quote, String submissionKey) {
    return ordering.placeOrder(input, quote, submissionKey, OrderChannel.WEB, NOW);
  }

  private static OrderInput input(String bouquetId, String deliveryDate) {
    return input(
        bouquetId,
        deliveryDate,
        "見本 一郎",
        "架空県見本市 1-2-3",
        "000-0000-0000",
        "",
        "見本 花子",
        "000-0000-0001",
        "");
  }

  /** 花束、届け日、届け先の 3 つ、メッセージ、注文者の 3 つの順。 */
  private static OrderInput input(String... values) {
    return new OrderInput(
        values[0],
        values[1],
        new RecipientInput(values[2], values[3], values[4]),
        values[5],
        new CustomerInput(values[6], values[7], values[8]));
  }

  private static BouquetView changed(
      String name, int price, boolean listed, BouquetView.Line... recipe) {
    return new BouquetView(SPRING, name, price, List.of(recipe), listed, 2);
  }

  /** 商品の部品の代わり。花束は 1 つだけで、内容を途中で変えられる。 */
  private static final class Shop extends ProductCatalog {

    private BouquetView bouquet = SPRING_NOW;
    private String roseName = "バラ（赤）";

    private Shop() {
      super(null, null);
    }

    @Override
    public Optional<BouquetView> getBouquet(String bouquetId) {
      return Optional.of(bouquet).filter(found -> found.bouquetId().equals(bouquetId));
    }

    @Override
    public List<MaterialView> listMaterials() {
      return List.of(
          new MaterialView("m-gypsophila", "カスミソウ", 7, 1),
          new MaterialView("m-rose", roseName, 5, 1),
          new MaterialView("m-tulip", "チューリップ", 5, 1));
    }
  }

  private static final class MemoryOrders implements OrderRepository {

    private final List<Order> items = new ArrayList<>();
    private final List<ListedOrder> listed = new ArrayList<>();
    private final List<MaterialDemand> demand = new ArrayList<>();

    @Override
    public List<ListedOrder> findShippingFrom(LocalDate first) {
      return listed.stream().filter(order -> !order.shippingDate().isBefore(first)).toList();
    }

    @Override
    public List<MaterialDemand> sumDemand(LocalDate from, LocalDate to) {
      return demand.stream()
          .filter(found -> !found.shippingDate().isBefore(from))
          .filter(found -> !found.shippingDate().isAfter(to))
          .toList();
    }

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
  }
}
