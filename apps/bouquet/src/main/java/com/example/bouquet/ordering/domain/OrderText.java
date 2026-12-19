package com.example.bouquet.ordering.domain;

import com.example.bouquet.shared.InputText;

/** 注文の文字の、共通の整え方。 */
final class OrderText {

  private OrderText() {}

  /** 前後の空白を除き、改行を 1 つの形にそろえる。改行の形は、同じ内容でも送り方によって変わる。 */
  static String normalize(String text) {
    return InputText.strip(text).replace("\r\n", "\n").replace('\r', '\n');
  }
}
