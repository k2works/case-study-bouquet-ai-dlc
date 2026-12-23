package com.bouquet.inventory.screen;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.time.LocalDate;
import java.util.List;

/** 在庫と入荷予定の画面用の入口です。仕入スタッフだけが使えます（BR27.1）。 */
public interface InventoryScreen {

  /** 数えた単品と、その数えた日を、1 回で読みます。数えていない単品は含みません（BR24.5）。 */
  Result<List<StockCount>> counts(SessionToken token);

  /**
   * 選んだ単品の在庫と入荷予定を読みます。
   *
   * @param itemId 送られた文字のままの番号。ない番号も形の違う番号も、NOT_FOUND で断る（BR27.2）
   */
  Result<StockForm> stockForm(SessionToken token, String itemId);

  /**
   * 在庫と入荷予定を、1 つの単品ごとにまとめて保存します。
   *
   * <p>確かめる順番は、操作者、単品、版、入力、書き込みです（BR26.4）。版が違えば ALREADY_UPDATED で、入力の誤りは INVALID_INPUT
   * で断ります。何も保存しません。
   *
   * @return 保存した後の内容
   */
  Result<StockForm> save(SessionToken token, String itemId, StockInput input);

  /** 入荷日から、使える最後の日を求めます。画面で入荷日を入れたその場に出すためです（BR24.6）。 */
  Result<LocalDate> usableUntil(SessionToken token, String itemId, String arrivedOn);
}
