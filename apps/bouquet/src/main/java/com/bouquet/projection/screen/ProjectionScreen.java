package com.bouquet.projection.screen;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;

/** 在庫推移の画面用の入口です。仕入スタッフと受注スタッフが使えます（BR29.1）。 */
public interface ProjectionScreen {

  /**
   * 在庫推移を開きます。何も保存しません（BR29.2）。
   *
   * @param itemId 送られた文字のままの番号。なければ null か空で、単品の一覧の先頭を選ぶ（BR29.3）。ない番号も形の違う番号も、NOT_FOUND で断る
   */
  Result<ProjectionPage> open(SessionToken token, String itemId);
}
