package com.example.bouquet.staffui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Stream;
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
    return read(sent, List.of(first, second)).stream()
        .map(row -> toRow.apply(row.get(0), row.get(1)))
        .toList();
  }

  /** 決めた名前の欄を、名前の順に並べた 1 行にまとめる。数が合わないときは、足りない欄を空として扱う。 */
  static List<List<String>> read(MultiValueMap<String, String> sent, List<String> names) {
    List<List<String>> columns =
        names.stream().map(name -> sent.getOrDefault(name, List.of())).toList();
    int count = columns.stream().mapToInt(List::size).max().orElse(0);
    List<List<String>> rows = new ArrayList<>();
    for (int row = 0; row < count; row++) {
      rows.add(valuesAt(columns.stream(), row));
    }
    return List.copyOf(rows);
  }

  /** 同じ名前の欄が何度か届いたときは、後の値を使う。画面の動きが隠れた欄を書き換えたときも、後のものが今の値になる。 */
  static String last(MultiValueMap<String, String> sent, String name) {
    List<String> values = sent.getOrDefault(name, List.of());
    return values.isEmpty() ? "" : values.getLast();
  }

  private static List<String> valuesAt(Stream<List<String>> columns, int row) {
    return columns.map(values -> row < values.size() ? values.get(row) : "").toList();
  }
}
