-- 表の変更が終わるたびに動く。仕組みが起動のときに、表の版を確かめられるようにする。
GRANT SELECT ON flyway_schema_history TO bouquet_app;

-- 控えを読む使い手のパスワードを、移行のたびに置き換える（NFR3.51）。値は環境の DB_BACKUP_PASSWORD。
-- 使い手は V8 が作る。V8 より前の版へ上げるときは、まだないので何もしない。形は Java と、ここの両方で確かめる。
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'bouquet_backup') THEN
    IF '${backupPassword}' !~ '^[0-9a-f]{48}$' THEN
      RAISE EXCEPTION 'DB_BACKUP_PASSWORD の形が正しくありません。';
    END IF;
    EXECUTE format('ALTER ROLE bouquet_backup PASSWORD %L', '${backupPassword}');
  END IF;
END
$$;
