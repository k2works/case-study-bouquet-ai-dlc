package com.example.bouquet.productcatalog.application;

import java.util.List;
import java.util.Objects;

/**
 * 花束の登録と変更の申し込み（CT3）。届いた文字のまま渡す。
 *
 * @param name 花束名
 * @param price 税込みの価格
 * @param recipe 構成の行
 * @param listed 商品一覧に出すか
 * @param photo 写真の扱い（U3）
 * @param submissionKey 送り直しの印。なければ空の文字（U3。RD27）
 */
public record BouquetInput(
    String name,
    String price,
    List<Line> recipe,
    boolean listed,
    PhotoInput photo,
    String submissionKey) {

  /**
   * 構成の行の入力。
   *
   * @param materialId 選んだ花材の番号
   * @param quantity 本数
   */
  public record Line(String materialId, String quantity) {}

  /** 並びを写し、写真の扱いと印を空にしない。 */
  public BouquetInput {
    recipe = List.copyOf(recipe);
    photo = Objects.requireNonNullElseGet(photo, PhotoInput::keep);
    submissionKey = Objects.requireNonNullElse(submissionKey, "").strip();
  }

  /** 写真を変えず、送り直しの印のない申し込み。 */
  public BouquetInput(String name, String price, List<Line> recipe, boolean listed) {
    this(name, price, recipe, listed, PhotoInput.keep(), "");
  }
}
