package com.bouquet.web;

import com.bouquet.shared.FieldError;

/** 画面ごとに持つ、欄と理由から誤りの文章を決める表です。 */
@FunctionalInterface
public interface FieldTexts {

  /** 誤りの理由の文章です。 */
  String messageOf(FieldError error);
}
