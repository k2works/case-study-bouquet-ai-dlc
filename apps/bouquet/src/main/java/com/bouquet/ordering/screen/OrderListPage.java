package com.bouquet.ordering.screen;

import java.util.List;

/**
 * 受注一覧の 1 ページ分です（S-03、BR19.3）。
 *
 * @param rows このページの行。50 件以内
 * @param totalCount 条件に合う受注の全件数
 * @param page 今のページ。1 から
 * @param pageCount 全ページ数。0 件のときは 0
 */
public record OrderListPage(List<OrderListRow> rows, int totalCount, int page, int pageCount) {

  /** 1 ページの件数です（BR19.3）。 */
  public static final int SIZE = 50;

  public OrderListPage {
    rows = List.copyOf(rows);
  }

  /** このページの最初の行の、全体での番号です。0 件のときは 0 です。 */
  public int firstNumber() {
    return totalCount == 0 ? 0 : (page - 1) * SIZE + 1;
  }

  /** このページの最後の行の、全体での番号です。0 件のときは 0 です。 */
  public int lastNumber() {
    return totalCount == 0 ? 0 : (page - 1) * SIZE + rows.size();
  }

  public boolean hasPrevious() {
    return page > 1;
  }

  public boolean hasNext() {
    return page < pageCount;
  }
}
