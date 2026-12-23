-- 発注と入荷（Unit ④）。発注の表と、発注番号の数え場所の 2 つだけを足す。
-- 番号 1 から 3 の列と表は変えず、1 つ前の版の仕組みが、この形でも動くようにする（NFR14.7）。
-- 戻したときは、2 つの表を残したまま、1 つ前の版が動く。1 つ前の版は、この 2 つの表を使わない。
-- 制約は形だけを持つ。数の上限（100000 本、今日 + 90 日、発注番号の 999999）は仮の値で、Java の確かめだけが持つ（NFR3.17）。
-- 発注番号の桁（6 桁）だけは、番号の並び（桁をそろえた文字の順）の前提なので、形の制約に入れる。

-- 発注（purchasing）。列の意味は entities.md の PurchaseOrder による。
-- 仕入先の名前と連絡先、購入単位数は、記録したときの控えで、基本情報が変わっても変えない（BR21.5）。

CREATE TABLE purchase_order (
  purchase_number        text COLLATE "C" PRIMARY KEY CHECK (purchase_number ~ '^P[0-9]{6}$'),
  item_code              text COLLATE "C" NOT NULL REFERENCES item,
  supplier_id            text        NOT NULL REFERENCES supplier,
  supplier_name          text        NOT NULL,
  supplier_contact       text        NOT NULL,
  purchase_unit          integer     NOT NULL CHECK (purchase_unit >= 1),
  required_quantity      integer     NOT NULL CHECK (required_quantity >= 1),
  ordered_quantity       integer     NOT NULL CHECK (ordered_quantity >= 1),
  ordered_date           date        NOT NULL,
  expected_arrival_date  date        NOT NULL,
  status                 text        NOT NULL CHECK (status IN ('pending', 'received', 'cancelled')),
  received_date          date,
  received_quantity      integer     CHECK (received_quantity >= 1),
  lot_id                 text        REFERENCES stock_lot,
  submission_key         text        CHECK (submission_key <> '' AND char_length(submission_key) <= 100),
  receive_submission_key text        CHECK (receive_submission_key <> '' AND char_length(receive_submission_key) <= 100),
  version                integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  created_by             text        NOT NULL,
  updated_by             text        NOT NULL,
  updated_at             timestamptz NOT NULL,
  CHECK (ordered_quantity % purchase_unit = 0),
  CHECK (ordered_quantity >= required_quantity),
  CHECK (received_date IS NULL OR received_date >= ordered_date),
  -- received のときは、入荷した日、本数、入荷分の番号の 3 つがすべて入り、それ以外では 3 つとも空（NFR3.18）。
  CHECK (
    (status = 'received'
       AND received_date IS NOT NULL AND received_quantity IS NOT NULL AND lot_id IS NOT NULL)
    OR
    (status <> 'received'
       AND received_date IS NULL AND received_quantity IS NULL AND lot_id IS NULL))
);

-- 状態で絞った一覧を、発注番号の新しい順に 50 件ずつ引く（NFR1.16、NFR2.11）。
CREATE INDEX purchase_order_status_number_idx ON purchase_order (status, purchase_number DESC);

-- 今日の作業の未入荷と、今日の入荷予定の件数を、入荷予定日の順に引く（NFR1.21）。
CREATE INDEX purchase_order_status_arrival_idx
  ON purchase_order (status, expected_arrival_date, purchase_number);

-- 同じ単品の入荷待ちと未入荷の発注を引く（BR21.8）。
CREATE INDEX purchase_order_item_status_idx ON purchase_order (item_code, status);

-- 送信ごとの 1 回限りの番号（NFR7.11）。空は NULL とし、空でないものだけを一意にする。
CREATE UNIQUE INDEX purchase_order_submission_key_idx
  ON purchase_order (submission_key) WHERE submission_key IS NOT NULL;
CREATE UNIQUE INDEX purchase_order_receive_submission_key_idx
  ON purchase_order (receive_submission_key) WHERE receive_submission_key IS NOT NULL;

-- 発注番号の数え場所。1 行だけで、取り消した番号も再び使わない（BR21.6、NFR7.13）。
-- 最初の値は、残っている入荷予定と入荷分の、「P」と 6 桁の形の番号の最大の数（なければ 0）。
-- 数への変換は、形で絞った後に行う。形に合わない番号があっても、変換は失敗しない。
CREATE TABLE purchase_number_counter (
  id          integer PRIMARY KEY CHECK (id = 1),
  last_number integer NOT NULL CHECK (last_number >= 0)
);

INSERT INTO purchase_number_counter (id, last_number)
SELECT 1, coalesce(max(numbers.n), 0)
FROM (
  SELECT CASE WHEN purchase_number ~ '^P[0-9]{6}$'
              THEN CAST(substr(purchase_number, 2) AS integer) END AS n
    FROM planned_arrival
  UNION ALL
  SELECT CASE WHEN purchase_number ~ '^P[0-9]{6}$'
              THEN CAST(substr(purchase_number, 2) AS integer) END AS n
    FROM stock_lot
) AS numbers;

-- 発注は消さない。数え場所は、番号を取る更新だけを許す（NFR14.7）。
GRANT SELECT, INSERT, UPDATE ON purchase_order TO bouquet_app;
GRANT SELECT, UPDATE ON purchase_number_counter TO bouquet_app;
