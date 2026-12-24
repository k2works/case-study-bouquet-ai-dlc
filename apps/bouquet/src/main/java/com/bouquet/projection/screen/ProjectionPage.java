package com.bouquet.projection.screen;

import java.util.List;

/**
 * S-07 に出す内容です。個人情報の項目は持ちません（NFR6.17）。
 *
 * @param items 単品の選択欄の行。選んだ行に印が付く
 * @param state 表示の状態
 * @param view 選んだ単品の在庫推移。単品がないときは null
 * @param canEnterStock 在庫の入力（S-06）へのボタンを出すとき true。仕入スタッフだけ
 */
public record ProjectionPage(
    List<ItemChoice> items, PageState state, ProjectionView view, boolean canEnterStock) {

  public ProjectionPage {
    items = List.copyOf(items);
  }

  /** 表示の状態です（NFR8.55）。 */
  public enum PageState {
    /** 表を出す。 */
    NORMAL,
    /** 一度も数えていない。表を出さず、案内を出す。 */
    NOT_COUNTED,
    /** 単品がない。 */
    NO_ITEMS
  }
}
