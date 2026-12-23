-- 写真の情報、店の連絡先、担当者を変えた人と時刻、操作の記録の索引、削除の権限。
-- 列の意味は、U2 の entities.md の ProductPhoto、ShopContact、StaffMember による。
-- 番号 1 の列は変えず、1 つ前の版の仕組みが、この形でも動くようにする（NFR14.4）。

-- 写真の情報（catalog）。中身は、業務データとは別の場所に置く（ADR-004）。

CREATE TABLE product_photo (
  photo_id    text PRIMARY KEY CHECK (photo_id ~ '^[0-9a-f]{32}$'),
  format      text        NOT NULL CHECK (format IN ('jpeg', 'png')),
  stored_at   timestamptz NOT NULL,
  detached_at timestamptz
);

-- 外れた写真だけを、外れた順に引く（BR9.5）。
CREATE INDEX product_photo_detached_idx ON product_photo (detached_at) WHERE detached_at IS NOT NULL;

-- 付けられるのは情報のある写真だけで、1 枚が付く商品は、多くても 1 つとする。
ALTER TABLE product ADD CONSTRAINT product_photo_fkey FOREIGN KEY (photo) REFERENCES product_photo;
ALTER TABLE product ADD CONSTRAINT product_photo_key UNIQUE (photo);

GRANT SELECT, INSERT, UPDATE, DELETE ON product_photo TO bouquet_app;

-- 店の連絡先（catalog）。決まった値の鍵で、1 行だけにする（BR10.2）。

CREATE TABLE shop_contact (
  contact_key     text PRIMARY KEY CHECK (contact_key = 'shop'),
  phone_number    text        NOT NULL CHECK (phone_number ~ '^[0-9]+(-[0-9]+)*$'),
  reception_hours text        NOT NULL CHECK (char_length(reception_hours) BETWEEN 1 AND 50),
  version         integer     NOT NULL DEFAULT 1 CHECK (version >= 1),
  updated_by      text        NOT NULL,
  updated_at      timestamptz NOT NULL
);

GRANT SELECT, INSERT, UPDATE ON shop_contact TO bouquet_app;

-- 使われていないものを消す（BR8.7）。使われたかは、仕組みが行を押さえてから確かめる。

GRANT DELETE ON supplier, item, product TO bouquet_app;

-- 最後に変えた担当者と時刻（accounts）。この PC の命令で変えたときは、担当者を空とする。

ALTER TABLE staff_member ADD COLUMN updated_by text;
ALTER TABLE staff_member ADD COLUMN updated_at timestamptz;

-- 操作の記録を、新しい順に探す（operationlog、NFR1.8）。権限は、足すことと見ることのまま変えない。

CREATE INDEX operation_entry_time_idx ON operation_entry (occurred_at, entry_id);
CREATE INDEX operation_entry_staff_idx ON operation_entry (staff_id, occurred_at, entry_id);
CREATE INDEX operation_entry_kind_idx ON operation_entry (operation_kind, occurred_at, entry_id);
