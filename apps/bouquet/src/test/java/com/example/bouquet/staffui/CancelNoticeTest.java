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
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** 移った先の S2 の、取り消しの知らせの選び方（RD66、BR45.5、SD51）。保存先を読まず、アドレスの値と読めたかどうかだけで選ぶ。 */
@Tag("u9")
@DisplayName("取り消しの知らせ")
class CancelNoticeTest {

  private static final String NUMBER = "A-0012";
  private static final DetailReading CANCELLED =
      read(OrderStatus.CANCELLED, OrderCancellation.ALREADY_CANCELLED);
  private static final DetailReading TOO_LATE =
      read(OrderStatus.ACCEPTED, OrderCancellation.TOO_LATE);
  private static final DetailReading POSSIBLE =
      read(OrderStatus.ACCEPTED, OrderCancellation.POSSIBLE);

  static Stream<Arguments> chosen() {
    return Stream.of(
        Arguments.of("done", CANCELLED, CancelNotice.Kind.DONE),
        Arguments.of("already", CANCELLED, CancelNotice.Kind.ALREADY),
        Arguments.of("tooLate", TOO_LATE, CancelNotice.Kind.TOO_LATE),
        Arguments.of("done", DetailReading.LIST_FAILED, CancelNotice.Kind.SETTLED_UNREADABLE),
        Arguments.of("already", DetailReading.DETAIL_FAILED, CancelNotice.Kind.SETTLED_UNREADABLE),
        Arguments.of("tooLate", DetailReading.LIST_FAILED, CancelNotice.Kind.KEPT_UNREADABLE),
        Arguments.of("tooLate", DetailReading.DETAIL_FAILED, CancelNotice.Kind.KEPT_UNREADABLE));
  }

  @ParameterizedTest
  @MethodSource("chosen")
  @DisplayName("値と読めた状態が合うとき、読めないときは、表のとおりの種類を選び、アドレスの値を除く印を付ける")
  void choosesByTable(String cancel, DetailReading reading, CancelNotice.Kind kind) {
    Optional<CancelNotice> notice = CancelNotice.of(query(NUMBER, cancel), reading);

    assertThat(notice)
        .hasValueSatisfying(found -> {
          assertThat(found.kind()).isEqualTo(kind);
          assertThat(found.orderNumber()).isEqualTo(NUMBER);
          assertThat(found.dropsAddressValue()).isTrue();
        });
  }

  static Stream<Arguments> notChosen() {
    return Stream.of(
        Arguments.of("done", POSSIBLE),
        Arguments.of("done", TOO_LATE),
        Arguments.of("already", POSSIBLE),
        Arguments.of("tooLate", CANCELLED),
        Arguments.of("tooLate", POSSIBLE),
        Arguments.of("done", DetailReading.NOT_FOUND),
        Arguments.of("tooLate", DetailReading.NOT_FOUND),
        Arguments.of("notFound", CANCELLED),
        Arguments.of("notFound", DetailReading.NOT_FOUND),
        Arguments.of("notFound", DetailReading.LIST_FAILED));
  }

  @ParameterizedTest
  @MethodSource("notChosen")
  @DisplayName("読めて状態が合わないとき、見つからないとき、notFound の値のときは、知らせを選ばない")
  void choosesNothing(String cancel, DetailReading reading) {
    assertThat(CancelNotice.of(query(NUMBER, cancel), reading)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"x", "Done", "", "DONE", "done ", "cancelled"})
  @DisplayName("決まった値でない cancel は、知らせを選ばない")
  void ignoresUnknownValue(String cancel) {
    assertThat(CancelNotice.of(query(NUMBER, cancel), CANCELLED)).isEmpty();
    assertThat(CancelNotice.of(query(NUMBER, cancel), DetailReading.LIST_FAILED)).isEmpty();
  }

  @Test
  @DisplayName("cancel や order の値が 2 つあるとき、値がないときは、知らせを選ばない")
  void ignoresDoubledValues() {
    MultiValueMap<String, String> twoCancels = query(NUMBER, "done");
    twoCancels.add("cancel", "done");
    MultiValueMap<String, String> twoOrders = query(NUMBER, "done");
    twoOrders.add("order", NUMBER);
    MultiValueMap<String, String> noOrder = new LinkedMultiValueMap<>();
    noOrder.add("cancel", "done");

    for (MultiValueMap<String, String> query : List.of(twoCancels, twoOrders, noOrder)) {
      assertThat(CancelNotice.of(query, CANCELLED)).isEmpty();
      assertThat(CancelNotice.of(query, DetailReading.LIST_FAILED)).isEmpty();
    }
    assertThat(CancelNotice.of(new LinkedMultiValueMap<>(), CANCELLED)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"B-1", "A-12", "A-1234567890", "a-0012", "A-0012\nx"})
  @DisplayName("受注番号の形が違えば、読めないときも知らせを選ばない")
  void ignoresMalformedNumber(String number) {
    assertThat(CancelNotice.of(query(number, "done"), DetailReading.LIST_FAILED)).isEmpty();
    assertThat(CancelNotice.of(query("A-" + "1".repeat(198), "done"), DetailReading.LIST_FAILED))
        .isEmpty();
  }

  @Test
  @DisplayName("cancel=notFound は文を作らず、内容が見つからないときだけ、見つからない文に操作の場所を移す（RD75）")
  void pointsToMissingOnlyWhenNotFound() {
    assertThat(CancelNotice.pointsToMissing(query(NUMBER, "notFound"), DetailReading.NOT_FOUND))
        .isTrue();
    assertThat(CancelNotice.pointsToMissing(query(NUMBER, "notFound"), CANCELLED)).isFalse();
    assertThat(CancelNotice.pointsToMissing(query(NUMBER, "notFound"), DetailReading.LIST_FAILED))
        .isFalse();
    assertThat(CancelNotice.pointsToMissing(query(NUMBER, "done"), DetailReading.NOT_FOUND))
        .isFalse();
    assertThat(CancelNotice.pointsToMissing(query("B-1", "notFound"), DetailReading.NOT_FOUND))
        .isFalse();
  }

  @Test
  @DisplayName("POST の答えの知らせは、アドレスの値を除く印を付けない。故障の知らせは問い合わせの番号を持つ")
  void answersPost() {
    CancelNotice unreadable = CancelNotice.unreadableNumber();
    CancelNotice fault = CancelNotice.fault("abcd1234");

    assertThat(unreadable.kind()).isEqualTo(CancelNotice.Kind.UNREADABLE_NUMBER);
    assertThat(unreadable.dropsAddressValue()).isFalse();
    assertThat(unreadable.tone()).isEqualTo("info");
    assertThat(unreadable.role()).isEqualTo("status");
    assertThat(fault.kind()).isEqualTo(CancelNotice.Kind.FAULT);
    assertThat(fault.inquiryNumber()).isEqualTo("abcd1234");
    assertThat(fault.dropsAddressValue()).isFalse();
    assertThat(fault.tone()).isEqualTo("error");
    assertThat(fault.role()).isEqualTo("alert");
  }

  @Test
  @DisplayName("色と役割は、done が成功と status、already が案内と status、ほかは誤りと alert")
  void tonesByKind() {
    assertThat(notice(CANCELLED, "done"))
        .extracting(CancelNotice::tone, CancelNotice::role)
        .containsExactly("success", "status");
    assertThat(notice(CANCELLED, "already"))
        .extracting(CancelNotice::tone, CancelNotice::role)
        .containsExactly("info", "status");
    assertThat(notice(TOO_LATE, "tooLate"))
        .extracting(CancelNotice::tone, CancelNotice::role)
        .containsExactly("error", "alert");
    assertThat(notice(DetailReading.LIST_FAILED, "done"))
        .extracting(CancelNotice::tone, CancelNotice::role)
        .containsExactly("error", "alert");
  }

  @Test
  @DisplayName("文字にしたときは、種類と受注番号だけを出す")
  void printsOnlyKind() {
    assertThat(notice(CANCELLED, "done").toString()).isEqualTo("CancelNotice[DONE A-0012]");
  }

  private static CancelNotice notice(DetailReading reading, String cancel) {
    return CancelNotice.of(query(NUMBER, cancel), reading).orElseThrow();
  }

  private static MultiValueMap<String, String> query(String number, String cancel) {
    MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
    query.add("order", number);
    query.add("cancel", cancel);
    return query;
  }

  private static DetailReading read(OrderStatus status, OrderCancellation cancellation) {
    return DetailReading.read(
        new OrderDetail(
            new OrderSummary(
                NUMBER,
                OffsetDateTime.parse("2026-12-19T09:40+09:00"),
                "見本の花束",
                LocalDate.parse("2026-12-21"),
                LocalDate.parse("2026-12-22"),
                "見本 一郎",
                OrderChannel.WEB,
                status),
            new OrderDetail.Person("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new OrderDetail.Orderer("見本 花子", "000-0000-0001", ""),
            5500,
            List.of(),
            status == OrderStatus.CANCELLED
                ? Optional.of(OffsetDateTime.parse("2026-12-20T15:30:12+09:00"))
                : Optional.empty(),
            cancellation));
  }
}
