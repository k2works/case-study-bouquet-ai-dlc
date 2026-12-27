-- Unit 8（個人情報の保護と控え）。V1 から V7 の表と列は変えない（NFR14.11）。
-- 何度行っても同じ結果になる形で書く。U8 より前の控えを pg_restore --clean で戻すと、ここで作る物は残ったまま
-- flyway_schema_history だけが 7 に戻り、この変更がもう一度動く。素の CREATE は、そこで失敗する。

-- 仕組み全体の状態（1 行）。休止中かと理由。
CREATE TABLE IF NOT EXISTS service_state (
  service_state_id text PRIMARY KEY CHECK (service_state_id = 'service'),
  is_suspended     boolean     NOT NULL DEFAULT false,
  reason           text CHECK (reason IN ('restore-redo')),
  changed_at       timestamptz NOT NULL DEFAULT now(),
  CHECK (is_suspended = (reason IS NOT NULL))
);
-- 休止の行が残っていても書き換えない。
INSERT INTO service_state (service_state_id) VALUES ('service')
  ON CONFLICT (service_state_id) DO NOTHING;
GRANT SELECT, UPDATE ON service_state TO bouquet_app;

-- 操作の記録は、個人情報の列だけを更新できる（追記だけを保つ。BR7.2）。
GRANT UPDATE (personal_content, anonymized_at) ON operation_entry TO bouquet_app;

-- 期限の消去と、得意先ごとの消去の選び出しに使う部分索引。消していない受注だけを持つ（NFR1.50）。
CREATE INDEX IF NOT EXISTS shop_order_unerased_shipped_idx
  ON shop_order (shipped_on, order_number)
  WHERE anonymized_at IS NULL AND status = 'shipped';
CREATE INDEX IF NOT EXISTS shop_order_unerased_other_idx
  ON shop_order (delivery_date, order_number)
  WHERE anonymized_at IS NULL AND status <> 'shipped';
CREATE INDEX IF NOT EXISTS operation_entry_personal_order_idx
  ON operation_entry (order_number)
  WHERE personal_content IS NOT NULL AND order_number IS NOT NULL;
CREATE INDEX IF NOT EXISTS operation_entry_personal_customer_idx
  ON operation_entry (customer_id)
  WHERE personal_content IS NOT NULL AND customer_id IS NOT NULL;

-- 控えを読むだけの使い手。パスワードはここに書かない。afterMigrate.sql が、移行のたびに置き換える。
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'bouquet_backup') THEN
    CREATE ROLE bouquet_backup LOGIN CONNECTION LIMIT 3
      NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;
  END IF;
  GRANT pg_read_all_data TO bouquet_backup;
  EXECUTE format('GRANT CONNECT ON DATABASE %I TO bouquet_backup', current_database());
  -- 時点の印を持つ取引が、15 分を超えて残らないようにする安全の策。
  ALTER ROLE bouquet_backup SET idle_in_transaction_session_timeout = '900s';
END
$$;
