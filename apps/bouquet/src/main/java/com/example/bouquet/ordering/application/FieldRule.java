package com.example.bouquet.ordering.application;

import java.util.OptionalInt;

/**
 * 1 つの欄の、入力の決まり（CT4 の FieldRule）。画面での確かめに使う写しで、正本は Ordering の確かめ（BR28.1）。
 *
 * @param field 欄の名前。CT4 の欄の順に並べる
 * @param required 必ず入れる欄か
 * @param maxLength 見た目の文字数の上限。上限がなければ空
 * @param maxCodePoints 符号の数の上限。上限がなければ空
 * @param format 形の名前。none、phone、email のどれか。正規表現は渡さない
 * @param multiline 改行（LF）を受け付けるか
 */
public record FieldRule(
    String field,
    boolean required,
    OptionalInt maxLength,
    OptionalInt maxCodePoints,
    String format,
    boolean multiline) {}
