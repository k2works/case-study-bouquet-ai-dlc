package com.example.bouquet.staffui;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderCancellation;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderDetail;
import com.example.bouquet.ordering.application.OrderStatus;
import com.example.bouquet.ordering.application.OrderSummary;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** S2 の電話の注文の知らせの選び方（BR39.4、BR39.8、SD46、NFR7.37）。保存先を読まず、アドレスの値と、S2 が読めたかどうかだけで選ぶ。 */
@Tag("u8")
@Tag("u9")
@DisplayName("電話の注文の知らせ")
class PhoneOrderNoticeTest {

  private static final String PLACED = "電話の注文 A-0014 を受け付けました";
  private static final String DIFFERS = "先に送った内容で、受け付けています。直した内容は入っていません";
  private static final String UNREADABLE =
      "電話の注文 A-0014 は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください";

  private static final String CANCELLED =
      "受注 A-0014 は取り消されています。この内容は受け付けていません。新しく受け付けるときは、「電話の注文を入力する」から入力し直してください";

  /** 電話で受け付けた受注を読めた。 */
  private static final DetailReading PHONE = read(OrderChannel.PHONE);

  /** WEB で受け付けた受注を読めた。 */
  private static final DetailReading WEB = read(OrderChannel.WEB);

  /** 読めたかどうかの 4 つの種類。読めたときは、電話と WEB の 2 つ。 */
  private static final List<DetailReading> EVERY_READING =
      List.of(
          PHONE,
          WEB,
          DetailReading.NOT_FOUND,
          DetailReading.LIST_FAILED,
          DetailReading.DETAIL_FAILED);

  @Test
  @DisplayName("読めた電話の受注なら、placed と resent は「受け付けました」。differs=yes は resent のときだけ続きの文を足す")
  void choosesPlacedNotice() {
    assertThat(texts(query("A-0014", "placed", null), PHONE)).containsExactly(PLACED);
    assertThat(texts(query("A-0014", "resent", null), PHONE)).containsExactly(PLACED);
    assertThat(texts(query("A-0014", "resent", "yes"), PHONE)).containsExactly(PLACED, DIFFERS);
    assertThat(texts(query("A-0014", "placed", "yes"), PHONE)).containsExactly(PLACED);
  }

  @Test
  @DisplayName("一覧か内容を読めないときは、受注番号が決まった形なら「受け付けています」を示す（Q14）")
  void choosesUnreadableNotice() {
    for (DetailReading reading : List.of(DetailReading.LIST_FAILED, DetailReading.DETAIL_FAILED)) {
      assertThat(texts(query("A-0014", "placed", null), reading)).containsExactly(UNREADABLE);
      assertThat(texts(query("A-0014", "resent", "yes"), reading)).containsExactly(UNREADABLE);
    }
    assertThat(PhoneOrderNotice.of(query("A-0014", "placed", null), DetailReading.LIST_FAILED))
        .map(PhoneOrderNotice::readable)
        .contains(false);
  }

  @Test
  @DisplayName("読めた電話の受注が取り消されていれば、placed でも resent でも、BR45.8 の文だけを、誤りの色と alert で選ぶ（RD68）")
  void choosesCancelledNotice() {
    DetailReading cancelled = cancelledPhone();

    for (MultiValueMap<String, String> query :
        List.of(
            query("A-0014", "placed", null),
            query("A-0014", "resent", null),
            query("A-0014", "resent", "yes"))) {
      PhoneOrderNotice notice = PhoneOrderNotice.of(query, cancelled).orElseThrow();
      assertThat(notice.texts()).containsExactly(CANCELLED);
      assertThat(notice.kind()).isEqualTo(PhoneOrderNotice.Kind.CANCELLED);
      assertThat(notice.tone()).isEqualTo("error");
      assertThat(notice.role()).isEqualTo("alert");
    }
  }

  @Test
  @DisplayName("受け付けた電話の受注は今の文と成功の色、読めないときは今の「受け付けています」と誤りの色のまま")
  void keepsAcceptedAndUnreadableKinds() {
    PhoneOrderNotice placed =
        PhoneOrderNotice.of(query("A-0014", "placed", null), PHONE).orElseThrow();
    PhoneOrderNotice unreadable =
        PhoneOrderNotice.of(query("A-0014", "placed", null), DetailReading.LIST_FAILED)
            .orElseThrow();

    assertThat(placed.kind()).isEqualTo(PhoneOrderNotice.Kind.PLACED);
    assertThat(placed)
        .extracting(PhoneOrderNotice::tone, PhoneOrderNotice::role)
        .containsExactly("success", "status");
    assertThat(unreadable.kind()).isEqualTo(PhoneOrderNotice.Kind.UNREADABLE);
    assertThat(unreadable)
        .extracting(PhoneOrderNotice::tone, PhoneOrderNotice::role)
        .containsExactly("error", "alert");
  }

  /** WEB の受注を読めたときと、見つからないとき。 */
  static List<DetailReading> otherOrders() {
    return List.of(WEB, DetailReading.NOT_FOUND);
  }

  @ParameterizedTest
  @MethodSource("otherOrders")
  @DisplayName("WEB の受注か、見つからない受注なら、知らせを出さない")
  void staysSilentForOtherOrders(DetailReading reading) {
    assertThat(PhoneOrderNotice.of(query("A-0014", "placed", null), reading)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"x", "", "PLACED", "placed ", "resent\n"})
  @DisplayName("phoneOrder が placed か resent でなければ、どの読み方でも知らせを出さない")
  void refusesOtherOutcomes(String outcome) {
    for (DetailReading reading : EVERY_READING) {
      assertThat(PhoneOrderNotice.of(query("A-0014", outcome, null), reading)).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"", "B-1", "A-001", "A-1000000000", "A-00014", "a-0014", " A-0014", "A-0014\n"})
  @DisplayName("受注番号が決まった形でなければ、どの読み方でも知らせを出さない（SD46）")
  void refusesMalformedOrderNumbers(String number) {
    for (DetailReading reading : EVERY_READING) {
      assertThat(PhoneOrderNotice.of(query(number, "placed", null), reading)).isEmpty();
    }
  }

  @Test
  @DisplayName("受注番号がない、長い値や記号、同じ名前の値が 2 つあるときは、知らせを出さない")
  void refusesOddQueries() {
    MultiValueMap<String, String> noNumber = new LinkedMultiValueMap<>();
    noNumber.add("phoneOrder", "placed");
    MultiValueMap<String, String> twice = query("A-0014", "placed", null);
    twice.add("phoneOrder", "placed");
    MultiValueMap<String, String> twoNumbers = query("A-0014", "placed", null);
    twoNumbers.add("order", "A-0015");

    for (DetailReading reading : EVERY_READING) {
      assertThat(PhoneOrderNotice.of(noNumber, reading)).isEmpty();
      assertThat(PhoneOrderNotice.of(twice, reading)).isEmpty();
      assertThat(PhoneOrderNotice.of(twoNumbers, reading)).isEmpty();
      assertThat(PhoneOrderNotice.of(query("A-" + "1".repeat(200), "placed", null), reading))
          .isEmpty();
      assertThat(PhoneOrderNotice.of(query("<A-0014>", "placed", null), reading)).isEmpty();
    }
  }

  @Test
  @DisplayName("differs は yes のときだけ続きの文を足す。no や 2 つの値では足さない")
  void readsDiffersOnlyAsYes() {
    MultiValueMap<String, String> twice = query("A-0014", "resent", "yes");
    twice.add("differs", "yes");

    assertThat(texts(query("A-0014", "resent", "no"), PHONE)).containsExactly(PLACED);
    assertThat(texts(query("A-0014", "resent", "YES"), PHONE)).containsExactly(PLACED);
    assertThat(texts(twice, PHONE)).containsExactly(PLACED);
  }

  /** 決めた経路で受け付けた受注 A-0014 を読めた。値は架空のもの。 */
  private static DetailReading read(OrderChannel channel) {
    return DetailReading.read(
        new OrderDetail(
            new OrderSummary(
                "A-0014",
                OffsetDateTime.parse("2026-12-19T09:40:00+09:00"),
                "見本の花束",
                LocalDate.parse("2026-12-21"),
                LocalDate.parse("2026-12-22"),
                "見本 一郎",
                channel,
                OrderStatus.ACCEPTED),
            new OrderDetail.Person("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new OrderDetail.Orderer("見本 花子", "000-0000-0001", ""),
            5500,
            List.of(),
            Optional.empty(),
            OrderCancellation.POSSIBLE));
  }

  /** 電話で受け付けて、取り消した受注 A-0014 を読めた。値は架空のもの。 */
  private static DetailReading cancelledPhone() {
    OrderDetail accepted = PHONE.detail().orElseThrow();
    OrderSummary summary = accepted.summary();
    return DetailReading.read(
        new OrderDetail(
            new OrderSummary(
                summary.orderNumber(),
                summary.orderedAt(),
                summary.bouquetName(),
                summary.shippingDate(),
                summary.deliveryDate(),
                summary.recipientName(),
                OrderChannel.PHONE,
                OrderStatus.CANCELLED),
            accepted.recipient(),
            accepted.message(),
            accepted.customer(),
            accepted.price(),
            accepted.requiredMaterials(),
            Optional.of(OffsetDateTime.parse("2026-12-20T15:30:12+09:00")),
            OrderCancellation.ALREADY_CANCELLED));
  }

  private static List<String> texts(MultiValueMap<String, String> query, DetailReading reading) {
    Optional<PhoneOrderNotice> notice = PhoneOrderNotice.of(query, reading);
    assertThat(notice).isPresent();
    return notice.get().texts();
  }

  private static MultiValueMap<String, String> query(
      String number, String outcome, String differs) {
    MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
    query.add("order", number);
    query.add("phoneOrder", outcome);
    if (differs != null) {
      query.add("differs", differs);
    }
    return query;
  }
}
