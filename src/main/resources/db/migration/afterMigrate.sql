-- 表の変更が終わるたびに動く。仕組みが起動のときに、表の版を確かめられるようにする。
GRANT SELECT ON flyway_schema_history TO bouquet_app;
