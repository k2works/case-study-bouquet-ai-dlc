package com.bouquet.staffconsole;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.shared.Limits;
import com.bouquet.web.FormInput;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 花束の登録の画面にある、使う単品の行です。
 *
 * @param lines 入れられた文字のままの行
 * @param focus キーボードの位置を移す行。移さないときは -1
 */
public record BouquetRows(List<BouquetRegistration.Line> lines, int focus) {

  private static final int NO_FOCUS = -1;
  private static final String ADD = "add";
  private static final BouquetRegistration.Line EMPTY_LINE = new BouquetRegistration.Line("", "");

  public BouquetRows {
    lines = List.copyOf(lines);
  }

  /** 初めに出す、空の 1 行です。 */
  static BouquetRows initial() {
    return new BouquetRows(List.of(EMPTY_LINE), NO_FOCUS);
  }

  static BouquetRows in(FormInput form) {
    List<String> items = form.all("itemId");
    List<String> quantities = form.all("quantity");
    return new BouquetRows(
        IntStream.range(0, Math.max(items.size(), quantities.size()))
            .mapToObj(row -> new BouquetRegistration.Line(at(items, row), at(quantities, row)))
            .toList(),
        NO_FOCUS);
  }

  /** 保存されている花束の行です。 */
  static BouquetRows of(BouquetSnapshot bouquet) {
    return new BouquetRows(
        bouquet.composition().stream()
            .map(part ->
                new BouquetRegistration.Line(
                    String.valueOf(part.itemId()), String.valueOf(part.quantity())))
            .toList(),
        NO_FOCUS);
  }

  /** 誤りの後にキーボードの位置を移せるように、行がなければ空の 1 行を出します（NFR2.9）。 */
  BouquetRows orOneEmpty() {
    return lines.isEmpty() ? initial() : this;
  }

  /**
   * 行を足すか、外します。キーボードの位置は、足した行か、外した行の前の行へ移します（interaction-spec.md の S-05b）。
   *
   * @param change 足すときは add、外すときは行の番号（0 から）。ほかの値なら変えない
   */
  BouquetRows changed(String change) {
    List<BouquetRegistration.Line> next = new ArrayList<>(lines);
    if (ADD.equals(change)) {
      if (next.size() < Limits.COMPOSITION_ROWS) {
        next.add(EMPTY_LINE);
      }
      return new BouquetRows(next, next.size() - 1);
    }
    int removed =
        IntStream.range(0, next.size())
            .filter(row -> String.valueOf(row).equals(change))
            .findFirst()
            .orElse(NO_FOCUS);
    if (removed == NO_FOCUS) {
      return this;
    }
    next.remove(removed);
    return new BouquetRows(next, Math.min(Math.max(removed - 1, 0), next.size() - 1));
  }

  private static String at(List<String> values, int row) {
    return row < values.size() ? values.get(row) : "";
  }
}
