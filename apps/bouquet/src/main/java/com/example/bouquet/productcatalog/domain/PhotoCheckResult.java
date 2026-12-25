package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/** 写真の確かめの答え（CT3 の checkPhoto）。 */
public sealed interface PhotoCheckResult {

  /**
   * 使える写真。
   *
   * @param format 形式
   * @param width 幅
   * @param height 高さ
   */
  record Ok(PhotoFormat format, int width, int height) implements PhotoCheckResult {}

  /**
   * 使えない写真。
   *
   * @param errors 写真の欄の誤り
   */
  record Invalid(List<FieldError> errors) implements PhotoCheckResult {

    /** 並びを写して持つ。 */
    public Invalid {
      errors = List.copyOf(errors);
    }
  }
}
