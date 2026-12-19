-- 基本情報（catalog）の表。列の意味は entities.md の Supplier、Item、Product による。
--
-- この先の変更の決まり:
--   確定したファイルは書き換えず、次の番号のファイルを足す。
--   1 つ前の版の仕組みが、新しい表でも動く形だけにする（足すのが先、消すのは次の版）。
--   表を作るときは、同じファイルで bouquet_app の権限を書く。
--
-- コードの並びは、仕組みの中の並び（文字の番号の順）と同じにする。行を押さえる順をそろえるためである。

CREATE TABLE supplier (
  supplier_id text PRIMARY KEY,
  name        text        NOT NULL CHECK (char_length(name) BETWEEN 1 AND 50),
  contact     text        NOT NULL CHECK (char_length(contact) BETWEEN 1 AND 100),
  is_active   boolean     NOT NULL DEFAULT true,
  is_used     boolean     NOT NULL DEFAULT false,
  version     integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  updated_by  text        NOT NULL,
  updated_at  timestamptz NOT NULL
);

-- 一覧は名称の順、同じ名称なら番号（作った時刻の順）とする。
CREATE INDEX supplier_name_idx ON supplier (name COLLATE "ja-x-icu", supplier_id COLLATE "C");

CREATE TABLE item (
  item_code       text COLLATE "C" PRIMARY KEY CHECK (item_code ~ '^[A-Z0-9-]{1,20}$'),
  name            text        NOT NULL CHECK (char_length(name) BETWEEN 1 AND 50),
  supplier_id     text        NOT NULL REFERENCES supplier,
  shelf_life_days integer     NOT NULL CHECK (shelf_life_days BETWEEN 0 AND 365),
  lead_time_days  integer     NOT NULL CHECK (lead_time_days BETWEEN 0 AND 365),
  purchase_unit   integer     NOT NULL CHECK (purchase_unit BETWEEN 1 AND 10000),
  is_active       boolean     NOT NULL DEFAULT true,
  is_used         boolean     NOT NULL DEFAULT false,
  version         integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  updated_by      text        NOT NULL,
  updated_at      timestamptz NOT NULL
);

CREATE INDEX item_supplier_idx ON item (supplier_id);

CREATE TABLE product (
  product_code        text COLLATE "C" PRIMARY KEY CHECK (product_code ~ '^[A-Z0-9-]{1,20}$'),
  name                text        NOT NULL CHECK (char_length(name) BETWEEN 1 AND 50),
  description         text        NOT NULL CHECK (char_length(description) <= 500),
  price_including_tax integer     NOT NULL CHECK (price_including_tax BETWEEN 0 AND 1000000),
  photo               text,
  photo_description   text,
  is_active           boolean     NOT NULL DEFAULT true,
  is_used             boolean     NOT NULL DEFAULT false,
  version             integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  updated_by          text        NOT NULL,
  updated_at          timestamptz NOT NULL
);

CREATE TABLE product_recipe_line (
  product_code text COLLATE "C" NOT NULL REFERENCES product,
  line_no      integer          NOT NULL CHECK (line_no >= 1),
  item_code    text COLLATE "C" NOT NULL REFERENCES item,
  quantity     integer          NOT NULL CHECK (quantity BETWEEN 1 AND 999),
  PRIMARY KEY (product_code, line_no),
  UNIQUE (product_code, item_code)
);

CREATE INDEX product_recipe_line_item_idx ON product_recipe_line (item_code);

GRANT SELECT, INSERT, UPDATE ON supplier, item, product TO bouquet_app;
GRANT SELECT, INSERT, DELETE ON product_recipe_line TO bouquet_app;

-- 利用者（accounts）の表。StaffMember と LoginSession による。

CREATE TABLE staff_member (
  staff_id             text COLLATE "C" PRIMARY KEY CHECK (staff_id ~ '^[a-z0-9-]{1,20}$'),
  name                 text    NOT NULL CHECK (char_length(name) BETWEEN 1 AND 50),
  is_admin             boolean NOT NULL DEFAULT false,
  password_proof       text    NOT NULL,
  is_temporary         boolean NOT NULL,
  temporary_expires_at timestamptz,
  failed_count         integer NOT NULL DEFAULT 0 CHECK (failed_count BETWEEN 0 AND 5),
  locked_until         timestamptz,
  is_active            boolean NOT NULL DEFAULT true,
  version              integer NOT NULL DEFAULT 1 CHECK (version >= 1),
  CHECK (is_temporary = (temporary_expires_at IS NOT NULL))
);

-- 機器に渡した値そのものは置かず、SHA-256 だけを置く（NFR5.2）。
CREATE TABLE login_session (
  session_hash text PRIMARY KEY CHECK (session_hash ~ '^[0-9a-f]{64}$'),
  account_kind text        NOT NULL CHECK (account_kind IN ('staff', 'customer')),
  account_id   text        NOT NULL,
  started_at   timestamptz NOT NULL,
  last_used_at timestamptz NOT NULL,
  CHECK (last_used_at >= started_at)
);

CREATE INDEX login_session_account_idx ON login_session (account_kind, account_id);

GRANT SELECT, INSERT, UPDATE ON staff_member TO bouquet_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON login_session TO bouquet_app;

-- 在庫計画（stockplanning）の表。StockLot、StockChange、PlannedUse、PlannedArrival による。

CREATE TABLE stock_lot (
  lot_id             text PRIMARY KEY,
  item_code          text COLLATE "C" NOT NULL REFERENCES item,
  arrival_date       date    NOT NULL,
  expiry_date        date    NOT NULL,
  received_quantity  integer NOT NULL CHECK (received_quantity >= 1),
  remaining_quantity integer NOT NULL CHECK (remaining_quantity >= 0),
  origin             text    NOT NULL CHECK (origin IN ('purchase', 'initial')),
  purchase_number    text,
  version            integer NOT NULL DEFAULT 1 CHECK (version >= 1),
  CHECK (expiry_date >= arrival_date),
  CHECK ((origin = 'purchase') = (purchase_number IS NOT NULL))
);

-- 残りがある入荷分だけを引く（NFR2.3）。
CREATE INDEX stock_lot_remaining_idx ON stock_lot (item_code, expiry_date) WHERE remaining_quantity > 0;

CREATE TABLE stock_change (
  stock_change_id text PRIMARY KEY,
  lot_id          text        NOT NULL REFERENCES stock_lot,
  kind            text        NOT NULL
    CHECK (kind IN ('received', 'initial', 'bundled', 'disposed', 'damaged', 'miscounted')),
  quantity        integer     NOT NULL CHECK (quantity <> 0),
  quantity_before integer     NOT NULL CHECK (quantity_before >= 0),
  quantity_after  integer     NOT NULL CHECK (quantity_after >= 0),
  business_date   date        NOT NULL,
  order_number    text,
  staff_id        text,
  recorded_at     timestamptz NOT NULL,
  CHECK (quantity_after = quantity_before + quantity),
  CHECK (order_number IS NULL OR kind = 'bundled')
);

CREATE INDEX stock_change_lot_idx ON stock_change (lot_id);

CREATE TABLE planned_use (
  planned_use_id text PRIMARY KEY,
  order_number   text             NOT NULL,
  item_code      text COLLATE "C" NOT NULL REFERENCES item,
  ship_date      date             NOT NULL,
  quantity       integer          NOT NULL CHECK (quantity >= 1),
  UNIQUE (order_number, item_code)
);

-- 今日以降だけを、単品と出荷日で合計する（NFR1.3、NFR2.3）。本数まで索引に含め、表を読まずに済ませる。
CREATE INDEX planned_use_item_date_idx ON planned_use (item_code, ship_date) INCLUDE (quantity);

CREATE TABLE planned_arrival (
  purchase_number       text PRIMARY KEY,
  item_code             text COLLATE "C" NOT NULL REFERENCES item,
  expected_arrival_date date             NOT NULL,
  quantity              integer          NOT NULL CHECK (quantity >= 1)
);

CREATE INDEX planned_arrival_item_date_idx ON planned_arrival (item_code, expected_arrival_date);

GRANT SELECT, INSERT, UPDATE ON stock_lot TO bouquet_app;
GRANT SELECT, INSERT ON stock_change TO bouquet_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON planned_use, planned_arrival TO bouquet_app;

-- 操作の記録（operationlog）の表。足すことと見ることだけを許す（BR7.2）。

CREATE TABLE operation_entry (
  entry_id         text COLLATE "C" PRIMARY KEY,
  occurred_at      timestamptz NOT NULL,
  actor_kind       text        NOT NULL CHECK (actor_kind IN ('staff', 'system')),
  staff_id         text,
  operation_kind   text        NOT NULL,
  target_kind      text        NOT NULL,
  target_id        text        NOT NULL,
  order_number     text,
  customer_id      text,
  content          text        NOT NULL,
  personal_content text,
  anonymized_at    timestamptz,
  CHECK (actor_kind <> 'staff' OR staff_id IS NOT NULL)
);

GRANT SELECT, INSERT ON operation_entry TO bouquet_app;

-- 動いているかの確かめ専用の 1 行（NFR10.3）。

CREATE TABLE health_probe (
  id         integer PRIMARY KEY CHECK (id = 1),
  checked_at timestamptz NOT NULL
);

INSERT INTO health_probe (id, checked_at) VALUES (1, now());

GRANT SELECT, UPDATE ON health_probe TO bouquet_app;
