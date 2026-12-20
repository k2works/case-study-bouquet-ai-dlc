package com.bouquet.web;

import com.bouquet.shared.FieldError;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * 画面ごとに持つ、欄の並びと、欄と理由から誤りの文章を決める表です。
 *
 * @param fields 画面の上からの、欄の名前。行の中の欄は、行が出る所に並べる
 * @param texts 誤りから文章を作る
 */
public record FieldTexts(List<String> fields, Function<FieldError, String> texts) {

  public FieldTexts {
    fields = List.copyOf(fields);
  }

  /** 誤りの理由の文章です。 */
  String messageOf(FieldError error) {
    return texts.apply(error);
  }

  /** 画面の上からの順に並べます。行の中の欄は、行ごとにまとめます。業務の部品が返す順には頼りません（NFR2.9）。 */
  List<FieldError> inScreenOrder(List<FieldError> errors) {
    int rows =
        errors.stream()
            .filter(error -> error.row() != null)
            .mapToInt(this::placeOf)
            .min()
            .orElse(0);
    return errors.stream()
        .sorted(
            Comparator.<FieldError>comparingInt(
                    error -> error.row() == null ? placeOf(error) : rows)
                .thenComparingInt(error -> error.row() == null ? 0 : error.row())
                .thenComparingInt(this::placeOf))
        .toList();
  }

  private int placeOf(FieldError error) {
    return fields.indexOf(error.field());
  }
}
