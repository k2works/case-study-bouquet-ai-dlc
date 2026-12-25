package com.example.bouquet.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("u5")
@DisplayName("受注を探す条件")
class OrderSearchTest {

  /** 12/19 の朝。 */
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");

  private static final Optional<LocalDate> ALL = Optional.empty();

  @Nested
  @DisplayName("範囲（BR29.1）")
  class Scope {

    @Test
    @DisplayName("今日以降は、出荷日が今日の受注から入れ、昨日の受注は入れない")
    void upcomingStartsToday() {
      OrderSearch search = OrderSearch.upcoming(NOW, ALL, ALL, OptionalInt.empty());

      assertThat(search.first()).isEqualTo(date("2026-12-19"));
      assertThat(contains(search, "2026-12-19")).isTrue();
      assertThat(contains(search, "2027-12-31")).isTrue();
      assertThat(contains(search, "2026-12-18")).isFalse();
      assertThat(search.scopeFirst()).isEqualTo(search.first());
      assertThat(search.scopeEnd()).isEqualTo(search.end());
    }

    @Test
    @DisplayName("過去は、出荷日が昨日までの受注を入れ、今日の受注は入れない")
    void pastEndsYesterday() {
      OrderSearch search = OrderSearch.past(NOW, ALL, ALL, OptionalInt.empty());

      assertThat(search.end()).isEqualTo(date("2026-12-19"));
      assertThat(contains(search, "2026-12-18")).isTrue();
      assertThat(contains(search, "2000-01-01")).isTrue();
      assertThat(contains(search, "2026-12-19")).isFalse();
    }

    @ParameterizedTest
    @CsvSource({
      "2026-12-19T23:59:59+09:00, 2026-12-19",
      "2026-12-20T00:00:00+09:00, 2026-12-20",
      "2026-12-31T23:59:59+09:00, 2026-12-31",
      "2027-01-01T00:00:00+09:00, 2027-01-01"
    })
    @DisplayName("今日は、渡された日時の日本時間の日。日付の境目と年の境目で変わる（NFR14.10）")
    void todayFollowsNow(OffsetDateTime now, LocalDate today) {
      assertThat(OrderSearch.upcoming(now, ALL, ALL, OptionalInt.empty()).first()).isEqualTo(today);
      assertThat(OrderSearch.past(now, ALL, ALL, OptionalInt.empty()).end()).isEqualTo(today);
    }
  }

  @Nested
  @DisplayName("絞り込み（BR29.3）")
  class Filter {

    @ParameterizedTest(name = "届け日 {0}、出荷日 {1}")
    @CsvSource(
        nullValues = "-",
        value = {
          // W35 の表。今日は 12/19
          "-, 2026-12-21, 2026-12-21, 2026-12-22, -, 2026-12-21",
          "2026-12-23, -, 2026-12-22, 2026-12-23, 2026-12-23, -",
          "2026-12-22, 2026-12-21, 2026-12-21, 2026-12-22, 2026-12-22, 2026-12-21",
          "2026-12-23, 2026-12-21, 2026-12-22, 2026-12-22, 2026-12-23, 2026-12-21",
          "-, 2026-12-25, 2026-12-25, 2026-12-26, -, 2026-12-25",
          "2026-12-19, -, 2026-12-19, 9999-12-31, -, -"
        })
    @DisplayName("今日以降では、届け日を前日の出荷日に読み替え、範囲に入らない日は「すべて」にする（W35）")
    void narrowsUpcoming(
        LocalDate deliveryDate,
        LocalDate shippingDate,
        LocalDate first,
        LocalDate end,
        LocalDate appliedDelivery,
        LocalDate appliedShipping) {
      OrderSearch search =
          OrderSearch.upcoming(
              NOW,
              Optional.ofNullable(deliveryDate),
              Optional.ofNullable(shippingDate),
              OptionalInt.empty());

      assertThat(search.first()).isEqualTo(first);
      assertThat(search.end()).isEqualTo(end);
      assertThat(search.appliedDeliveryDate()).isEqualTo(Optional.ofNullable(appliedDelivery));
      assertThat(search.appliedShippingDate()).isEqualTo(Optional.ofNullable(appliedShipping));
    }

    @Test
    @DisplayName("届け日が出荷日の次の日でなければ、どちらの日も使ったまま、当てはまる受注はない")
    void matchesNothingWhenDatesDisagree() {
      OrderSearch search =
          OrderSearch.upcoming(
              NOW, Optional.of(date("2026-12-23")), Optional.of(date("2026-12-21")), page(1));

      assertThat(search.first()).isEqualTo(search.end());
      assertThat(contains(search, "2026-12-21")).isFalse();
      assertThat(contains(search, "2026-12-22")).isFalse();
    }

    @Test
    @DisplayName("過去では、届け日 12/19 は出荷日 12/18 なので範囲に入り、出荷日 12/19 は入らない（Q13）")
    void narrowsPast() {
      OrderSearch delivery = OrderSearch.past(NOW, Optional.of(date("2026-12-19")), ALL, page(1));
      OrderSearch shipping = OrderSearch.past(NOW, ALL, Optional.of(date("2026-12-19")), page(1));

      assertThat(delivery.first()).isEqualTo(date("2026-12-18"));
      assertThat(delivery.end()).isEqualTo(date("2026-12-19"));
      assertThat(delivery.appliedDeliveryDate()).contains(date("2026-12-19"));
      assertThat(shipping.appliedShippingDate()).isEmpty();
      assertThat(shipping.first()).isEqualTo(shipping.scopeFirst());
      assertThat(shipping.end()).isEqualTo(date("2026-12-19"));
    }

    @Test
    @DisplayName("絞り込んでも、選べる日を読む範囲は変わらない（BR29.4）")
    void keepsScopeForSelectableDates() {
      OrderSearch search =
          OrderSearch.upcoming(
              NOW, Optional.of(date("2026-12-23")), Optional.of(date("2026-12-22")), page(1));

      assertThat(search.scopeFirst()).isEqualTo(date("2026-12-19"));
      assertThat(search.scopeEnd()).isEqualTo(date("9999-12-31"));
    }

    @ParameterizedTest
    @CsvSource({
      "2026-12-19T23:59:59+09:00, true",
      "2026-12-20T00:00:00+09:00, false",
    })
    @DisplayName("12/19 の終わりまでは、出荷日 12/19 と届け日 12/20 を今日以降で使い、12/20 になると過去で使う（NFR14.10）")
    void switchesAtMidnight(OffsetDateTime now, boolean upcoming) {
      Optional<LocalDate> shipping = Optional.of(date("2026-12-19"));
      Optional<LocalDate> delivery = Optional.of(date("2026-12-20"));

      assertThat(OrderSearch.upcoming(now, ALL, shipping, page(1)).appliedShippingDate())
          .isEqualTo(upcoming ? shipping : ALL);
      assertThat(OrderSearch.upcoming(now, delivery, ALL, page(1)).appliedDeliveryDate())
          .isEqualTo(upcoming ? delivery : ALL);
      assertThat(OrderSearch.past(now, ALL, shipping, page(1)).appliedShippingDate())
          .isEqualTo(upcoming ? ALL : shipping);
      assertThat(OrderSearch.past(now, delivery, ALL, page(1)).appliedDeliveryDate())
          .isEqualTo(upcoming ? ALL : delivery);
    }

    @Test
    @DisplayName("年をまたいでも、届け日 1/1 は出荷日 12/31 として探す")
    void crossesYear() {
      OrderSearch search =
          OrderSearch.upcoming(
              OffsetDateTime.parse("2026-12-31T12:00:00+09:00"),
              Optional.of(date("2027-01-01")),
              ALL,
              page(1));

      assertThat(search.first()).isEqualTo(date("2026-12-31"));
      assertThat(search.end()).isEqualTo(date("2027-01-01"));
      assertThat(search.appliedDeliveryDate()).contains(date("2027-01-01"));
    }
  }

  @Nested
  @DisplayName("ページ（BR29.5、SC15）")
  class Pages {

    @Test
    @DisplayName("1 ページは 50 件")
    void holdsFiftyOrders() {
      assertThat(OrderSearch.PAGE_SIZE).isEqualTo(50);
    }

    @ParameterizedTest
    @CsvSource({"0, 1", "1, 1", "50, 1", "51, 2", "100, 2", "101, 3", "230, 5"})
    @DisplayName("最後のページは、件数を 50 で割って切り上げた数。0 件は 1")
    void countsPages(int totalCount, int lastPage) {
      assertThat(OrderSearch.lastPage(totalCount)).isEqualTo(lastPage);
    }

    @ParameterizedTest
    @CsvSource({
      "0, 51, 1",
      "-3, 51, 1",
      "1, 51, 1",
      "2, 51, 2",
      "3, 51, 2",
      "5, 230, 5",
      "9, 230, 5",
      "999999999, 230, 5",
      "1, 0, 1",
      "7, 0, 1"
    })
    @DisplayName("0 以下のページは 1、最後より大きいページは最後、0 件は 1 にする（W36）")
    void roundsPage(int page, int totalCount, int shown) {
      OrderSearch search = upcoming(page).onPageWithin(totalCount);

      assertThat(search.page()).hasValue(shown);
    }

    @ParameterizedTest
    @CsvSource({"1, 51, 0", "2, 51, 50", "1, 230, 0", "2, 230, 50", "5, 230, 200", "9, 230, 200"})
    @DisplayName("読む行の上限は 50、読み始める位置は丸めたページから作る")
    void readsOnePage(int page, int totalCount, long offset) {
      OrderSearch search = upcoming(page).onPageWithin(totalCount);

      assertThat(search.limit()).hasValue(OrderSearch.PAGE_SIZE);
      assertThat(search.offset()).isEqualTo(offset);
    }

    @Test
    @DisplayName("ページがないときは、上限なしで先頭から読む（CT5 の全件）")
    void readsAllWithoutPage() {
      OrderSearch search =
          OrderSearch.upcoming(NOW, ALL, ALL, OptionalInt.empty()).onPageWithin(230);

      assertThat(search.page()).isEmpty();
      assertThat(search.limit()).isEmpty();
      assertThat(search.offset()).isZero();
    }

    @Test
    @DisplayName("9 桁のページは、丸める前でも、位置の計算があふれない")
    void doesNotOverflow() {
      OrderSearch search = upcoming(999_999_999);

      assertThat(search.offset()).isEqualTo(49_999_999_900L);
      assertThat(search.onPageWithin(230).offset()).isEqualTo(200);
    }

    @Test
    @DisplayName("ページを丸めても、範囲と絞り込みは変わらない")
    void keepsFilterWhenRounding() {
      OrderSearch search = OrderSearch.past(NOW, Optional.of(date("2026-12-10")), ALL, page(4));

      OrderSearch rounded = search.onPageWithin(60);

      assertThat(rounded.page()).hasValue(2);
      assertThat(rounded.first()).isEqualTo(search.first());
      assertThat(rounded.end()).isEqualTo(search.end());
      assertThat(rounded.appliedDeliveryDate()).isEqualTo(search.appliedDeliveryDate());
      assertThat(rounded.newestFirst()).isTrue();
    }
  }

  @Nested
  @DisplayName("並び（BR29.2）")
  class Ordering {

    @Test
    @DisplayName("今日以降は出荷日の近い順、過去は新しい順")
    void choosesDirection() {
      assertThat(OrderSearch.upcoming(NOW, ALL, ALL, page(1)).newestFirst()).isFalse();
      assertThat(OrderSearch.past(NOW, ALL, ALL, page(1)).newestFirst()).isTrue();
    }
  }

  private static OrderSearch upcoming(int page) {
    return OrderSearch.upcoming(NOW, ALL, ALL, page(page));
  }

  private static OptionalInt page(int page) {
    return OptionalInt.of(page);
  }

  private static boolean contains(OrderSearch search, String shippingDate) {
    LocalDate date = date(shippingDate);
    return !date.isBefore(search.first()) && date.isBefore(search.end());
  }

  private static LocalDate date(String text) {
    return LocalDate.parse(text);
  }
}
