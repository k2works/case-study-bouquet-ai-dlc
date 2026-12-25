-- Unit 6（届け日の変更と取り消し）の表。V1 から V5 の表と列は変えない（NFR14.9）。
-- 届け日を変えた履歴。追加だけで、氏名や届け先などの個人情報を持たない。
-- 担当者の ID には外部キーを付けない（担当者を停止した後も、履歴を残すため）。

CREATE TABLE order_delivery_change (
  order_number           text COLLATE "C" NOT NULL REFERENCES shop_order,
  change_no              integer     NOT NULL CHECK (change_no >= 1),
  previous_delivery_date date        NOT NULL,
  new_delivery_date      date        NOT NULL,
  staff_id               text COLLATE "C" NOT NULL CHECK (staff_id ~ '^[a-z0-9-]{1,20}$'),
  changed_at             timestamptz NOT NULL,
  PRIMARY KEY (order_number, change_no),
  CHECK (new_delivery_date <> previous_delivery_date)
);

-- 追加と読み取りだけ。更新と削除の権限を渡さない（履歴を後から書き換えない）。
GRANT SELECT, INSERT ON order_delivery_change TO bouquet_app;
