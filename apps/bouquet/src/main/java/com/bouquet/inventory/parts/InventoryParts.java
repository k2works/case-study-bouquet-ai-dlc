package com.bouquet.inventory.parts;

import java.time.LocalDate;

/** 数えた在庫と入荷予定を読む入口です（契約 C6）。在庫の推移を求める部品だけが使います。画面からは呼べません。 */
public interface InventoryParts {

  /**
   * 単品の、数えた在庫と入荷予定を、同じ時点の内容で読みます。
   *
   * <p>一度も数えていない単品は、数えた日がなく、在庫も入荷予定も空です。ない単品も同じです。数えた日より前の入荷予定は返しません。数えた日と同じ日の入荷予定は返します。
   *
   * @param to 入荷予定を読む最後の日（この日を含む）
   */
  StockReading stockAndArrivals(long itemId, LocalDate to);
}
