-- 在庫予定と廃棄（Unit ③）。送信の印の列と、読みの索引だけを足す。表は足さない。
-- 番号 1 と 2 の列は変えず、1 つ前の版の仕組みが、この形でも動くようにする（NFR14.6）。
-- 戻したときは、列と索引を残したまま、1 つ前の版が動く。列は空でもよく、1 つ前の版は印を見ない。

-- 送信ごとの 1 回限りの番号（NFR7.8）。空は NULL とし、空の文字列は置かせない。
-- 増減の記録は足すだけで消さないため、印もそのまま残る（帳簿の跡）。
ALTER TABLE stock_change ADD COLUMN submission_key text CHECK (submission_key <> '');

-- 空でない印だけを一意にする。同時に届いた 2 回目を、取引ごと断る。
CREATE UNIQUE INDEX stock_change_submission_key_idx
  ON stock_change (submission_key) WHERE submission_key IS NOT NULL;

-- 残りがある入荷分を、単品と入荷日で引く（NFR1.10、NFR2.8）。
CREATE INDEX stock_lot_arrival_remaining_idx
  ON stock_lot (item_code, arrival_date) WHERE remaining_quantity > 0;

-- 期限が来た入荷分を、期限の順に引く（S3-2、S2。NFR1.12）。
CREATE INDEX stock_lot_expiry_idx ON stock_lot (expiry_date) WHERE remaining_quantity > 0;

-- 廃棄率の入荷本数を、残りのない入荷分も含めて、入荷日の期間で引く（NFR1.13）。
CREATE INDEX stock_lot_arrival_idx ON stock_lot (arrival_date);

-- 廃棄率の廃棄本数を、業務の日付の期間で引く（NFR1.13、NFR2.8）。
CREATE INDEX stock_change_date_idx ON stock_change (business_date);
CREATE INDEX stock_change_kind_date_idx ON stock_change (kind, business_date);
