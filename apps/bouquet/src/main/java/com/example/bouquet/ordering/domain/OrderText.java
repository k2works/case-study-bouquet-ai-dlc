package com.example.bouquet.ordering.domain;

import java.util.regex.Pattern;

/** 注文の文字の、共通の整え方。 */
final class OrderText {

  /** 前後の、Unicode の White_Space の文字の並び（BR23.6）。U+FEFF と U+200B は含まない。 */
  private static final Pattern EDGE_SPACES =
      Pattern.compile("^\\p{IsWhite_Space}+|\\p{IsWhite_Space}+$");

  private OrderText() {}

  /** 前後の White_Space の文字を除き、改行を 1 つの形にそろえる。改行の形は、同じ内容でも送り方によって変わる。届かなかった値は空の文字にする。 */
  static String normalize(String text) {
    if (text == null) {
      return "";
    }
    return EDGE_SPACES.matcher(text).replaceAll("").replace("\r\n", "\n").replace('\r', '\n');
  }
}
