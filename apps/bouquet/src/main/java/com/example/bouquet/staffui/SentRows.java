package com.example.bouquet.staffui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.springframework.util.MultiValueMap;

/** 同じ名前の欄が何度も届く、行の並びを読む。 */
final class SentRows {

  private SentRows() {}

  /** 2 つの欄を 1 行にまとめる。数が合わないときは、足りない欄を空として扱う。 */
  static <T> List<T> read(
      MultiValueMap<String, String> sent,
      String first,
      String second,
      BiFunction<String, String, T> toRow) {
    List<String> firsts = sent.getOrDefault(first, List.of());
    List<String> seconds = sent.getOrDefault(second, List.of());
    List<T> rows = new ArrayList<>();
    for (int row = 0; row < Math.max(firsts.size(), seconds.size()); row++) {
      rows.add(toRow.apply(valueAt(firsts, row), valueAt(seconds, row)));
    }
    return List.copyOf(rows);
  }

  private static String valueAt(List<String> values, int row) {
    return row < values.size() ? values.get(row) : "";
  }
}
