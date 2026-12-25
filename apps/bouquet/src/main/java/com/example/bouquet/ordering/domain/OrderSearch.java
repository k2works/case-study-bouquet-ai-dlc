package com.example.bouquet.ordering.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

/**
 * 受注を探す条件（PD24、SC15）。範囲、届け日の読み替え、範囲に入らない日、ページの丸め、並びの向きを、保存先を読む前に決める。
 *
 * <p>範囲と絞り込みは、出荷日の始まり（含む）と終わり（含まない）にして渡す。そのため、保存先は出荷日の索引で読める。
 *
 * @param scopeFirst 範囲の出荷日の始まり。選べる日を読むときに使う
 * @param scopeEnd 範囲の出荷日の終わり（含まない）
 * @param first 範囲と絞り込みに合う出荷日の始まり
 * @param end 範囲と絞り込みに合う出荷日の終わり（含まない）。始まりと同じなら、当てはまる受注はない
 * @param newestFirst 出荷日の新しい順に並べるか
 * @param appliedDeliveryDate 実際に使った届け日。「すべて」として扱ったときは空
 * @param appliedShippingDate 実際に使った出荷日。「すべて」として扱ったときは空
 * @param page 示すページ。空なら、すべての受注を読む
 */
public record OrderSearch(
    LocalDate scopeFirst,
    LocalDate scopeEnd,
    LocalDate first,
    LocalDate end,
    boolean newestFirst,
    Optional<LocalDate> appliedDeliveryDate,
    Optional<LocalDate> appliedShippingDate,
    OptionalInt page) {

  /** 1 ページの件数。50 を書くのは、ここだけにする（Q11）。 */
  public static final int PAGE_SIZE = 50;

  /** 過去の範囲の始まり。どの受注の出荷日よりも前。 */
  private static final LocalDate EARLIEST = LocalDate.of(1, 1, 1);

  /** 今日以降の範囲の終わり。どの受注の出荷日よりも後。 */
  private static final LocalDate LATEST = LocalDate.of(9999, 12, 31);

  /** 出荷日が今日以降の受注（BR29.1）。今日は、渡された日時の日。 */
  public static OrderSearch upcoming(
      OffsetDateTime now,
      Optional<LocalDate> deliveryDate,
      Optional<LocalDate> shippingDate,
      OptionalInt page) {
    return within(now.toLocalDate(), LATEST, false, deliveryDate, shippingDate, page);
  }

  /** 出荷日が昨日までの受注（BR29.1）。 */
  public static OrderSearch past(
      OffsetDateTime now,
      Optional<LocalDate> deliveryDate,
      Optional<LocalDate> shippingDate,
      OptionalInt page) {
    return within(EARLIEST, now.toLocalDate(), true, deliveryDate, shippingDate, page);
  }

  /**
   * 範囲の中で絞り込む（BR29.3）。届け日は前日の出荷日に読み替え、範囲に入らない日は「すべて」にする。 使う出荷日が 1 つならその日だけ、2
   * つ（届け日が出荷日の次の日でない）なら当てはまる受注はない。
   */
  private static OrderSearch within(
      LocalDate scopeFirst,
      LocalDate scopeEnd,
      boolean newestFirst,
      Optional<LocalDate> deliveryDate,
      Optional<LocalDate> shippingDate,
      OptionalInt page) {
    Optional<LocalDate> delivery =
        deliveryDate.filter(date -> isIn(ShippingDate.of(date), scopeFirst, scopeEnd));
    Optional<LocalDate> shipping = shippingDate.filter(date -> isIn(date, scopeFirst, scopeEnd));
    List<LocalDate> days =
        Stream.of(delivery.map(ShippingDate::of), shipping)
            .flatMap(Optional::stream)
            .distinct()
            .toList();
    LocalDate first = days.isEmpty() ? scopeFirst : days.getFirst();
    LocalDate end = days.size() == 1 ? first.plusDays(1) : narrowedEnd(days, first, scopeEnd);
    return new OrderSearch(scopeFirst, scopeEnd, first, end, newestFirst, delivery, shipping, page);
  }

  /** 絞り込みがなければ範囲の終わり。合わない 2 つの日なら、始まりと同じ日（当てはまる受注はない）。 */
  private static LocalDate narrowedEnd(List<LocalDate> days, LocalDate first, LocalDate scopeEnd) {
    return days.isEmpty() ? scopeEnd : first;
  }

  private static boolean isIn(LocalDate date, LocalDate first, LocalDate end) {
    return !date.isBefore(first) && date.isBefore(end);
  }

  /** 最後のページ。0 件のときは 1。 */
  public static int lastPage(int totalCount) {
    return Math.max(1, Math.ceilDiv(totalCount, PAGE_SIZE));
  }

  /** ページを、1 から最後のページまでに丸める（BR29.5）。ページがなければ、そのまま。 */
  public OrderSearch onPageWithin(int totalCount) {
    if (page.isEmpty()) {
      return this;
    }
    int shown = Math.clamp(page.getAsInt(), 1, lastPage(totalCount));
    return new OrderSearch(
        scopeFirst,
        scopeEnd,
        first,
        end,
        newestFirst,
        appliedDeliveryDate,
        appliedShippingDate,
        OptionalInt.of(shown));
  }

  /** 読む行の上限。ページがなければ、上限はない。 */
  public OptionalInt limit() {
    return page.isPresent() ? OptionalInt.of(PAGE_SIZE) : OptionalInt.empty();
  }

  /** 読み始める位置。ページがなければ先頭。 */
  public long offset() {
    return page.isPresent() ? Math.multiplyExact(page.getAsInt() - 1L, PAGE_SIZE) : 0;
  }
}
