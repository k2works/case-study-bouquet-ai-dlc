package com.example.bouquet.productcatalog.application;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/** 写真の確かめの答え（CT3 の checkPhoto）。 */
public sealed interface PhotoCheckAnswer {

  /**
   * 使える写真。
   *
   * @param format jpeg か png か webp
   * @param width 幅
   * @param height 高さ
   */
  record Ok(String format, int width, int height) implements PhotoCheckAnswer {}

  /**
   * 使えない写真。
   *
   * @param errors 写真の欄の誤り
   */
  record InvalidInput(List<FieldError> errors) implements PhotoCheckAnswer {

    /** 並びを写して持つ。 */
    public InvalidInput {
      errors = List.copyOf(errors);
    }
  }

  /** 読み解きの席が空かなかった（SC7）。何も預からない。 */
  record Busy() implements PhotoCheckAnswer {}
}
