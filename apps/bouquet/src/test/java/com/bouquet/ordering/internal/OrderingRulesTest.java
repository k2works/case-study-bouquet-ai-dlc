package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.CustomerContact;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.catalog.parts.OrderingTerms;
import com.bouquet.catalog.parts.UsablePeriod;
import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.Recipient;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 注文の決まりを確かめます（BR1.3、BR4.3〜BR4.9、BR5.4）。
 *
 * <p>ほかのまとまりの入口だけを、契約のとおりに答える見本に替えます。データベースは本物です。
 */
@Tag("u1")
class OrderingRulesTest extends DatabaseTest {

  private static final SessionToken TARO = new SessionToken("taro");
  private static final SessionToken JIRO = new SessionToken("jiro");
  private static final OrderEntry ENTRY =
      new OrderEntry(
          "3", "2026-12-25", " 例 花子 ", "東京都例区例町 1-2-3", "000-0000-0002", "おめでとう\r\nございます");

  @Autowired private Entrance entrance;
  @Autowired private CustomerOrderRepository orders;
  @Autowired private OrderWrites writes;
  @Autowired private OrderQueries queries;
  @Autowired private OrderSubmissionStore submissions;
  @Autowired private JapanClock clock;

  private final FakeCatalog catalog = new FakeCatalog();
  private final Map<Long, CustomerContact> contacts = new HashMap<>();
  private OrderingScreen ordering;

  @BeforeEach
  void ほかのまとまりの入口を見本に替える() {
    contacts.put(1L, new CustomerContact("例 太郎", "000-0000-0001"));
    contacts.put(2L, new CustomerContact("例 次郎", "000-0000-0003"));
    ordering =
        new OrderingScreenService(
            entrance,
            (token, requirement) ->
                Result.ok(
                    new Operator(OperatorKind.CUSTOMER, token.equals(TARO) ? 1 : 2, "例", Set.of())),
            operator ->
                contacts.containsKey(operator.id())
                    ? Result.ok(contacts.get(operator.id()))
                    : Result.refused(RefusalReason.NOT_FOUND),
            catalog,
            writes,
            queries,
            submissions,
            clock);
  }

  @Test
  void 入力が正しければ_画面に出す形で返す() {
    assertThat(ordering.checkInput(TARO, ENTRY))
        .isEqualTo(
            Result.ok(
                new OrderDraft(
                    3,
                    LocalDate.of(2026, 12, 25),
                    new Recipient("例 花子", "東京都例区例町 1-2-3", "000-0000-0002"),
                    "おめでとう\nございます")));
  }

  @Test
  void 入力の誤りをすべて返す() {
    assertThat(
            ordering.checkInput(
                TARO, new OrderEntry("abc", "2026-02-30", " ", null, "0".repeat(21), "")))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("bouquetId", FieldReason.FORMAT),
                    new FieldError("deliveryDate", FieldReason.FORMAT),
                    new FieldError("recipientName", FieldReason.EMPTY),
                    new FieldError("recipientAddress", FieldReason.EMPTY),
                    new FieldError("recipientPhone", null, FieldReason.TOO_LONG, "21"))));
  }

  @Test
  void 確定用の番号は_毎回違い_発行した相手と日時を残す() {
    SubmissionKey first = keyFor(TARO);
    SubmissionKey second = keyFor(TARO);

    assertThat(first).isNotEqualTo(second);
    assertThat(first.value()).hasSize(43);
    assertThat(first).hasToString("SubmissionKey[***]");
    OrderSubmission saved = submissions.find(first.value()).orElseThrow();
    assertThat(saved.operatorKind()).isEqualTo(OperatorKind.CUSTOMER);
    assertThat(saved.operatorId()).isEqualTo(1);
    assertThat(saved.issuedAt()).isAtSameInstantAs(clock.now());
  }

  @Test
  void 確定すると_花束と注文した人の情報を写した_受注済の受注を_1_件作る() {
    SubmissionKey key = keyFor(TARO);

    PlacedOrder placed = valueOf(ordering.placeWebOrder(TARO, key.value(), ENTRY));

    assertThat(placed).isEqualTo(new PlacedOrder(new OrderNumber(1), true));
    CustomerOrder saved = orders.findById(1).orElseThrow();
    assertThat(saved)
        .usingRecursiveComparison()
        .ignoringFields("receivedAt")
        .isEqualTo(
            new CustomerOrder(
                1L,
                OrderChannel.WEB,
                OrderStatus.ACCEPTED,
                null,
                key.value(),
                1L,
                "例 太郎",
                "000-0000-0001",
                3,
                "記念日のバラ",
                5000,
                List.of(new CustomerOrderComponent(1, "赤バラ", 10)),
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2026, 12, 24),
                "例 花子",
                "東京都例区例町 1-2-3",
                "000-0000-0002",
                "おめでとう\nございます"));
    assertThat(saved.receivedAt()).isAtSameInstantAs(clock.now());
  }

  @Test
  void 後から花束や会員の情報が変わっても_受注の内容は変わらない() {
    OrderNumber number = place(TARO);

    catalog.name = "新しい名前";
    catalog.price = 9999;
    contacts.put(1L, new CustomerContact("新しい氏名", "000-9999-9999"));

    assertThat(valueOf(ordering.ownOrder(TARO, number)))
        .isEqualTo(
            new OwnOrder(
                number,
                "記念日のバラ",
                5000,
                LocalDate.of(2026, 12, 25),
                new Recipient("例 花子", "東京都例区例町 1-2-3", "000-0000-0002"),
                "おめでとう\nございます",
                OrderStatus.ACCEPTED,
                null));
  }

  @Test
  void 日本時間の_0_時を境に_今日を決める() {
    testClock.set(OffsetDateTime.parse("2026-12-21T23:59:59+09:00"));
    place(TARO);
    assertThat(catalog.askedDate).isEqualTo(LocalDate.of(2026, 12, 21));

    testClock.set(OffsetDateTime.parse("2026-12-22T00:00:00+09:00"));
    place(TARO);
    assertThat(catalog.askedDate).isEqualTo(LocalDate.of(2026, 12, 22));
  }

  @Test
  void 発行していない番号と_ほかの人の番号は_同じ理由で断り_受注を作らない() {
    Result<PlacedOrder> refusal =
        Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT)));

    assertThat(ordering.placeWebOrder(TARO, "でたらめ", ENTRY)).isEqualTo(refusal);
    assertThat(ordering.placeWebOrder(TARO, null, ENTRY)).isEqualTo(refusal);
    assertThat(ordering.placeWebOrder(TARO, "こわれた\u0000番号", ENTRY)).isEqualTo(refusal);
    assertThat(ordering.placeWebOrder(TARO, keyFor(JIRO).value(), ENTRY)).isEqualTo(refusal);
    assertThat(orders.count()).isZero();
  }

  @Test
  void 確定のときにも入力を確かめ_誤りがあれば受注を作らない() {
    OrderEntry withoutName =
        new OrderEntry("3", "2026-12-25", "", "東京都例区例町 1-2-3", "000-0000-0002", null);

    assertThat(ordering.placeWebOrder(TARO, keyFor(TARO).value(), withoutName))
        .isEqualTo(Result.invalid(List.of(new FieldError("recipientName", FieldReason.EMPTY))));
    assertThat(orders.count()).isZero();
  }

  @Test
  void 花束か得意先がなければ_見つからないとして断る() {
    catalog.exists = false;
    assertThat(ordering.placeWebOrder(TARO, keyFor(TARO).value(), ENTRY))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));

    catalog.exists = true;
    contacts.clear();
    assertThat(ordering.placeWebOrder(TARO, keyFor(TARO).value(), ENTRY))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(orders.count()).isZero();
  }

  @Test
  void ほかの得意先の注文と_ない注文は_同じ理由で断る() {
    OrderNumber number = place(TARO);

    assertThat(ordering.ownOrder(JIRO, number)).isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(ordering.ownOrder(TARO, new OrderNumber(999)))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
  }

  @Test
  void 受注の一覧に_出荷日が同じ受注を注文番号の順に出す() {
    OrderNumber first = place(TARO);
    OrderNumber second = place(JIRO);

    assertThat(valueOf(ordering.orders(TARO, OrderListFilter.none())).rows())
        .extracting(OrderListRow::orderNumber)
        .containsExactly(first, second);
  }

  private OrderNumber place(SessionToken token) {
    return valueOf(ordering.placeWebOrder(token, keyFor(token).value(), ENTRY)).orderNumber();
  }

  private SubmissionKey keyFor(SessionToken token) {
    return valueOf(ordering.issueSubmissionKey(token));
  }

  private static <T> T valueOf(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }

  /** 契約 C3 のとおりに、花束 3 番の内容を返す見本です。 */
  private static final class FakeCatalog implements CatalogParts {

    private boolean exists = true;
    private String name = "記念日のバラ";
    private int price = 5000;
    private LocalDate askedDate;

    @Override
    public Result<BouquetForOrder> bouquetForOrder(long bouquetId, LocalDate orderedOn) {
      askedDate = orderedOn;
      if (!exists) {
        return Result.refused(RefusalReason.NOT_FOUND);
      }
      return Result.ok(
          new BouquetForOrder(
              new BouquetSnapshot(
                  bouquetId,
                  name,
                  price,
                  SaleStatus.ON_SALE,
                  List.of(new BouquetSnapshot.Component(1, "赤バラ", 10))),
              orderedOn.plusDays(2)));
    }

    @Override
    public Result<List<UsablePeriod>> usableUntil(long itemId, List<LocalDate> arrivedOn) {
      throw new UnsupportedOperationException("U1 の注文では使いません");
    }

    @Override
    public Result<OrderingTerms> orderingTerms(long itemId, LocalDate orderedOn) {
      throw new UnsupportedOperationException("U1 の注文では使いません");
    }
  }
}
