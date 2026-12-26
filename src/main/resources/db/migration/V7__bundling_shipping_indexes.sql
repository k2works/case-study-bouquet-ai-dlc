-- Unit 7（結束と出荷）の索引。V1 から V6 の表、列、権限は変えない（NFR14.10）。
-- 表を作らず、列を足さない。結束と出荷は、受注の状態と在庫の増減の既存の列だけを使う。

-- 出荷できずの月ごとの数えと一覧（NFR2.24）。出荷できずにした日の順に引く。
CREATE INDEX shop_order_could_not_ship_idx
  ON shop_order (could_not_ship_on, order_number) WHERE status = 'could-not-ship';

-- 受注 1 件の結束の行の読み取りと、結束の整合の確認（NFR2.25）。受注番号のある増減だけを引く。
CREATE INDEX stock_change_order_idx
  ON stock_change (order_number) WHERE order_number IS NOT NULL;
