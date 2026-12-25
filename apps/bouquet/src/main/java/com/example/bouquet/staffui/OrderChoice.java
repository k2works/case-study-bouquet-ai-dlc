package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderQuery;
import com.example.bouquet.ordering.application.OrderScope;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.StringJoiner;
import java.util.regex.Pattern;
import org.springframework.util.MultiValueMap;

/**
 * S2 のアドレスで選んだ範囲、絞り込み、ページ、受注番号（SD29、BR30.2）。
 *
 * <p>アドレスの文字を型に直すだけで、範囲に入るか、ページが最後より大きいかは Ordering が決める。どんな値でも例外を投げない。
 *
 * @param past 過去の範囲か。値が past のときだけ過去にする
 * @param deliveryDate 届け日。読めない値はなし
 * @param shippingDate 出荷日。読めない値はなし
 * @param page ページ。読めない値と 0 は 1
 * @param order 内容を見る受注番号。文字のまま Ordering に渡す
 */
record OrderChoice(
    boolean past,
    Optional<LocalDate> deliveryDate,
    Optional<LocalDate> shippingDate,
    int page,
    Optional<String> order) {

  private static final String PAST = "past";
  private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
  private static final Pattern PAGE = Pattern.compile("[0-9]{1,9}");
  private static final int FIRST_YEAR = 2000;
  private static final int LAST_YEAR = 2999;

  static OrderChoice of(MultiValueMap<String, String> query) {
    return new OrderChoice(
        single(query, "scope").filter(PAST::equals).isPresent(),
        single(query, "deliveryDate").flatMap(OrderChoice::date),
        single(query, "shippingDate").flatMap(OrderChoice::date),
        single(query, "page").map(OrderChoice::page).orElse(1),
        single(query, "order").filter(number -> !number.isEmpty()));
  }

  /** Ordering に渡す条件。page は必ず渡す（BR29.5、Q11）。 */
  OrderQuery query() {
    return new OrderQuery(
        past ? OrderScope.PAST : OrderScope.UPCOMING,
        deliveryDate,
        shippingDate,
        OptionalInt.of(page));
  }

  /**
   * S2 のアドレス。scope、deliveryDate、shippingDate、page、order だけを、決まりの値でないときに入れる（BR30.2、SD33）。
   *
   * @param page 1 なら入れない
   */
  static String address(
      boolean past,
      Optional<LocalDate> deliveryDate,
      Optional<LocalDate> shippingDate,
      int page,
      Optional<String> order) {
    StringJoiner query = new StringJoiner("&", "?", "").setEmptyValue("");
    if (past) {
      query.add("scope=" + PAST);
    }
    deliveryDate.ifPresent(date -> query.add("deliveryDate=" + date));
    shippingDate.ifPresent(date -> query.add("shippingDate=" + date));
    if (page > 1) {
      query.add("page=" + page);
    }
    order.ifPresent(
        number -> query.add("order=" + URLEncoder.encode(number, StandardCharsets.UTF_8)));
    return StaffAddresses.ORDERS + query;
  }

  /** 同じ名前の値が 1 つだけ届いたときの値。2 つ以上なら使わない（SD13 と同じ）。 */
  private static Optional<String> single(MultiValueMap<String, String> query, String name) {
    List<String> values = query.getOrDefault(name, List.of());
    return values.size() == 1 ? Optional.of(values.getFirst()) : Optional.empty();
  }

  /** 4 桁の年の yyyy-MM-dd で、年が 2000 から 2999 の、ある日だけを読む（SD29、Q10）。 */
  private static Optional<LocalDate> date(String text) {
    if (!DATE.matcher(text).matches()) {
      return Optional.empty();
    }
    try {
      LocalDate date = LocalDate.parse(text);
      return date.getYear() >= FIRST_YEAR && date.getYear() <= LAST_YEAR
          ? Optional.of(date)
          : Optional.empty();
    } catch (DateTimeParseException notADay) {
      return Optional.empty();
    }
  }

  /** 1 から 9 桁の数字だけを読み、0 と読めない値は 1 にする（BR29.5）。 */
  private static int page(String text) {
    return PAGE.matcher(text).matches() ? Math.max(1, Integer.parseInt(text)) : 1;
  }
}
