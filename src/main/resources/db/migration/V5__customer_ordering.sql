-- Unit 5（受注）の表。V1 から V4 の表と列は変えない（NFR14.8）。
-- 制約は、形、長さ、組の整合だけを持つ。数の上限（注文番号の最大、届け日の範囲、下書きの 24 時間）は仮の値なので、Java の定数だけが持つ。

-- 得意先（accounts）。個人情報を消した後は、氏名、メールアドレス、パスワードの情報が NULL になる。
CREATE TABLE customer (
  customer_id          text COLLATE "C" PRIMARY KEY CHECK (customer_id ~ '^[0-9a-f]{32}$'),
  name                 text CHECK (char_length(name) BETWEEN 1 AND 50),
  email                text COLLATE "C" CHECK (char_length(email) BETWEEN 3 AND 254),
  password_proof       text,
  is_temporary         boolean     NOT NULL DEFAULT false,
  temporary_expires_at timestamptz,
  is_active            boolean     NOT NULL DEFAULT true,
  anonymized_at        timestamptz,
  version              integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  created_at           timestamptz NOT NULL,
  CHECK (is_temporary = (temporary_expires_at IS NOT NULL)),
  CHECK (
    (anonymized_at IS NULL AND name IS NOT NULL AND email IS NOT NULL AND password_proof IS NOT NULL)
    OR
    (anonymized_at IS NOT NULL AND name IS NULL AND email IS NULL AND password_proof IS NULL
       AND NOT is_active AND NOT is_temporary))
);
-- 使える（個人情報を消していない）得意先どうしで、メールアドレスは重ならない。小文字にそろえて持つ。
CREATE UNIQUE INDEX customer_email_idx ON customer (email) WHERE anonymized_at IS NULL;

-- ログインの状態。値そのものは置かず SHA-256 だけを置く（社内の login_session とは別の表）。
CREATE TABLE customer_session (
  session_hash text PRIMARY KEY CHECK (session_hash ~ '^[0-9a-f]{64}$'),
  customer_id  text COLLATE "C" NOT NULL REFERENCES customer,
  started_at   timestamptz NOT NULL,
  last_used_at timestamptz NOT NULL,
  CHECK (last_used_at >= started_at)
);
CREATE INDEX customer_session_customer_idx ON customer_session (customer_id);
CREATE INDEX customer_session_last_used_idx ON customer_session (last_used_at);

-- ログインの試行。メールアドレスの要約（SHA-256 の 16 進数）ごと。登録のないものも同じに数える。
CREATE TABLE customer_login_attempt (
  email_digest text PRIMARY KEY CHECK (email_digest ~ '^[0-9a-f]{64}$'),
  attempts     integer     NOT NULL CHECK (attempts >= 0),
  locked_until timestamptz,
  updated_at   timestamptz NOT NULL
);
CREATE INDEX customer_login_attempt_updated_idx ON customer_login_attempt (updated_at);

-- 注文番号の連番。取引に縛られず、押さえを持たない。
CREATE SEQUENCE order_number_seq AS bigint MINVALUE 1 MAXVALUE 999999 START 1 NO CYCLE;

-- 受注。個人情報の 5 つ（recipient_*、sender_name、message）は、個人情報を消した後に NULL になる。
CREATE TABLE shop_order (
  order_number      text COLLATE "C" PRIMARY KEY CHECK (order_number ~ '^O[0-9]{6}$'),
  customer_id       text COLLATE "C" NOT NULL REFERENCES customer,
  submission_key    text        NOT NULL CHECK (submission_key <> '' AND char_length(submission_key) <= 100),
  product_code      text COLLATE "C" NOT NULL REFERENCES product,
  product_name      text        NOT NULL,
  price             integer     NOT NULL CHECK (price >= 0),
  delivery_date     date        NOT NULL,
  ship_date         date        NOT NULL,
  recipient_name    text CHECK (char_length(recipient_name) BETWEEN 1 AND 50),
  recipient_address text CHECK (char_length(recipient_address) BETWEEN 1 AND 100),
  recipient_phone   text CHECK (recipient_phone ~ '^[0-9]{10,11}$'),
  sender_name       text CHECK (char_length(sender_name) BETWEEN 1 AND 50),
  message           text CHECK (char_length(message) <= 100),
  status            text        NOT NULL DEFAULT 'accepted'
                      CHECK (status IN ('accepted', 'bundled', 'shipped', 'could-not-ship', 'cancelled')),
  ordered_at        timestamptz NOT NULL,
  shipped_on        date,
  could_not_ship_on date,
  anonymized_at     timestamptz,
  version           integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  CHECK (ship_date = delivery_date - 1),
  CHECK ((status = 'shipped') = (shipped_on IS NOT NULL)),
  CHECK ((status = 'could-not-ship') = (could_not_ship_on IS NOT NULL)),
  CHECK (
    (anonymized_at IS NULL AND recipient_name IS NOT NULL AND recipient_address IS NOT NULL
       AND recipient_phone IS NOT NULL AND sender_name IS NOT NULL)
    OR
    (anonymized_at IS NOT NULL AND recipient_name IS NULL AND recipient_address IS NULL
       AND recipient_phone IS NULL AND sender_name IS NULL AND message IS NULL))
);
CREATE UNIQUE INDEX shop_order_submission_key_idx ON shop_order (submission_key);
CREATE INDEX shop_order_customer_idx   ON shop_order (customer_id, order_number DESC);
CREATE INDEX shop_order_status_delivery_idx ON shop_order (status, delivery_date);
CREATE INDEX shop_order_status_ship_idx     ON shop_order (status, ship_date);
-- 商品の削除、停止のたびの外部キーの確かめが、全件の読み取りにならないように（V1 の product_recipe_line_item_idx と同じ理由）。
CREATE INDEX shop_order_product_idx         ON shop_order (product_code);

CREATE TABLE shop_order_material (
  order_number text COLLATE "C" NOT NULL REFERENCES shop_order,
  item_code    text COLLATE "C" NOT NULL REFERENCES item,
  quantity     integer          NOT NULL CHECK (quantity >= 1),
  PRIMARY KEY (order_number, item_code)
);
-- 単品の削除のたびの外部キーの確かめのため。
CREATE INDEX shop_order_material_item_idx ON shop_order_material (item_code);

-- 入力の途中。商品への外部キーは持たない（U2 が使われていない商品を消せるように。読むとき、ない商品は未選択として扱う）。
CREATE TABLE order_draft (
  customer_id       text COLLATE "C" PRIMARY KEY REFERENCES customer,
  product_code      text COLLATE "C",
  delivery_date     date,
  recipient_name    text CHECK (char_length(recipient_name) <= 50),
  recipient_address text CHECK (char_length(recipient_address) <= 100),
  recipient_phone   text CHECK (char_length(recipient_phone) <= 20),
  sender_name       text CHECK (char_length(sender_name) <= 50),
  message           text CHECK (char_length(message) <= 100),
  updated_at        timestamptz NOT NULL
);
CREATE INDEX order_draft_updated_idx ON order_draft (updated_at);

GRANT SELECT, INSERT, UPDATE ON customer, shop_order TO bouquet_app;
GRANT SELECT, INSERT ON shop_order_material TO bouquet_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON customer_session, customer_login_attempt, order_draft TO bouquet_app;
GRANT USAGE, SELECT, UPDATE ON SEQUENCE order_number_seq TO bouquet_app;

-- 最後の文。使用予定に残っている O と 6 桁の番号の最大まで、連番を進める（上げ直しのとき、新しい受注の使用予定と重ならないため）。
-- 形で絞った後に数へ変える。最大が 1 以上のときだけ進める（0 のとき setval は最小値 1 を下回って失敗するため）。
SELECT setval('order_number_seq', m, true)
  FROM (SELECT max(CASE WHEN order_number ~ '^O[0-9]{6}$' THEN CAST(substr(order_number, 2) AS integer) END) AS m
          FROM planned_use) AS latest
 WHERE m >= 1;
