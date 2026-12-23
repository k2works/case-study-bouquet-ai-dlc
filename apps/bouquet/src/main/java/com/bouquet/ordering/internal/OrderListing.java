package com.bouquet.ordering.internal;

import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderListPage;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;

/** 受注の一覧の条件を調べ、1 ページ分を読みます（BR19.2、BR19.3）。 */
final class OrderListing {

  private static final Pattern DIGITS = Pattern.compile("[0-9]{1,9}");

  private final OrderQueries queries;

  OrderListing(OrderQueries queries) {
    this.queries = queries;
  }

  Result<OrderListPage> page(OrderListFilter filter) {
    InputCheck check = new InputCheck();
    OrderCondition condition =
        new OrderCondition(
            optionalDate(check, "deliveryDate", filter.deliveryDate()),
            optionalDate(check, "shippingDate", filter.shippingDate()),
            optionalStatus(check, filter.status()));
    return check.resultOf(() -> read(condition, requestedPage(filter.page())));
  }

  private OrderListPage read(OrderCondition condition, int requested) {
    int total = queries.count(condition);
    int pageCount = (total + OrderListPage.SIZE - 1) / OrderListPage.SIZE;
    int page = Math.max(1, Math.min(requested, pageCount));
    List<OrderListRow> rows =
        total == 0
            ? List.of()
            : queries.page(condition, OrderListPage.SIZE, (page - 1) * OrderListPage.SIZE);
    return new OrderListPage(rows, total, page, pageCount);
  }

  /** 数でない、または 1 より小さいときは 1 ページ目です。桁が多すぎる数は、最後のページに寄せます。 */
  private static int requestedPage(String text) {
    String stripped = text == null ? "" : text.strip();
    if (stripped.isEmpty()) {
      return 1;
    }
    if (!DIGITS.matcher(stripped).matches()) {
      return stripped.matches("[0-9]+") ? Integer.MAX_VALUE : 1;
    }
    return Math.max(1, Integer.parseInt(stripped));
  }

  private static LocalDate optionalDate(InputCheck check, String field, String value) {
    return blank(value) ? null : check.date(field, value);
  }

  private static OrderStatus optionalStatus(InputCheck check, String value) {
    if (blank(value)) {
      return null;
    }
    try {
      return OrderStatus.valueOf(value.strip());
    } catch (IllegalArgumentException e) {
      check.reject("status", FieldReason.FORMAT);
      return null;
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
