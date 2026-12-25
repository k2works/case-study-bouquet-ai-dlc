package com.example.bouquet.ordering.application;

import static com.example.bouquet.shared.FieldError.outOfRange;
import static com.example.bouquet.shared.FieldError.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.ordering.application.OrderInput.CustomerInput;
import com.example.bouquet.ordering.application.OrderInput.RecipientInput;
import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.MaterialDemand;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.OrderState;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Tag("u1")
@Tag("u3")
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
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false, false));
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
            new PlacementResult.Placed(
                "A-0001", "春いちばんの花束", LocalDate.parse("2026-12-22"), false, false));
  }

  @Test
  @DisplayName("同じ値の送り直しは、ほかの確かめをせずに、受け付けた受注を返す。新しい受注は作らない（BR4.1、AC2.4.2）")
  void returnsAcceptedOrderForSameKey() {
    OrderInput input = input(SPRING, "2026-12-22");
    PlacementResult first = place(input, SPRING_QUOTE, "key-1");
    shop.bouquet = changed("別の名前", 9_999, false, ROSES);

    PlacementResult second =
        ordering.placeOrder(input, SPRING_QUOTE, "key-1", OrderChannel.WEB, NOW.plusDays(20));

    assertThat(first)
        .isEqualTo(
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false, false));
    assertThat(second)
        .isEqualTo(
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false, true));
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
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), true, true));
    assertThat(orders.items).hasSize(1);
    assertThat(orders.items.getFirst().deliveryDate()).isEqualTo("2026-12-22");
  }

  @Test
  @DisplayName("前後の空白と、改行の送られ方だけの違いには、「違う」の印を付けない（BR4.2）")
  void ignoresSpacesAndLineBreaks() {
    place(
        input(
            SPRING,
            "2026-12-22",
            "一郎",
            "住所 1\r\n住所 2",
            "000-0000-0000",
            "1 行目\r\n2 行目",
            "花子",
            "000-0000-0001",
            ""),
        SPRING_QUOTE,
        "key-1");

    PlacementResult again =
        place(
            input(
                SPRING,
                " 2026-12-22",
                "一郎\u00a0",
                "住所 1\n住所 2",
                "000-0000-0000",
                "1 行目\n2 行目\n",
                "　花子",
                "000-0000-0001",
                " "),
            SPRING_QUOTE,
            "key-1");

    assertThat(again)
        .isInstanceOfSatisfying(
            PlacementResult.Placed.class,
            placed -> assertThat(placed.differsFromAccepted()).isFalse());
  }

  @Test
  @Tag("u4")
  @DisplayName("4 つの断りの前とあとで、受注の数と次の受注番号が変わらない。断りの順は RD32 のとおり（RD32、CT4）")
  void refusesWithoutChangingOrders() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-first");
    Quote oldQuote = new Quote("春のバラの花束", 5_000, SPRING_QUOTE.materials());
    OrderInput badPhoneOutOfRange =
        input(
            SPRING,
            "2026-12-21",
            "見本 一郎",
            "架空県見本市 1-2-3",
            "000-0000-00",
            "",
            "見本 花子",
            "000-0000-0001",
            "");

    List<PlacementResult> refusals =
        List.of(
            place(badPhoneOutOfRange, oldQuote, "key-2"),
            place(input("ない花束", "2026-12-21"), oldQuote, "key-2"),
            place(input("ない花束", "2026-12-22"), oldQuote, "key-2"),
            place(input(SPRING, "2026-12-22"), oldQuote, "key-2"));

    assertThat(refusals)
        .extracting(result -> (Object) result.getClass())
        .containsExactly(
            PlacementResult.InvalidInput.class,
            PlacementResult.DeliveryDateOutOfRange.class,
            PlacementResult.NotOrderable.class,
            PlacementResult.QuoteChanged.class);
    assertThat(((PlacementResult.InvalidInput) refusals.getFirst()).errors())
        .as("確定の invalidInput には、届け日の範囲の外を入れない")
        .containsExactly(FieldError.badFormat("recipient.phone"));
    assertThat(orders.items).hasSize(1);
    assertThat(orders.lockLastNumber()).isEqualTo(new OrderNumber(1));
    assertThat(place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-2"))
        .isInstanceOfSatisfying(
            PlacementResult.Placed.class,
            placed -> assertThat(placed.orderNumber()).isEqualTo("A-0002"));
  }

  @Test
  @Tag("u4")
  @DisplayName(
      "新しい受注は resent なし、同じ内容の送り直しは resent だけ、直した内容の送り直しは resent と differsFromAccepted（CT4、OD11）")
  void marksResentOrders() {
    OrderInput first = input(SPRING, "2026-12-22");
    OrderInput corrected =
        input(
            SPRING,
            "2026-12-25",
            "見本 一郎",
            "架空県見本市 1-2-3",
            "000-0000-0000",
            "",
            "見本 花子",
            "000-0000-0001",
            "");

    assertThat(place(first, SPRING_QUOTE, "key-1"))
        .isEqualTo(
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false, false));
    assertThat(place(first, SPRING_QUOTE, "key-1"))
        .isEqualTo(
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false, true));
    assertThat(place(corrected, SPRING_QUOTE, "key-1"))
        .isEqualTo(
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), true, true));
    assertThat(orders.items).hasSize(1);
  }

  @Test
  @Tag("u4")
  @DisplayName("送り直しは、入力が今の決まりに合わなくても、先に受け付けた受注を返す（RD32、U1 の BR4.1）")
  void returnsResentOrderBeforeCheckingInput() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    OrderInput broken = input(SPRING, "", "", "", "0", "", "見本\t花子", "電話", "mihon@@example.com");

    assertThat(place(broken, SPRING_QUOTE, "key-1"))
        .isInstanceOfSatisfying(
            PlacementResult.Placed.class,
            placed -> {
              assertThat(placed.resent()).isTrue();
              assertThat(placed.differsFromAccepted()).isTrue();
            });
  }

  @Test
  @Tag("u4")
  @DisplayName("quoteChanged のあと、今の Quote で押し直すと受注になる。5,500 円 → 6,000 円、5 本 → 7 本（AC2.4.4）")
  void placesWithCurrentQuoteAfterChange() {
    shop.bouquet = changed("春のバラの花束", 6_000, true, new BouquetView.Line("m-rose", 7), GYPSOPHILAS);

    PlacementResult changedAnswer = place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    assertThat(changedAnswer)
        .isInstanceOfSatisfying(
            PlacementResult.QuoteChanged.class,
            change -> {
              assertThat(change.before().price()).isEqualTo(5_500);
              assertThat(change.current().price()).isEqualTo(6_000);
              assertThat(change.before().materials().getFirst().quantity()).isEqualTo(5);
              assertThat(change.current().materials().getFirst().quantity()).isEqualTo(7);
            });
    Quote current = ((PlacementResult.QuoteChanged) changedAnswer).current();
    assertThat(place(input(SPRING, "2026-12-22"), current, "key-1"))
        .isInstanceOf(PlacementResult.Placed.class);
    assertThat(orders.items.getFirst().bouquet().price()).isEqualTo(6_000);
  }

  @Test
  @Tag("u4")
  @DisplayName("12/19 に作った届け日 12/22 の注文を、12/20 の now で確定すると deliveryDateOutOfRange（AC2.4.5）")
  void refusesDateThatLeftTheRange() {
    OffsetDateTime nextDay = OffsetDateTime.parse("2026-12-20T00:00:00+09:00");

    assertThat(ordering.checkOrder(input(SPRING, "2026-12-22"), NOW))
        .isInstanceOf(OrderCheckResult.Ok.class);
    assertThat(
            ordering.placeOrder(
                input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1", OrderChannel.WEB, nextDay))
        .isEqualTo(
            new PlacementResult.DeliveryDateOutOfRange(
                new DeliveryRange(LocalDate.parse("2026-12-23"), LocalDate.parse("2027-01-19"))));
    assertThat(orders.items).isEmpty();
  }

  @Test
  @Tag("u4")
  @DisplayName("「出さない」の花束と、消えた花束は notOrderable（AC2.4.3）")
  void refusesHiddenAndRemovedBouquets() {
    shop.bouquet = changed("春のバラの花束", 5_500, false, ROSES, GYPSOPHILAS);
    assertThat(place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1"))
        .isEqualTo(new PlacementResult.NotOrderable());

    shop.bouquet = new BouquetView("b-other", "別の花束", 5_500, List.of(ROSES), true, 1);
    assertThat(place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1"))
        .isEqualTo(new PlacementResult.NotOrderable());
    assertThat(orders.items).isEmpty();
  }

  @Test
  @DisplayName("文字にしても、個人情報は出ない（BR9.1）")
  void hidesPersonalInformation() {
    String mark = "目印";
    String phone = "090-9876-5432";
    String email = "mejirushi@example.com";
    OrderInput input = input(SPRING, "2026-12-22", mark, mark, phone, mark, mark, phone, email);
    place(input, SPRING_QUOTE, "key-1");

    assertThat(orders.items).hasSize(1);
    for (String personal : List.of(phone, email)) {
      Order order = orders.items.getFirst();
      assertThat(
              List.of(
                  input,
                  input.recipient(),
                  input.customer(),
                  order,
                  order.recipient(),
                  order.customer()))
          .allSatisfy(value -> assertThat(value.toString()).doesNotContain(personal));
    }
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

    OrderPage today = ordering.listOrders(query(OrderScope.UPCOMING, null, null, null), lastSecond);
    OrderPage tomorrow =
        ordering.listOrders(
            query(OrderScope.UPCOMING, null, null, null), lastSecond.plusSeconds(1));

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
  @Tag("u5")
  @DisplayName("ページを渡すと、50 件までの受注、全件数、示したページ、選べる出荷日と届け日を返す。読むのは件数、選べる日、1 ページの 3 つ（CT5、PD23）")
  void listsOnePage() {
    addListed(60, "2026-12-19", 20);
    addListed(5, "2026-12-15", 2);

    OrderPage page = ordering.listOrders(query(OrderScope.UPCOMING, null, null, 2), NOW);

    assertThat(page.totalCount()).isEqualTo(60);
    assertThat(page.page()).hasValue(2);
    assertThat(page.orders()).hasSize(10);
    assertThat(page.orders().getFirst().orderNumber()).isEqualTo("A-0051");
    assertThat(page.selectableShippingDates())
        .containsExactly(date("2026-12-19"), date("2026-12-20"), date("2026-12-21"));
    assertThat(page.selectableDeliveryDates())
        .containsExactly(date("2026-12-20"), date("2026-12-21"), date("2026-12-22"));
    assertThat(page.appliedDeliveryDate()).isEmpty();
    assertThat(page.appliedShippingDate()).isEmpty();
    assertThat(orders.reads).containsExactly("count", "shippingDates", "findPage");
    assertThat(OrderPage.PAGE_SIZE).isEqualTo(OrderSearch.PAGE_SIZE);
  }

  @Test
  @Tag("u5")
  @DisplayName("ページを省くと全件を返し、ページは返さない（CT5）")
  void listsEveryOrderWithoutPage() {
    addListed(60, "2026-12-19", 3);

    OrderPage page = ordering.listOrders(query(OrderScope.UPCOMING, null, null, null), NOW);

    assertThat(page.orders()).hasSize(60);
    assertThat(page.page()).isEmpty();
  }

  @Test
  @Tag("u5")
  @DisplayName("最後より大きいページは最後のページを、0 以下は 1 ページ目を返す（BR29.5）")
  void roundsPage() {
    addListed(60, "2026-12-19", 3);

    OrderPage last = ordering.listOrders(query(OrderScope.UPCOMING, null, null, 9), NOW);
    OrderPage first = ordering.listOrders(query(OrderScope.UPCOMING, null, null, 0), NOW);

    assertThat(last.page()).hasValue(2);
    assertThat(last.orders()).hasSize(10);
    assertThat(first.page()).hasValue(1);
    assertThat(first.orders()).hasSize(OrderPage.PAGE_SIZE);
  }

  @Test
  @Tag("u5")
  @DisplayName("絞り込みは、範囲に入るときだけ使い、使った日を返す。選べる日は絞り込みに左右されない（BR29.3、BR29.4）")
  void filtersWithinScope() {
    addListed(9, "2026-12-19", 3);

    OrderPage delivery =
        ordering.listOrders(query(OrderScope.UPCOMING, "2026-12-21", null, 1), NOW);
    OrderPage outside = ordering.listOrders(query(OrderScope.UPCOMING, "2026-12-19", null, 1), NOW);

    assertThat(delivery.appliedDeliveryDate()).contains(date("2026-12-21"));
    assertThat(delivery.orders())
        .allMatch(order -> order.shippingDate().equals(date("2026-12-20")))
        .hasSize(3);
    assertThat(delivery.totalCount()).isEqualTo(3);
    assertThat(delivery.selectableShippingDates()).hasSize(3);
    assertThat(outside.appliedDeliveryDate()).isEmpty();
    assertThat(outside.totalCount()).isEqualTo(9);
  }

  @Test
  @Tag("u5")
  @DisplayName("過去は、出荷日が昨日までの受注を新しい順に返し、選べる日も新しい順に並ぶ（BR29.1、BR29.2）")
  void listsPastOrders() {
    addListed(6, "2026-12-16", 2);
    addListed(4, "2026-12-19", 2);

    OrderPage past = ordering.listOrders(query(OrderScope.PAST, null, null, 1), NOW);

    assertThat(past.totalCount()).isEqualTo(6);
    assertThat(past.orders())
        .extracting(OrderSummary::shippingDate)
        .containsExactly(
            date("2026-12-18"),
            date("2026-12-18"),
            date("2026-12-17"),
            date("2026-12-17"),
            date("2026-12-16"),
            date("2026-12-16"));
    assertThat(past.selectableShippingDates())
        .containsExactly(date("2026-12-18"), date("2026-12-17"), date("2026-12-16"));
  }

  @Test
  @Tag("u5")
  @DisplayName("一覧と内容は、読むだけのひとまとまりで読む（SD31）")
  void readsOnly() throws NoSuchMethodException {
    Transactional list =
        Ordering.class
            .getMethod("listOrders", OrderQuery.class, OffsetDateTime.class)
            .getAnnotation(Transactional.class);

    assertThat(list.readOnly()).isTrue();
  }

  @Test
  @Tag("u5")
  @DisplayName("受注の内容は、価格、花束名、本数を注文時の値で、花材の名前を今の名前で返す。文字にしても個人情報は出ない（CT5、BR31.1、BR31.2、AC3.3.2）")
  void returnsOrderTimeValuesWithCurrentNames() {
    place(
        input(
            SPRING,
            "2026-12-22",
            "見本 一郎",
            "架空県見本市 1-2-3\n見本ビル 4 階",
            "000-0000-0000",
            "お誕生日\nおめでとう",
            "見本 花子",
            "000-0000-0001",
            "mihon@example.com"),
        SPRING_QUOTE,
        "key-1");
    shop.bouquet = changed("春いちばんの花束", 6_000, true, new BouquetView.Line("m-rose", 7));
    shop.roseName = "バラ（深紅）";

    OrderDetail detail = ordering.getOrder("A-0001", NOW).orElseThrow();

    assertThat(detail.summary())
        .isEqualTo(
            new OrderSummary(
                "A-0001",
                NOW,
                "春のバラの花束",
                LocalDate.parse("2026-12-21"),
                LocalDate.parse("2026-12-22"),
                "見本 一郎",
                OrderChannel.WEB,
                OrderStatus.ACCEPTED));
    assertThat(detail.price()).isEqualTo(5_500);
    assertThat(detail.recipient())
        .isEqualTo(new OrderDetail.Person("見本 一郎", "架空県見本市 1-2-3\n見本ビル 4 階", "000-0000-0000"));
    assertThat(detail.message()).isEqualTo("お誕生日\nおめでとう");
    assertThat(detail.customer())
        .isEqualTo(new OrderDetail.Orderer("見本 花子", "000-0000-0001", "mihon@example.com"));
    assertThat(detail.requiredMaterials())
        .containsExactly(
            new OrderDetail.Material("m-gypsophila", "カスミソウ", 3),
            new OrderDetail.Material("m-rose", "バラ（深紅）", 5));
    assertThat(detail.toString()).isEqualTo("OrderDetail[A-0001]");
  }

  @Test
  @Tag("u5")
  @DisplayName("必要な花材は、今の名前の文字の順に並べ、同じ名前なら花材の番号の順にする（BR31.3）")
  void sortsMaterialsByCurrentName() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    shop.roseName = "アカバラ";
    List<String> byName =
        ordering.getOrder("A-0001", NOW).orElseThrow().requiredMaterials().stream()
            .map(OrderDetail.Material::materialId)
            .toList();
    shop.roseName = "カスミソウ";
    List<String> byId =
        ordering.getOrder("A-0001", NOW).orElseThrow().requiredMaterials().stream()
            .map(OrderDetail.Material::materialId)
            .toList();

    assertThat(byName).containsExactly("m-rose", "m-gypsophila");
    assertThat(byId).containsExactly("m-gypsophila", "m-rose");
  }

  @Test
  @Tag("u5")
  @DisplayName("メッセージとメールアドレスのない受注は、空のまま返す（BR31.2）")
  void keepsEmptyValues() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    OrderDetail detail = ordering.getOrder("A-0001", NOW).orElseThrow();

    assertThat(detail.message()).isEmpty();
    assertThat(detail.customer().email()).isEmpty();
  }

  @ParameterizedTest
  @Tag("u5")
  @ValueSource(strings = {"A-001", "a-0001", "A-0001 ", "", "' OR '1'='1"})
  @DisplayName("形の合わない番号は、保存先を読まずに見つからない（SD30、BR31.4）")
  void doesNotReadMalformedNumber(String orderNumber) {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    orders.reads.clear();

    assertThat(ordering.getOrder(orderNumber, NOW)).isEmpty();
    assertThat(orders.reads).isEmpty();
  }

  @Test
  @Tag("u5")
  @DisplayName("形が合ってもない番号は見つからない。開く前とあとで、受注の数と最後に配った番号は変わらない（BR31.4、SD31）")
  void returnsNothingForUnknownNumber() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    orders.reads.clear();

    assertThat(ordering.getOrder("A-0002", NOW)).isEmpty();
    assertThat(ordering.getOrder("A-0001", NOW)).isPresent();
    assertThat(orders.reads).containsExactly("find", "find");
    assertThat(orders.items).hasSize(1);
    assertThat(orders.lockLastNumber()).isEqualTo(new OrderNumber(1));
  }

  @Test
  @Tag("u5")
  @DisplayName("名前の見つからない花材があれば、実行時の例外にする（RD41）")
  void failsWithoutMaterialName() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    shop.roseName = null;

    assertThatThrownBy(() -> ordering.getOrder("A-0001", NOW))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageNotContaining("見本");
  }

  @Test
  @Tag("u5")
  @DisplayName("内容も、読むだけのひとまとまりで読む（SD31）")
  void readsDetailOnly() throws NoSuchMethodException {
    Transactional detail =
        Ordering.class
            .getMethod("getOrder", String.class, OffsetDateTime.class)
            .getAnnotation(Transactional.class);

    assertThat(detail.readOnly()).isTrue();
  }

  @Test
  @Tag("u8")
  @DisplayName("電話で確定した受注は、phone で保存し、内容でも一覧でも電話の経路で返す（BR40.1、BR40.2、SD47）")
  void placesPhoneOrder() {
    OrderChannel phone = OrderChannel.PHONE;

    PlacementResult result =
        ordering.placeOrder(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1", phone, NOW);
    orders.listed.add(
        new ListedOrder(
            new OrderNumber(1),
            NOW,
            "春のバラの花束",
            date("2026-12-21"),
            date("2026-12-22"),
            "目印",
            "phone",
            "accepted"));

    assertThat(result).isInstanceOf(PlacementResult.Placed.class);
    assertThat(orders.items).extracting(Order::channel).containsExactly("phone");
    assertThat(ordering.getOrder("A-0001", NOW).orElseThrow().summary().channel()).isEqualTo(phone);
    assertThat(ordering.listOrders(query(OrderScope.UPCOMING, null, null, null), NOW).orders())
        .extracting(OrderSummary::channel)
        .containsExactly(phone);
  }

  @Test
  @Tag("u8")
  @DisplayName("同じ印で、先に WEB、次に電話で送ると、2 回目は送り直しで、先の受注の WEB のまま（BR39.3、SD47）")
  void keepsFirstChannelWhenResent() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    PlacementResult second =
        ordering.placeOrder(
            input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1", OrderChannel.PHONE, NOW);

    assertThat(second)
        .isEqualTo(
            new PlacementResult.Placed(
                "A-0001", "春のバラの花束", LocalDate.parse("2026-12-22"), false, true));
    assertThat(orders.items).extracting(Order::channel).containsExactly("web");
    assertThat(ordering.getOrder("A-0001", NOW).orElseThrow().summary().channel())
        .isEqualTo(OrderChannel.WEB);
  }

  @Test
  @Tag("u8")
  @DisplayName("保存した文字 phone から、電話の経路を読む（SD47）")
  void readsPhoneChannel() {
    assertThat(OrderChannel.of("phone")).isEqualTo(OrderChannel.PHONE);
    assertThat(OrderChannel.of("web")).isEqualTo(OrderChannel.WEB);
  }

  /** 出荷日 12/21 の受注の、前日の 12/20 の取り消しの日時。秒より細かい値を持つ。 */
  private static final OffsetDateTime DAY_BEFORE =
      OffsetDateTime.parse("2026-12-20T15:30:12.345+09:00");

  @Test
  @Tag("u9")
  @DisplayName(
      "出荷日の前日なら取り消し、受注番号だけを返し、内容を読まない。もう一度取り消すと、すでに取り消されている（BR43.2、BR43.5、AC7.1.1、AC7.1.4）")
  void cancelsBeforeShippingDay() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    orders.reads.clear();

    CancelOutcome first = ordering.cancelOrder("A-0001", DAY_BEFORE);
    CancelOutcome second = ordering.cancelOrder("A-0001", DAY_BEFORE.plusMinutes(1));

    assertThat(first).isEqualTo(new CancelOutcome.Cancelled("A-0001"));
    assertThat(second).isEqualTo(new CancelOutcome.AlreadyCancelled("A-0001"));
    assertThat(orders.reads).doesNotContain("find");
    assertThat(orders.statusOf(new OrderNumber(1))).isEqualTo("cancelled");
  }

  @Test
  @Tag("u9")
  @DisplayName("出荷日の当日の受注は、期限を過ぎていて、状態が変わらない（BR43.1、AC7.1.3）")
  void refusesOnShippingDay() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    assertThat(ordering.cancelOrder("A-0001", OffsetDateTime.parse("2026-12-21T00:00:00+09:00")))
        .isEqualTo(new CancelOutcome.TooLate("A-0001"));
    assertThat(orders.statusOf(new OrderNumber(1))).isEqualTo("accepted");
    assertThat(orders.cancelledAt).isEmpty();
  }

  @Test
  @Tag("u9")
  @DisplayName("今日は渡した日時の日本時間の日付。出荷日の前日の 23:59:59 なら取り消せる（RD73、NFR14.13）")
  void usesTheDateOfNow() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    assertThat(ordering.cancelOrder("A-0001", OffsetDateTime.parse("2026-12-20T23:59:59+09:00")))
        .isEqualTo(new CancelOutcome.Cancelled("A-0001"));
  }

  @Test
  @Tag("u9")
  @DisplayName("形が合ってもない受注番号は、見つからない（BR43.3）")
  void returnsNotFoundForUnknownNumber() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    assertThat(ordering.cancelOrder("A-0002", DAY_BEFORE))
        .isEqualTo(new CancelOutcome.NotFound("A-0002"));
    assertThat(orders.statusOf(new OrderNumber(1))).isEqualTo("accepted");
  }

  @ParameterizedTest
  @Tag("u9")
  @ValueSource(strings = {"", "A-001", "a-0001", "B-1", "' OR '1'='1"})
  @DisplayName("形の合わない受注番号は、保存先を読まずに見つからない（SD50）")
  void doesNotTouchStorageForMalformedNumber(String orderNumber) {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    orders.reads.clear();

    assertThat(ordering.cancelOrder(orderNumber, DAY_BEFORE))
        .isInstanceOf(CancelOutcome.NotFound.class);
    assertThat(orders.reads).isEmpty();
  }

  @Test
  @Tag("u9")
  @DisplayName("取り消した日時は、渡した日時を秒に切り捨てた値（BR43.4）")
  void truncatesCancelledAtToSeconds() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    ordering.cancelOrder("A-0001", DAY_BEFORE);

    assertThat(orders.cancelledAt)
        .containsEntry(new OrderNumber(1), OffsetDateTime.parse("2026-12-20T15:30:12+09:00"));
  }

  @Test
  @Tag("u9")
  @DisplayName("取り消せなかったのに、読み直すと取り消せる状態なら、取り消したことにせず故障にする（RD65）")
  void failsWhenStateContradicts() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");
    orders.refusesEveryCancel = true;

    assertThatThrownBy(() -> ordering.cancelOrder("A-0001", DAY_BEFORE))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageNotContaining("見本");
    assertThat(orders.statusOf(new OrderNumber(1))).isEqualTo("accepted");
  }

  @Test
  @Tag("u9")
  @DisplayName("内容には、渡した日時で取り消せるかと、取り消した日時を添える（BR45.1、CT5）")
  void addsCancellationToDetail() {
    place(input(SPRING, "2026-12-22"), SPRING_QUOTE, "key-1");

    OrderDetail possible = ordering.getOrder("A-0001", NOW).orElseThrow();
    OrderDetail tooLate =
        ordering
            .getOrder("A-0001", OffsetDateTime.parse("2026-12-21T09:00:00+09:00"))
            .orElseThrow();
    ordering.cancelOrder("A-0001", DAY_BEFORE);
    OrderDetail cancelled = ordering.getOrder("A-0001", DAY_BEFORE).orElseThrow();

    assertThat(possible.cancellation()).isEqualTo(OrderCancellation.POSSIBLE);
    assertThat(possible.cancelledAt()).isEmpty();
    assertThat(tooLate.cancellation()).isEqualTo(OrderCancellation.TOO_LATE);
    assertThat(tooLate.cancelledAt()).isEmpty();
    assertThat(cancelled.cancellation()).isEqualTo(OrderCancellation.ALREADY_CANCELLED);
    assertThat(cancelled.cancelledAt()).contains(OffsetDateTime.parse("2026-12-20T15:30:12+09:00"));
    assertThat(cancelled.summary().status()).isEqualTo(OrderStatus.CANCELLED);
  }

  @Test
  @Tag("u9")
  @DisplayName("取り消しは、ほかの人の確定した内容を読む、ひとまとまりで行う（RD65、TSD-16）")
  void cancelsInReadCommittedUnit() throws NoSuchMethodException {
    Transactional cancel =
        Ordering.class
            .getMethod("cancelOrder", String.class, OffsetDateTime.class)
            .getAnnotation(Transactional.class);

    assertThat(cancel).isNotNull();
    assertThat(cancel.isolation()).isEqualTo(Isolation.READ_COMMITTED);
    assertThat(cancel.readOnly()).isFalse();
  }

  /** 決めた出荷日から、1 日に perDay 件ずつ count 件の受注を足す。番号は続きから配る。 */
  private void addListed(int count, String firstShipping, int perDay) {
    int start = orders.listed.size();
    for (int index = 0; index < count; index++) {
      LocalDate shipping = date(firstShipping).plusDays(index / perDay);
      orders.listed.add(listed(start + index + 1, shipping.toString()));
    }
  }

  private static OrderQuery query(
      OrderScope scope, String deliveryDate, String shippingDate, Integer page) {
    return new OrderQuery(
        scope,
        Optional.ofNullable(deliveryDate).map(LocalDate::parse),
        Optional.ofNullable(shippingDate).map(LocalDate::parse),
        page == null ? OptionalInt.empty() : OptionalInt.of(page));
  }

  private static LocalDate date(String text) {
    return LocalDate.parse(text);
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
              new MaterialView("m-tulip", "チューリップ", 5, 1))
          .stream()
          .filter(material -> material.name() != null)
          .toList();
    }

    /** 確定では、花束を押さえて読む。この代わりでは、押さえずに今の内容を返す。 */
    @Override
    public Optional<BouquetView> lockBouquet(String bouquetId) {
      return getBouquet(bouquetId);
    }

    @Override
    public Set<String> lockMaterials(Collection<String> materialIds) {
      return Set.copyOf(materialIds);
    }
  }

  private static final class MemoryOrders implements OrderRepository {

    private final List<Order> items = new ArrayList<>();
    private final List<ListedOrder> listed = new ArrayList<>();
    private final List<MaterialDemand> demand = new ArrayList<>();
    private final List<String> reads = new ArrayList<>();
    private final Map<OrderNumber, String> statuses = new HashMap<>();
    private final Map<OrderNumber, OffsetDateTime> cancelledAt = new HashMap<>();

    /** 立てると、取り消しがいつも 0 を返す。起きないはずの状態を起こすため（RD65）。 */
    private boolean refusesEveryCancel;

    /** 本物の保存先と同じ条件で、受け付けた受注で出荷日が今日より後のときだけ取り消す。 */
    @Override
    public int cancel(OrderNumber number, LocalDate today, OffsetDateTime at) {
      reads.add("cancel");
      boolean possible =
          !refusesEveryCancel
              && statusOf(number).equals("accepted")
              && orderOf(number).filter(order -> order.shippingDate().isAfter(today)).isPresent();
      if (!possible) {
        return 0;
      }
      statuses.put(number, "cancelled");
      cancelledAt.put(number, at);
      return 1;
    }

    @Override
    public Optional<OrderState> findState(OrderNumber number) {
      reads.add("findState");
      return orderOf(number).map(order -> new OrderState(statusOf(number), order.shippingDate()));
    }

    private Optional<Order> orderOf(OrderNumber number) {
      return items.stream().filter(order -> order.number().equals(number)).findFirst();
    }

    private String statusOf(OrderNumber number) {
      return statuses.getOrDefault(number, "accepted");
    }

    @Override
    public List<ListedOrder> findPage(OrderSearch search) {
      reads.add("findPage");
      return matching(search)
          .sorted(ordering(search))
          .skip(search.offset())
          .limit(search.limit().orElse(Integer.MAX_VALUE))
          .toList();
    }

    @Override
    public int count(OrderSearch search) {
      reads.add("count");
      return (int) matching(search).count();
    }

    @Override
    public List<LocalDate> shippingDates(OrderSearch search) {
      reads.add("shippingDates");
      Comparator<LocalDate> direction = Comparator.naturalOrder();
      return listed.stream()
          .map(ListedOrder::shippingDate)
          .filter(date -> !date.isBefore(search.scopeFirst()))
          .filter(date -> date.isBefore(search.scopeEnd()))
          .distinct()
          .sorted(search.newestFirst() ? direction.reversed() : direction)
          .toList();
    }

    @Override
    public Optional<FoundOrder> find(OrderNumber number) {
      reads.add("find");
      return orderOf(number)
          .map(order ->
              new FoundOrder(
                  order, statusOf(number), Optional.ofNullable(cancelledAt.get(number))));
    }

    /** 偽の保存先の並び。本物の保存先では SQL が決める（BR29.2。OrderListQueriesTest で確かめる）。 */
    private static Comparator<ListedOrder> ordering(OrderSearch search) {
      Comparator<ListedOrder> byShipping = Comparator.comparing(ListedOrder::shippingDate);
      return (search.newestFirst() ? byShipping.reversed() : byShipping)
          .thenComparing(ListedOrder::orderedAt)
          .thenComparing(order -> order.number().value());
    }

    private Stream<ListedOrder> matching(OrderSearch search) {
      return listed.stream()
          .filter(order -> !order.shippingDate().isBefore(search.first()))
          .filter(order -> order.shippingDate().isBefore(search.end()));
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

    @Override
    public int countUsingBouquet(String bouquetId) {
      return (int)
          items.stream().filter(order -> order.bouquet().bouquetId().equals(bouquetId)).count();
    }

    @Override
    public int countUsingMaterial(String materialId) {
      return (int)
          items.stream()
              .filter(order ->
                  order.bouquet().materials().stream()
                      .anyMatch(material -> material.materialId().equals(materialId)))
              .count();
    }
  }
}
