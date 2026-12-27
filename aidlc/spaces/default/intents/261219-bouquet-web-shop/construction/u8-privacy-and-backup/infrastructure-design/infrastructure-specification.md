# U8 の動かす場所の仕様

もと: `nfr-design/` の 5 つの設計（`performance-design`、`security-design`、`scalability-design`、`reliability-design`、`observability-design`。各 `.md`）と `logical-components`、`functional-design/functional-spec.md`（`functional-spec`）と `rules.md`（BR45.1 から BR52.4）、`inception/domain-design/components.md`（`components`。部品の持ち主の根拠。`privacy` は新しい部品で、`accounts`（K9）、`ordering`（K8）、`operationlog`（K3、K11）は契約の入口を足すだけ）、`inception/contract-design/contract-summary.md`（`contract-summary`。K3、K8、K9、K11 の足し）、U7 の `infrastructure-design/`（仕様、見守り、自動の確認）。U1 から U7 の仕様をそのまま使い、**足すことだけ**を書く。実コードの実物（`compose.yaml`、`Dockerfile`、`bouquet`、`docker/db/01-create-app-user.sh`、`afterMigrate.sql`、`ConnectionPools`、`DatabaseConfiguration`、`HealthProbe`、`build.gradle.kts`、`docker/test/bouquet-test.sh`、`.github/workflows/verify.yml`、`.gitignore`、`.dockerignore`、`.env.example`、各 `*MigrationTest`、`Fixtures`）を読んで確かめた前提を、「実物の確かめ」の節に残す。

表記について: U1 から U7 の NFR と BR を引くときは、「NFR 7.36」「NFR 14.10」のように空白を入れる（U8 自身の ID（BR45.1 から BR52.4、NFR1.47 から NFR15.10）と区別し、センサーが上流の引用を孤立 ID と判定しないため。U7 と同じ形式）。測っていない数は「未測定」と書く。確かめるのは、Code Generation の最初の測定と Build and Test。

U8 は、これまでの Unit と違い、**新しい入れ物も、新しい口も足さずに、手で行う命令の入れ物の役目を 3 つ足し、仕組みの入れ物に道具（`pg_dump`、`pg_restore`）を入れ、PC のディレクトリを 1 つ足す**。表は 1 つ（`service_state`）、使い手は 1 つ（`bouquet_backup`）、索引は 4 つ。

## U7 までの前例から確かめたこと

| 前例で出たこと | U8 での扱い |
|---|---|
| 新しい表の変更は番号を 1 つ使い、`./bouquet upgrade` が写しを取ってから上げる（U1 から U7） | U8 は番号 8。**写しの取り方を替える**: 今のシェルの `back_up`（`compose exec db pg_dump`）をやめ、仕組みと同じ入れ物の中の命令（`backup --kind upgrade`。表の持ち主の使い手）にする（下の「人が使う命令」）。`KEPT_BACKUPS=5` は廃止し、30 日の決めを当てはめる（BR49.2） |
| `HealthProbe` の拡張は 1 つの文に収める（U5 の `shop_order`、U6 の `order_delivery_change`）。U7 は表を足さないので変えなかった | U8 は表を足す（`service_state`）ので、U5、U6 と同じく読み取りの一覧に足す（NFR10.41。`reliability-design` の 10.1）。文の時間切れ 1 秒は変えない。**足す理由は、U7 と逆に、表を足すから** |
| 戻し方は 2 つ（通常の戻し、完全に戻す）。U7 は索引だけなので、失うものがなかった | U8 も同じ 2 つ。ただし U8 は**個人情報を消した結果が戻らない**ので、通常の戻しの前に `rollback-check`（印と止まった求めの確かめ。NFR14.12）を足す。完全に戻すときは、表 `service_state` と使い手 `bouquet_backup` も落とす |
| 版を 3 つ作る（`unit6base`、`unit7`、`unit7again`。`KEPT_VERSIONS=3` に収まる） | `unit7base`、`unit8`、`unit8again` |
| クラス単位の行の割合の規則（合算で穴が隠れる指摘） | U8 の計算のクラス 11 に足す（`cicd-pipeline.md`）。新しいパッケージ `bouquet.privacy.calculation` は、パッケージの規則と対象の確認も足す |
| 接続の最悪の数え方（U5 の 17 本。U7 のレビュー R-08 で、結束の事前の読み取りが門の外で接続を使うと指摘） | U8 の予算の表で、事前の読み取りの行を足して数え直す（下の「同時の門と接続」） |
| 測っていない値は並べる | 「未測定の値」に並べる |

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| compute model | 入れ物は U1 から U7 の 2 つ（`app`、`db`）と、表の持ち主の役目 `migrate` のまま。**足すのは、手で行う命令の役目 3 つ（`ops`、`restore`、`redo`。`profiles: [ops]`。`up` では起動せず、`compose run` で 1 回だけ動く）**。仕組みの入れ物（`app`）の中で、1 日 1 回の処理が、別のスレッド（`daily`）で動く | 控えの作成、戻す手順、状態の確かめは、画面を開かない命令として動かす（NFR3.46）。役目ごとに使う使い手と書ける場所を最小にする（NFR3.52。`traceability.json` の deviations の `NFR3.52`）。常に動く入れ物は増やさない |
| networking topology | U1 のまま。`127.0.0.1:${APP_PORT}` の 1 つの口だけ。`db` は公開しない。新しい役目の入れ物は、同じ内側のネットワークで `db` へつなぐ。**新しい口、外へのつなぎを足さない**。例外は、入れ物を**作るとき**（`setup`、`upgrade`）だけ、PGDG（`apt.postgresql.org`）へ道具を取りに行くこと（NFR6.8。下の「入れ物の道具」） | 作った後の実行時は、インターネットなしで動く。確かめは、外向きの通信を止めた状態で、控え、戻す、1 日 1 回の処理が動くこと（`cicd-pipeline.md`） |
| storage | 足すのは **PC のディレクトリ 1 つ（`ledger/`）**。`backups/` は今あるものを使い続ける（作り方を替える）。`ledger/` と `backups/` は、`./bouquet` が `umask 077` で作る 0700 のディレクトリを、役目の入れ物に **bind mount** する（下の「`ledger/` と `backups/` の置き場所」）。業務データは U1 と同じ PostgreSQL の `db-data`。表は 1 つ足す（`service_state`。1 行）。写真の置き場所は変えない（写真は控えに入らない。NFR9.20） | 求めの記録と印は、業務データの保存場所の外に置く（NFR9.20。戻しても書き換わらない）。控えは、PC の故障以外では、保存場所の領域（`db-data`）を作り直しても残る場所に置く |
| environments | U1 のまま（この PC だけ。自動の配置はしない。`team.md` の配置の方針）。測定は、その都度作って捨てる規模のデータを使う | 手元の PC だけ |
| IaC | `compose.yaml`（役目 3 つ、`app` に `ledger`、`backups`、`DB_BACKUP_PASSWORD`）、`Dockerfile`（道具を入れる 1 つの `RUN` と `LABEL`）、`bouquet`（命令、`upgrade` と `rollback` の流れ）、`.gitignore`（`ledger/`）、`.env.example`（`DB_BACKUP_PASSWORD`）、`afterMigrate.sql`（使い手のパスワードの設定）、`docker/test/bouquet-test.sh`（U8 の節）、`build.gradle.kts`（計算のクラスの規則）。**`.github/workflows/verify.yml` と `.dockerignore` は変えない** | `.dockerignore` は許したものだけを渡す形（`*` から始める）なので、`backups/` と `ledger/` は入れ物の材料に入らない |
| resource sizing | `app` のメモリ 1,536 MB、`db` 1 GB、`max_connections` 50 のまま。**役目の入れ物は、`x-app` と同じ 1 GB**（一時の入れ物。常駐しない） | 控えの作成の子プロセス（`pg_dump` と圧縮 `zstd:1`）が `app` の入れ物の中で動くので、**未測定の増え**（数十 MB の見積もり）を通しの負荷と控えの重なりで測る（NFR1.52）。足りなければ、`app` を 1,792 MB に上げる案（Docker Desktop の仮想機械の空きを確かめてから）を、本人に相談する |
| 時計の置き場 | 1 日 1 回の処理の時刻は、**日本時間の 2:00**（仮。確認の問い 1 の暫定。最終の確認は事業責任者）。`DailySchedule` の定数 1 か所と、`@Scheduled(cron, zone = "Asia/Tokyo")`。入れ物の `TZ` は設定しない（入れ物の時刻帯に頼らない。NFR15.9）。保存場所は UTC のまま | PC が 2:00 に止まっていても、起動のとき、と 1 時間ごとの追い付きで行う。時刻を変えるときは、定数 1 か所と手順書の 1 行だけ（`./bouquet upgrade` で反映） |

## 入れ物の役目（`compose.yaml`）

| 役目 | 動かす命令 | 使い手と渡す値 | 書ける場所（bind mount） | 動かし方 |
|---|---|---|---|---|
| `app`（既存） | 画面と、1 日 1 回の処理（`daily` のスレッド） | `bouquet_app`（`DB_APP_PASSWORD`）。**足す**: `DB_BACKUP_PASSWORD`（`bouquet_backup`。1 日 1 回の控えを仕組み自身が作るため。読み取り専用の使い手） | `./logs`、`./photos`。**足す**: `./backups:/app/backups`、`./ledger:/app/ledger` | `up`（U1 のまま） |
| `migrate`（既存） | `migrate`、`migrate --pending`、`check-data` | `bouquet_owner`（`DB_OWNER_PASSWORD`）。**足す**: `DB_BACKUP_PASSWORD`（`afterMigrate.sql` が `bouquet_backup` のパスワードを設定するため。Flyway の置き換えの値） | `./logs` | `compose run`（U1 のまま） |
| `ops`（新しい） | `backup`、`daily`、`status`、`rollback-check`（と、`check-orders`、`create-admin` など、使い手が `app` の既存の命令は、今のまま `app` の役目で動かす） | `backup --kind daily`、`manual` は `bouquet_backup`（`DB_BACKUP_PASSWORD`）。`backup --kind upgrade` は `bouquet_owner`（`DB_OWNER_PASSWORD`）。`daily` は `bouquet_app`（`DB_APP_PASSWORD`）と `bouquet_backup`。`status` は `bouquet_app`（読む表は `service_state` だけ。**`bouquet_backup` の接続数の上限 3 に当たらない**ため。`traceability.json` の `NFR9.22` の注記） | `./logs`、`./backups`、`./ledger`（書ける） | `profiles: [ops]`。`./bouquet backup`、`daily`、`status`、`upgrade`（`backup --kind upgrade`）、`rollback`（`rollback-check`）が `compose run --rm --no-deps --no-TTY ops …` で動かす |
| `restore`（新しい） | `restore-import`（確かめ、印、戻す前の写し、取り込み、表の変更） | `bouquet_owner`（`DB_OWNER_PASSWORD`）、`DB_BACKUP_PASSWORD`（表の変更の後処理のため） | `./logs`、`./backups`、`./ledger`（書ける。戻す前の写しを `backups/` に作る。印を `ledger/` に書く） | `profiles: [ops]`。`./bouquet restore` だけ。**動かす間だけ付く**（`migrate` には `backups` を足さない。表の変更のたびに持ち主の資格の入れ物が `backups/` を書けるようにしないため） |
| `redo`（新しい） | `restore-redo`（消し直し、確かめ (a) から (f)、休止を終える） | `bouquet_app`（`DB_APP_PASSWORD`）だけ | `./logs`、`./ledger`（書ける）。**`backups` は付けない** | `profiles: [ops]`。`./bouquet restore`（`restore` の後）と `restore --continue` だけ |

- **`ops` の資格は命令ごとに分ける（レビュー R-05）**: 役目 `ops` の定義には 3 つの値を宣言するが、`./bouquet` が命令ごとに必要な値だけを `compose run -e` で渡し、定義の側は既定で空にする。`backup --kind daily`、`manual` は `DB_BACKUP_PASSWORD` だけ。`backup --kind upgrade` は `DB_OWNER_PASSWORD` だけ（上げる前の写し。`bouquet_backup` がまだない）。`daily` は `DB_APP_PASSWORD` と `DB_BACKUP_PASSWORD`（**`DB_OWNER_PASSWORD` は渡さない**）。`status` は `DB_APP_PASSWORD` だけ。`rollback-check` は値なし（印と `ledger/` だけを読む）。これで、手で動かす `daily` の入れ物の環境にも持ち主の資格が入らず、NFR 3.51 は手で動かす命令でも守られる。確かめ: 入れ物の確かめで `docker inspect` の環境の一覧に、命令ごとに渡した値だけがある。**`restore`（持ち主の使い手を必要とする）の入れ物は、`DB_OWNER_PASSWORD` と `DB_BACKUP_PASSWORD` を持つ**（取り込みと表の変更のため。これは設計どおりで、手で動かす 1 回きりの入れ物に限る）。
- 役目 3 つとも `x-app` を使う（`read_only: true`、`cap_drop: ALL`、`no-new-privileges`、`tmpfs /tmp`、`mem_limit 1g`、`user: ${APP_UID}:${APP_GID}`）。**`cap_drop: ALL` でも、`nice -n 10`（優先を下げる）は管理者の権限なしで動く**（上げる向きは使わない）。確かめは Code Generation の最初の測定（下）に入れる。
- `depends_on` は `db`（`service_healthy`）だけ。**新しい役目は `app` の `depends_on` に入れない**（`up` で起動しない。`compose run --no-deps` で動かし、`./bouquet` が先に `start_database` を呼ぶ今の形のまま）。
- `${DB_BACKUP_PASSWORD:-}`（空を許す書き方）にする。`:?`（必須）にすると、まだ `.env` に値がない U7 の `.env` で、`up` や `ps` まで失敗する。必須の確かめは、値を使う命令の側（`bouquet` の `require_backup_password`）が行う。
- 命令の JVM が使う接続の集まりは `command`（3 本）。役目ごとの集まりの種類は `reliability-design` の 9.1 の表のとおり。

形の例（`ops`。`restore`、`redo` も同じ作りで、使い手の環境の値と `volumes` だけが違う）:

```yaml
  ops:
    <<: *app
    profiles: [ops]
    environment:
      DB_URL: jdbc:postgresql://db:5432/bouquet
      DB_APP_PASSWORD: ${DB_APP_PASSWORD:?}
      DB_OWNER_PASSWORD: ${DB_OWNER_PASSWORD:?}
      DB_BACKUP_PASSWORD: ${DB_BACKUP_PASSWORD:-}
    volumes: [./logs:/app/logs, ./backups:/app/backups, ./ledger:/app/ledger]
    depends_on: { db: { condition: service_healthy } }
```

## `ledger/` と `backups/` の置き場所（NFR3.52、NFR7.45、NFR9.20、NFR9.21）

| 項目 | 決め | 理由 |
|---|---|---|
| `backups/` | **PC のディレクトリ（bind mount）で確定**。測定の結果によらない | 控えは、手で別の場所に写せる（外へ写すのは持ち主。NFR4.17）、`docker compose down -v` や Docker Desktop の初期化で `db-data` と一緒に失われない、ことが要る。名前付きの保存領域では、`db-data` と同じ運命になり、控えの意味がなくなる。今の `back_up` もすでに `backups/` へ書いている（実物の確かめ） |
| `ledger/` の既定 | **PC のディレクトリ（bind mount `./ledger:/app/ledger`）** | `NFR9.21`（入れ物を作り直しても、`down -v` をしても残る）と、ホストの側から権限を確かめられること（`./bouquet` が `stat` で確かめる）に合う。追加の部品も要らない（`tech-stack-decisions.md` の TD-10 と `ledger/` の行） |
| 測定（**Code Generation の最初の手順**。コードより前） | `reliability-design` の 3.5 の 4 項目を、実際の Docker Desktop（macOS の共有ディレクトリ）で測る。(1) 1 行の書き込み（新しいファイルと追記。各 100 回）の時間。(2) 書き込みの直後に、仕組みの入れ物だけを `kill -9`、`docker compose kill`、`docker compose stop` の 3 通りで止め、書いた行がホストの側に残る。(3) `docker compose down` と `up`、`down -v` をしても、`ledger/` が残る。(4) 入れ物の中の権限の報告が、ホストの側の実際の権限と合う。加えて、(5) `backups/` に `pg_dump` が書く時間と、`getUsableSpace` が**ホストの側の空き**を返すか。(6) `cap_drop: ALL` の入れ物で、`nice -n 10` と、0600 で作った空のファイルへの `pg_dump --file` が動くか。(7) `compose run ops`（`profiles`）が `--profile` なしで動くか | 設計者の仮置き（入れ物の中の `force(true)` が PC のディスクまで届く）を確かめる（NFR7.45）。**測っていない判断を、測らずに決めない** |
| 判定（置き場所の確定） | (2)、(3) が成り立つ → bind mount で確定。(1) の 95% が 0.05 秒を超える → **bind mount のまま**、NFR1.48 の 0.05 秒を測った値に見直す案を本人に相談する（耐久性が成り立つなら、置き場所は替えない。基準を黙って緩めない）。**(2) か (3) が成り立たない** → 名前付きの保存領域（`bouquet-pure-ledger`）に替える（下の費用を、本人に相談してから） | 耐久性（残ること）が置き場所を決め、速さは基準の側を相談する |
| 名前付きの保存領域に替えるときの費用 | (a) `NFR9.21` の「PC のディレクトリに残る」の文面と、`tech-stack-decisions.md` の置き場所の理由を直す。(b) 領域が消えたこと（`down -v`、Docker Desktop の初期化）を検知する: `ledger/` が空で、求めの記録も 1 日 1 回の処理の記録もない状態を、`status` の警告と、戻す手順の (2) の断り（`--without-erasure-records`）と同じに扱う。(c) 領域の持ち主が管理者になり、`APP_UID` では書けない: 初めに 1 回、権限を渡す手順（管理者の資格が要る。`docker run --rm -v … chown`）を `./bouquet` に足す。(d) `status` の権限の確かめを、入れ物の中の報告に頼る形に替える。**ここまでは、測定が失敗したときだけ行う** | 失敗したときの見通しを残し、置き場所を決めてから Code Generation の本体に入る |
| 既存の `backups/` の権限 | 今の `backups/` は 0755（実物。今の `back_up` は `mkdir -p backups` で、`umask` を付けずに作ったため）。`load_settings` が、`ledger/`、`ledger/erasure/` を `umask 077` で作り、**3 つとも `chmod 700` する**（何度行っても同じ）。中の控えは今の `back_up` が `umask 077` の下で作っており 0600 の見込み（Code Generation で確かめる） | `status` の「権限が広すぎます」の警告（NFR10.40）が、最初の起動から出続けないようにする |
| 持ち主 | 入れ物の使い手は `APP_UID`（`./bouquet` が `id -u` を渡す。今の `logs/`、`photos/` と同じ）。ホストの側の持ち主も同じ人 | 外から読める権限を与えない |
| Git | `.gitignore` に `ledger/` を足す（今の `backups/` と同じ）。`.dockerignore` は変えない | 求めの記録に得意先の番号が入るため |
| 外へ写さない | ほかのディスクや外のサービスへ自動で写さない。ネットワークの共有にしない | NFR6.8。外へ写した控えを 30 日で消すのは、写した人（手順書）。仕組みは確かめられない |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| PostgreSQL 18（`postgres:18.7`） | database | 設定は U1 のまま（`max_connections=50`、`timezone=UTC`、`log_min_error_statement=panic`）。**表の変更を 1 つ（番号 8、`V8__privacy_and_backup.sql`）足す**。下の「表の変更（番号 8）」 | 表は 1 つ足すだけ（`service_state`）。U1 から U7 の表と列は変えない。`db` の入れ物には何も足さない（`01-create-app-user.sh` も変えない。`bouquet_backup` は V8 が作る） |
| `bouquet_backup`（新しい使い手） | 控えを作る | `LOGIN`、接続数の上限 3、`pg_read_all_data` のメンバー、`CONNECT`（明示）、`idle_in_transaction_session_timeout = 900s`。パスワードは `.env` の `DB_BACKUP_PASSWORD`（`./bouquet setup` が作り、`upgrade` が足りなければ足す） | 書き込み、表の作成、ほかの使い手の変更は持たない。パスワードは `pg_dump` に環境の値（`PGPASSWORD`）で渡し、引数に入れない（NFR4.16） |
| `bouquet_app`（既存の使い手） | 仕組み | **足す権限**: `service_state` の `SELECT`、`UPDATE`。`operation_entry` の列の権限 `UPDATE (personal_content, anonymized_at)` | 表全体の `UPDATE` は与えない（`content`、日時、担当者、種類、対象は、仕組みから書き換えられないまま。`traceability.json` の deviations の `NFR3.51`） |
| `bouquet_owner`（既存の使い手） | 表の持ち主 | `upgrade` の写し、戻す前の写し、取り込み、表の変更だけ（手元の命令の役目 `ops`、`restore`、`migrate`）。仕組み（`app`）には渡さない | 毎日動く仕組みに、持ち主の資格を持たせない（NFR3.51）。`bouquet_owner` は `POSTGRES_USER`（`db` の最初の使い手）なので、`CREATE ROLE` と `GRANT` が V8 の中で動く |
| 1 日 1 回の処理（`DailyRunner`） | `app` の中の時計 | `@Scheduled(cron = "0 0 2 * * *", zone = "Asia/Tokyo")` と、追い付き `@Scheduled(initialDelay = PT5M, fixedDelay = PT1H)`。**どちらも仕事を専用の単一スレッド（`daily`）に渡すだけ**。6 つの段（resume-requests、retention、purge、backup、backup-cleanup、ledger-cleanup） | `PhotoMaintenance`（U2）の既定の時計のスレッドを占有しない（`reliability-design` の 6.1）。休止の間は行わない |
| 勧告ロック（`pg_try_advisory_lock`） | プロセスをまたぐ排他 | 鍵は 1 つの定数。`bouquet_app` の**枠の外の直接の接続 1 本**（`bouquet-daily-lock`）。処理の間（最大 60 分）持つ | 1 日 1 回の処理、控えの作成、起動のときの続き、`./bouquet daily`、`./bouquet backup`、`upgrade` の写し、戻す前の写しが、同じ鍵を使う。ファイルのロックは、共有ディレクトリの上で確かでないので使わない。接続が切れれば自動で外れる |
| 求めの門（`ErasureGate`、`ErasureQueue`） | `requestErasure` ほか | 同じ得意先は順番待ち、違う得意先は同時に 2 件（`ConcurrencyLimit(2)`）。待ちは 1 つの 5 秒の予算（`WaitBudget`） | 共通の門（8 席）、`StaffReadGate`、`CalendarGate` は通らない（在庫に触れない）。席を取ってから接続を取る |
| 接続の集まり（主） | 仕組みの書き込みと読み取り | U1 のまま。20 本、接続待ち 5 秒、`lock_timeout` 5 秒、`statement_timeout` 10 秒。**取引の中の `SET LOCAL` で、短くするだけ**（消す取引は `lock_timeout` 3 秒、`statement_timeout` 4 秒。期限の消去の区切りは 3 秒と 5 秒） | 内訳は下の「同時の門と接続」 |
| 接続の集まり（`command`。新しい） | 命令の JVM（`check-orders`、`check-data`、`create-admin`、`daily`、`restore-redo` ほか） | **3 本**、最小の待機 0、時間の上限は `main` と同じ。`bouquet.database.pool` の設定値（`main`、`command`、`migration`）で選ぶ | 今は命令の JVM も 20 本の集まりを作る（実物の確かめ）。それを 3 本にして、仕組みと命令の 2 つの JVM で 40 本を持つ危険を作らない（NFR1.52。`traceability.json` の deviations の `NFR1.52`） |
| 確かめ用の接続（健康確認） | 動いているかの確かめ | 1 本、待ち 1 秒、文 1 秒のまま。読み取りの一覧に **`service_state` を足す**（1 つの文にまとめる） | 休止（`restoring`）の旗のときは、保存場所に触れず `UP suspended` で成功する（`observability-design` の 2） |
| 休止の旗（`ServiceFlag`）と共通の入口（`ServiceStateFilter`） | 休止の判定 | 仕組みの中の 1 つの値（`AtomicReference`）。判定は Spring Security の前（順序 -200）の 1 か所 | 外の部品ではない。休止の応答は 503、`Retry-After: 300`、`Cache-Control: no-store` |
| 外の命令（`pg_dump`、`pg_restore`、`nice`） | 控えと戻す手順 | 仕組みの入れ物の中。Java の `ProcessBuilder`（引数の並び、シェルを通さない）。控えは 10 分の上限、標準エラーは 4 KB だけ読み、種類だけ記録する | 入れ物の道具は下の「入れ物の道具」 |
| キャッシュ、待ち行列、CDN、負荷の振り分け | なし | 作らない | 外の部品を足さない |

### 同時の門と接続

U7 の予算（`infrastructure-design/infrastructure-specification.md` の「同時の門と接続」）は、接続の最悪を 17 本（書き込み 8、暦 6、掃除 1、担当者の確かめ 2）、残りを 3 本としていた。U8 は次のとおり**数え直す**。

| 区分 | 最大 | 出どころと扱い |
|---|---|---|
| 書き込み（共通の門。確定専用の 6 席を含む） | 8 | U5 から U7 のまま |
| 暦（`CalendarGate`） | 6 | 同上 |
| 掃除（U5 の `SweepThrottle`） | 1 | 同上。U8 は間引きを変えない（写真の掃除 `PhotoMaintenance` は、休止の間だけ飛ばす。`reliability-design` の 4.5） |
| 担当者のログインの確かめ | 2 | 同上 |
| **U7 までの最悪** | **17** | |
| **U8: 1 日 1 回の処理の短い取引**（期限の消去、掃除。枠の中。同時に 1 本。単一のスレッドで守る） | **+1 → 18** | `reliability-design` の 9.1。`MaintenanceGate` は置かない |
| **残り** | **2**（U7 の見積もりの 3 から 1 減る） | U5 の履歴、下書き、S6、S9、U6 の読み書き、U7 の `StaffReadGate`（最大 2）、**U7 の結束の事前の読み取り（下）**、**U8 の `requestErasure` と `resumeErasureOfCustomer`（`ErasureGate` の 2 席。取引の間だけ）**を共有する |

**U7 の予算の表の更新（U7 のレビュー R-08 の指摘。U7 の文書は直さず、ここに載せる）**: U7 の表の「結束の確定: 書き込みの 8 本の中。追加 0 本」は、実物の `Bundling.bundle` が、結束の列と共通の門に入る**前**に、今日の受付済みの受注（`listByShipDate`）と、選んだ受注ごとの材料（`orders.find`。最大 50 回）を、**どちらの門も通らずに**読むため、正確でない（実物を確かめた）。この事前の読み取りは、短い（見積もりで 0.01 から 0.1 秒。未測定）が、同時に押した結束の数（社内 10 人なら最大 10）だけ、門の外で接続を使う。U8 の数え方では、これを**「残り 2 本」を取り合う側**に入れる（結束の 1 回の接続の保持が短いので、占有の期待値は小さい。未測定）。足りないときは、接続待ち（5 秒）で `lock-timeout`（原因 `connection`）として断られるだけで、何も壊れない。**U8 では U7 のコードを変えない**。通しの負荷（`cicd-pipeline.md`）で、結束と求めと U7 の読み取りが重なった最大の使用中の本数を記録し、20 本に貼り付くなら、(a) 事前の読み取りを結束の列の中に入れる（U7 の部品の変更。本人に相談）、(b) 事前の読み取りを 1 つの問い合わせにまとめる、の順で直す。

- **枠の外の直接の接続**（`application_name` で区別する）:

| 区分（`application_name`） | 本数 | 持つ時間 |
|---|---|---|
| 動いているかの確かめ（`bouquet-health`） | 1 | 常時（U1） |
| 勧告ロック（`bouquet-daily-lock`。`bouquet_app`） | 1 | 処理の間（最大 60 分） |
| 控えの作成（`bouquet-backup`。`bouquet_backup`） | 2（上限 3） | 作る間（1.5 から 3.5 分の見積もり。未測定）。**時点の印を持つ接続 1 本 + `pg_dump` の接続 1 本** |
| 手元の命令の JVM（`bouquet-command`） | 3 | 命令の間。`daily`、`restore-redo`、`check-orders` ほか |
| `status`（`bouquet-command`） | 1 | 約 1 秒（接続の待ち 2 秒、文 2 秒） |
| 戻す手順の `pg_restore -j 2`（`bouquet-restore`） | 3 | 仕組みを止めている間だけ |

- **`max_connections`（50）の見積もり**: 通常の最大は、枠 20 + 確かめ 1 + 勧告ロック 1 + 控えの作成 2 + `./bouquet daily` の JVM 3 + その勧告ロック 1 + `status` 1 = **29**（控えが上限の 3 を使えば 30）。`superuser_reserved_connections`（既定 3）を引いた使える 47 本に対して、余裕 17。手で行う命令を**全部重ねた最悪**（`./bouquet daily` の JVM 4、`check-orders` の JVM 3、`status` 1、仕組みの控え 3）は 20 + 1 + 1 + 3 + 4 + 3 + 1 = 33 で、余裕 14。`./bouquet upgrade` の途中（`migrate --pending` の `migration` の集まり 5 本。仕組みはまだ動いている）は 20 + 1 + 5 = 26 を含めても収まる。戻す手順の間は仕組み（枠 20 本）が止まっているので、さらに余裕がある（取り込みの `pg_restore -j 2` で 3 本、表の変更の `migration` の集まり 5 本、順に使うので同時には 9 本以内）。
- **U7 の `check-orders` の接続の更新**: U7 の「`db` の接続の上限 50 に対して」の行は、`check-orders` の別の JVM を 20 本と数えていた。U8 は `command`（3 本）に替えるので、**U7 の 47 本は 29 から 33 本になる**（減る。NFR1.52）。U7 の「接続は 3 本以内の見込み（未確認）」は、U8 でつないだテストが `pg_stat_activity` で確かめる（`cicd-pipeline.md`）。
- 待ちの段は、`reliability-design` の 9.4 のとおり。**同じ得意先の順番待ちと門の待ちは合算で 5 秒**（`WaitBudget`。`ConcurrencyLimit` に `run(Duration, Supplier)` を足す）。確定の途中の停止は 10 秒（5 秒 × 2）。消す取引の中は `lock_timeout` 3 秒、`statement_timeout` 4 秒。
- **求めの門の退き道**（`reliability-design` の 9.3。足りないときの順）: (a) 期限の消去の区切りの間に、接続の使用中が 18 本以上のとき最大 30 秒譲る。(b) 区切りの件数を下げる（1,000 → 500 → 250）。(c) 枠を 22 本にする（`max_connections` に収まる。U5 の接続の設計に戻す）。(d) `ErasureGate` を 2 席から 1 席にする。(e) 本人に相談する。
- **退き道 (c) へ進む条件（数で書く。レビュー R-06）**: 「残り 2 本」を取り合う側（U5 の履歴、下書き、S6、S9、U6、`StaffReadGate` 最大 2、結束の事前の読み取り最大 10 同時、`ErasureGate` 2 席）は、席の合計だけで 2 本を超える。通しの負荷（`cicd-pipeline.md`）で、次の 3 つを記録する: (1) 接続の使用中の最大の本数、(2) 求めの門の拒み（`lock-timeout`、原因 `connection`）の件数、(3) 接続待ちの 95% の時間。**次のどれかが 3 回の測定のうち 2 回以上で起きたら、(a)、(b) を先に適用し、それでも続けば (c)（枠 22 本）へ進む**: 使用中の最大が 20 本に貼り付く（枠の 20 本が 1 秒以上続く）、求めの拒み（`connection`）が標準の得意先の求め 100 件のうち 1 件以上、接続待ちの 95% が 0.5 秒を超える。(c) を適用しても同じなら (d)、(e)。

### `BusyException` の対応

U8 の入口（社内の `/customers/**` の S9 の 4 つ）は、U5 から U7 の社内の入口と同じ写しを行う。`PrivacyProtection` が、`BusyException`（`ErasureQueue`、`ErasureGate`）と `lock_timeout` の失敗（`55P03`）、行き詰まり（`40P01`）、接続の待ちの失敗を、`lock-timeout`（原因 `gate`、`lock`、`connection`、`deadlock`）の拒みに写す。社内の枠で、「混み合っています。もう一度お試しください。」と、画面の内容を残して返す。「ただいま休止しています」にならないことを、つないだテストで確かめる（休止は別の文言。`security-design` の 4）。

## 入れ物の道具（`postgresql-client-18`）と外部取得（NFR14.14、NFR14.15、NFR6.8）

| 項目 | 決め | 理由 |
|---|---|---|
| 入れる場所 | `Dockerfile` の**最後の段の最初**（`WORKDIR` の前。`COPY` より前）に、1 つの `RUN`。`USER 10001:10001` の前（`apt` は管理者）。`LABEL bouquet.commands="u8"` を 1 行足す（下の `rollback` と `status` が、入れ物の `docker image inspect` で、U8 の命令があるかを見る） | 層は、命令の文字が同じなら、版ごとの `COPY` の違いに関係なく再利用される。**外へ取りに行くのは、この層を作る最初の 1 回（最初の U8 への `upgrade`、新しい PC の `setup`、Docker の作り置きを消した後）だけ**。ふだんの `upgrade` では、作り置きが使われ、取りに行かない |
| 取りに行く先 | PGDG（PostgreSQL の公式の配布元。`https://apt.postgresql.org/pub/repos/apt`、`noble-pgdg`）。**署名の鍵を `signed-by` で固定**する（`/usr/share/keyrings` に置く。鍵の指紋を `RUN` の中で照合する。指紋の値は、公式の案内から Code Generation で写し、レビューで確かめる）。入れる物は `postgresql-client-18` だけ（`--no-install-recommends`。`apt` の一覧は消す） | 土台の入れ物（`eclipse-temurin:25-jre-noble`）の Ubuntu の配布元には、版 18 の道具がない（確かめ: Code Generation の最初に `apt-cache policy`）。保存場所の版（`postgres:18.7`）と同じ大きな版 18 の道具が、`pg_dump` の動く条件 |
| 版の固定と確かめ | 大きな版を 18 に固定（小さな版は固定しない。保存場所 18.7 に対して、18 の道具は上の版まで取れる）。`RUN` の最後に、`pg_dump --version` と `pg_restore --version` が「18」で始まることを確かめ、違えば作りを失敗にする | 大きな版の食い違いは、控えの作成と戻すを壊す（NFR14.14）。保存場所の大きな版を上げるとき（`postgres:18.7` から次の大きな版）は、道具の版も同時に見直す（手順書に書く） |
| 大きさ | 約 30 MB から 50 MB 増える（未測定。`postgresql-client-common` などを含む）。`app` と、役目の入れ物は同じ入れ物なので、1 つ分 | 版は 3 つ残す（`KEPT_VERSIONS=3`）ので、増えは 3 倍まで（150 MB 以内の見積もり） |
| 取りに行けないとき（NFR14.15） | `./bouquet upgrade` は、`build_version` の `docker build` で失敗し、**表にも仕組みにも触れる前に止まる**（今の `upgrade` の順は、入れ物を作る → 表の変更を数える → 仕組みを止める → 写し → 起動）。止めたときの文言を、「入れ物を作れませんでした。」に続けて、「版は上げていません。今の版のまま動いています。インターネットにつないでから、もう一度動かしてください。」とする。`setup` は、道具が入らなければ、準備を終えない | 前の版の入れ物はそのまま使える。写しも取っていない。止めてよい |
| 作った後 | 実行時にインターネットは要らない（`pg_dump` と `pg_restore` は、入れ物どうしの内側のネットワークで `db` へつなぐ）。確かめ: `docker/test` が、**外向きの通信を止めた状態**（`internal: true` のネットワークを持つ、テスト専用の `compose` の重ね書き）で、控え、戻す、1 日 1 回の処理を動かし、入れ物の中から `apt.postgresql.org` の名前が引けないこと（止まっている証拠）も確かめる（NFR6.8） | NFR6.8 の例外を、入れ物を作るときだけに絞る |
| 道具が古くなったら | PGDG の鍵の更新、大きな版の更新は、手順書の「入れ物の道具を新しくする」に書く（版の名前、鍵の指紋、確かめの命令）。自動では更新しない | 自動の更新は、配置の自動化（`team.md` で使わないと決めた）に当たる |

形の例（`Dockerfile` の足し。実際の鍵の置き方と指紋は Code Generation で書く）:

```dockerfile
FROM eclipse-temurin:25-jre-noble
LABEL bouquet.commands="u8"
# 控えと戻す手順の道具。PGDG の署名の鍵を固定し、大きな版を 18 に固定する。
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl gnupg \
 && install -d /usr/share/keyrings \
 && curl -fsSL https://www.postgresql.org/media/keys/ACCC4CF8.asc | gpg --dearmor -o /usr/share/keyrings/pgdg.gpg \
 && gpg --show-keys --with-colons /usr/share/keyrings/pgdg.gpg | grep -q '^fpr:::::::::<公式の指紋。Code Generation で写す>:' \
 && echo "deb [signed-by=/usr/share/keyrings/pgdg.gpg] https://apt.postgresql.org/pub/repos/apt noble-pgdg main" > /etc/apt/sources.list.d/pgdg.list \
 && apt-get update && apt-get install -y --no-install-recommends postgresql-client-18 \
 && pg_dump --version | grep -q ' 18\.' && pg_restore --version | grep -q ' 18\.' \
 && apt-get purge -y --auto-remove curl gnupg \
 && rm -rf /var/lib/apt/lists/*
```

**不要な道具を最後の段に残さない（レビュー R-03）**: 鍵の取得に使う `curl` と `gnupg` は、同じ `RUN` の最後で `apt-get purge` する（`ca-certificates` は `pg_dump` の依存でなければ同じく外す。Code Generation で依存を確かめる）。指紋が合わなければ、その場で作りを失敗にする。大きさの見積もりは、残るもの（`postgresql-client-18` と `postgresql-client-common`、`libpq5`）で 30 MB から 50 MB。取りに行く間だけ使う `curl`、`gnupg` の分は、層の中で外すので最終の大きさに入れない（purge の後の実測で確かめる。層の履歴には残るが、実行時の入れ物の中にはない）。

## 表の変更（番号 8）

`./bouquet upgrade` が、未適用の変更の件数を数え、あれば先に写しを取る（失敗したら上げない）。U1 から U7 と同じ。内容は `reliability-design` の 10.1。ここでは、動かす場所の側で決めることを書く。

| 内容 | 上げるとき | 戻すとき |
|---|---|---|
| `service_state`（1 行。`service_state_id = 'service'`、`is_suspended`、`reason`、`changed_at`） | `CREATE TABLE IF NOT EXISTS`。1 行は `ON CONFLICT DO NOTHING`（休止の行が残っていれば、書き換えない） | 通常の戻しでは残る（U7 の版は使わない）。完全に戻すときだけ `DROP TABLE` |
| 部分索引 4 つ（`shop_order_unerased_shipped_idx`、`shop_order_unerased_other_idx`、`operation_entry_personal_order_idx`、`operation_entry_personal_customer_idx`） | すべて `CREATE INDEX IF NOT EXISTS`。まだ消していない行だけを持つので、年がたっても大きさが「約 1 年分」で止まる | 通常の戻しでは残る（害はない）。完全に戻すときだけ `DROP INDEX` |
| 使い手 `bouquet_backup` | `DO` のブロックで、なければ作る（`LOGIN`、接続数の上限 3、`pg_read_all_data`、`CONNECT`。保存場所の名前は `current_database()` で引く）。**パスワードは V8 に書かない** | 通常の戻しでは残す。完全に戻すときだけ `DROP ROLE`（先に `REVOKE`） |
| パスワードの設定 | **`afterMigrate.sql`** に足す: Flyway の置き換えの値（環境の `DB_BACKUP_PASSWORD`。`DatabaseMigration` が渡す）で、毎回 `ALTER ROLE bouquet_backup PASSWORD`。値が `[0-9a-f]{48}` の形でなければ、設定せずに移行を失敗にする（空のまま上げない） | — |
| 権限 | `bouquet_app` に `service_state` の `SELECT`、`UPDATE`。`operation_entry` の列の権限 `UPDATE (personal_content, anonymized_at)`。U1 から U7 の表の権限は変えない | 通常の戻しでは残る。完全に戻すとき、列の権限を `REVOKE` |
| 作り方 | 何度行っても同じ結果の形（`IF NOT EXISTS`、`ON CONFLICT`、`DO` の確かめ）。`CREATE INDEX`（`CONCURRENTLY` なし。Flyway は 1 つの取引で適用する） | — |

**何度行っても同じ形が要る理由**（`reliability-design` の 10.1）: `pg_restore --clean` が落とすのは控えに入っている物だけ。U8 より前の控え（`upgrade` の写し、一覧のない古い控え）を戻すと、`service_state`、部分索引、`bouquet_backup` は残ったまま、`flyway_schema_history` だけが 7 に戻り、V8 がもう一度動く。素の `CREATE TABLE` は、ここで失敗する。**確かめる**: `EighthMigrationTest` と、入れ物の確かめ（`cicd-pipeline.md`）。

### 上げる間の前提（アプリを止めて上げる）

受注と操作の記録（規模のデータで約 36,500 件と約 300,000 行）への部分索引 4 つの作成は、作る間、その表への書き込みを待たせる。ローカル 1 台で数秒から十数秒の見積もり（未測定。U7 の V7 と同じ前提）。**運用の前提**: 上げる変更は、アプリを止めた状態で行う。`./bouquet upgrade` が、表の変更の前に仕組みを止める（今の作りのまま。要求を受ける前に適用する）。手順書に「上げている間は画面が使えない」と書く。規模のデータの上げる時間は、`EighthMigrationTest` の中で測って記録する（失敗にする条件は置かない。1 分を超えるなら本人に相談する）。

### 戻し方は 2 つ（NFR14.11、NFR14.12）

| 戻し方 | いつ使う | 手順 | 残るもの、失うもの |
|---|---|---|---|
| 通常の戻し | U8 の版が使えず、U7 の版で動かしたい | `./bouquet rollback <U7 の版>`。**先に `rollback-check`**（**`APP_VERSION` を戻し先の版に替える前に、今の版（U8）の入れ物で動かす**。実物の `rollback` は先に `APP_VERSION` を替えてから `launch` するため、順を誤ると、`rollback-check` のない U7 の入れ物で確かめが飛ばされ、印があっても戻ってしまう。入れ物の確かめの手順 11 で、この順を確かめる）（U8 の命令。印と `ledger/erasure/` だけを読む軽い起動）を行い、(1) 戻す途中の印がある、(2) 終わっていない求め（`checking`、`executing`）か、得意先が使えないまま止まった求め（`declined` で得意先が使えない）がある、のどちらかなら、**戻さずに**、先に済ませる手順（`./bouquet restore --continue`、S9 の「もう一度行う」、`./bouquet daily`）を示して終わる。指定 `--force-rollback`（名前は仮）があるときだけ戻し、その旨を動作の記録（`rollback.forced`）に残す。表も索引も使い手も戻さない | 残る: `service_state`、部分索引 4 つ、`bouquet_backup`、`ledger/`、`backups/`。**消した個人情報は戻らない**（元の値は失われている。U7 の版は、空の氏名と住所の受注と得意先を、例外を出さずに表示する。確かめる）。失う: 消す画面、1 日 1 回の処理、控えの自動作成、休止（U7 の版は休止を知らない。戻す途中の印があれば戻さないことで守る）。U7 の版は番号 8 の履歴があっても起動する（`*:future`。入れ物の段で確かめる） |
| 完全に戻す | V8 の物そのものを無くしたい（手順書に書く） | 1 先に写しを取る。2 仕組みを止める。3 `DROP INDEX`（4 つ）、`DROP TABLE service_state`、`REVOKE UPDATE (personal_content, anonymized_at) ON operation_entry FROM bouquet_app`、`REVOKE … ON service_state`、`DROP OWNED BY bouquet_backup` で権限を外してから `DROP ROLE bouquet_backup`（持ち物はなく、権限だけを持つ）。4 `flyway_schema_history` の番号 8 の行を消す。5 U7 の版を起動して確かめる | 業務データは残る。**消した個人情報は戻らない**。`ledger/` は残る（業務の外） |

**限り（手順書に明記する）**: 完全に戻した後で U8 の版に上げ直すと、V8 が作り直す（休止の行は初期の「休止なし」に戻る。印があれば、先に印を見る。`reliability-design` の 4.1）。通常の戻しの後に U8 の版へ上げ直すと、V8 の行がすでに履歴にあるので、何も行わない。

### 控えから戻した後（NFR9.18、NFR7.50、NFR7.51、BR49.3、BR49.4）

戻した後の確かめは、`restore-redo` の確かめ (a) から (f)（`reliability-design` の 8.5）が自動で行い、**すべて成功するまで休止を終えない**。U7 の「控えから戻した後」の 5 つ（NFR 9.13。入荷分の不変条件ほか）は、(c) の `check-orders`（結束の整合を含む。NFR 7.37）と、入れ物の確かめの手順で引き続き確かめる。

## 人が使う命令

動かす人が打つ命令は、**`./bouquet backup`、`./bouquet restore <控え>`（途中からは `--continue`）、`./bouquet status` の 3 つ**（NFR14.13）。ほかに、手で 1 日 1 回の処理を行う `./bouquet daily` を足す（手順の 3 つには数えない。追い付きの仕組みが動かない日の手当て）。内部の段（`restore-import`、`restore-redo`、`rollback-check`、`backup --kind …`）は、`./bouquet` が順に動かす。**足す命令は 4 つ（`backup`、`restore`、`daily`、`status` の拡張）。**

| 命令 | 内容と終了番号 |
|---|---|
| `./bouquet backup [--force]` | 手で控えを作る（種類 `manual`）。`ops`（`bouquet_backup`）が、勧告ロックを取ってから作る。同じ日に種類 `daily` の控えがあっても作れる（`daily` の重複の判定にだけ `--force` を使う）。取れなければ「ほかの処理が動いています。しばらくしてからもう一度行ってください。」で終了番号 1。成功は 0。仕組みは動いたまま（時点の印で一貫した控え） |
| `./bouquet restore <控えの名前> [指定]` | 戻す。シェルが、名前の形（`bouquet-[0-9]{8}-[0-9]{6}(-[0-9]{1,2})?\.dump`）を確かめ（二重。Java の側でも行う）、動いている `ops`、`restore`、`redo` の入れ物がないことを確かめ（`docker ps --filter label=com.docker.compose.oneoff=True`。**途中で重ねない**）、`compose stop app`（猶予 30 秒）→ `restore`（`restore-import`）→ `redo`（`restore-redo`）→ `launch`（画面を開く）の順に動かす。指定は `--allow-old-backup`、`--without-erasure-records`、`--skip-safety-copy`、`--continue` の決まった名前だけ。知らない指定は使い方の案内を出して終了番号 2 |
| `./bouquet restore --continue` | 印が `redoing` なら `redo` から続ける（取り込み直さない）。`restoring` なら「取り込みが終わっていません。`./bouquet restore <控えの名前>` をもう一度行ってください」。印がなければ「戻す途中ではありません」で終わる |
| `./bouquet daily` | 1 日 1 回の処理を手で行う（`ops`。勧告ロックを取れたときだけ）。段 1 は、最後に書いてから 2 分以上たった求めだけを続ける（`staleAfter`。仕組みの画面から動いている求めと重ねない） |
| `./bouquet status` | **今の `status`（版と、動いているか）の出力に、U8 の内容を足す**。今の出力と終了番号（止まっているとき 1）は変えない。U8 の内容: 休止と印、控え、1 日 1 回の処理、求め、権限（`observability-design` の 4.1）。`ops`（`status`。Spring の文脈を起こさない軽い主クラス `StatusMain`。約 1 秒）。**仕組みが止まっていても、U8 の内容は出す**（保存場所が使えなければ読めた分と理由を示し、落ちない。5 秒以内）。警告が 1 つでもあれば終了番号 1、なければ 0 |
| `./bouquet upgrade`（拡張） | 流れは下の表 |
| `./bouquet rollback <版>`（拡張） | `rollback-check`（上の表）を先に行う |
| `check-orders`、`check-data`、`create-admin`、`reset-admin-password`、`migrate` | 変えない（接続の集まりが `command` の 3 本になるだけ） |

**U8 の命令がない版（U7 以前）に戻した後の扱い**（`rollback` の後、`current` が U7 の版の間）: `backup`、`daily`、`restore` は「今の版（U7）にはこの命令がありません。`./bouquet upgrade` か `rollback` で U8 の版にしてください。」で終了番号 1。`status` は、今の出力だけを示し、「この版には U8 の確かめがありません。」を添える。`rollback` は、`rollback-check` を飛ばす。判定は、入れ物の `LABEL bouquet.commands="u8"`（`docker image inspect`）。**版の名前や Git の番号を使わない**（確かめ: `docker/test`）。

### `./bouquet upgrade` の流れ（U8 の版）

| 段 | 内容 | 失敗したとき |
|---|---|---|
| 1 | `.env` に `DB_BACKUP_PASSWORD` がなければ、足す（24 バイトの乱数の 16 進数 48 文字。`new_password` と同じ作り。0600 のまま。**足すだけで、ほかの値は変えない**）。`setup` は最初から作る。`.env.example` に項目を足す | 足せなければ止まる（版は上げていない） |
| 2 | 新しい版の入れ物を作る（`build_version`。道具の層を作る最初の 1 回だけ、外へ取りに行く） | 「版は上げていません。今の版のまま動いています。」で止まる（NFR14.15） |
| 3 | `start_database`。表の変更の件数を数える（`migrate --pending`） | 版は上げない（今のとおり） |
| 4 | 仕組みを止める（`stop_app`） | — |
| 5 | 件数が 1 以上なら、`ops` の `backup --kind upgrade`（**持ち主の使い手**。勧告ロックを取ってから）で写しを取る。名前、一覧、確かめ、権限は、控えと同じ形。**`bouquet_backup` は V8 が作るので、最初の U8 への上げでは、まだない**（`traceability.json` の `NFR9.22`） | 取れなければ、上げずに前の版で起動し直す（今の `return_to`） |
| 6 | 起動（`launch`。`migrate` の役目が表の変更を行い、`app` が起動する） | 前の版で起動し直す（今のとおり） |

シェルの `back_up`（`compose exec db pg_dump`）と `KEPT_BACKUPS=5` は**廃止**する。

### `.env` と `./bouquet setup`

- `.env` に `DB_BACKUP_PASSWORD` を足す。`load_settings` は**空を許して**読み（`upgrade` が足すため）、使う命令（`backup`、`daily`、`restore`、`migrate` 系）が、空なら「`./bouquet upgrade` を先に動かしてください」で終わる（`require_backup_password`）。
- `setup` と `load_settings` が、`backups/`、`ledger/`、`ledger/erasure/` を `umask 077` で作り、`chmod 700` する（上の「置き場所」）。
- 秘密の値は `.env`（0600）の 3 つ（`DB_OWNER_PASSWORD`、`DB_APP_PASSWORD`、`DB_BACKUP_PASSWORD`）のまま。Git と入れ物の材料に入れない。

## 今動いている仕組みへの影響

この PC で本人が動かしている仕組みは、作業の間は変えない。⑧が使えるようになるのは、本人が `./bouquet upgrade` を動かしたときである。**最初の U8 への上げは、これまでと違い、次のことが起きる**: (1) インターネットにつながっている必要がある（入れ物の道具を取りに行く。1 回だけ）。(2) `.env` に `DB_BACKUP_PASSWORD` が 1 行足される。(3) 写しが 1 つ取られる（種類 `upgrade`。今の写しと同じく、表の変更があるとき）。(4) 今ある `backups/` の中の古い写し（`bouquet-<日付>-<時刻>.dump`。一覧なし）は、名前の日付で 30 日の判定に入り、戻せるが、件数の確かめを省いて警告する（D21）。**`manual-` で始まる古い手の写しは、U8 の仕組みが触らない**（下の「やらないこと」）。(5) `backups/` の権限が 0700 に直る。上げた後、1 日 1 回の処理が、次の 2:00（日本時間）か、起動の追い付きで動き、**導入の日にたまった期限切れの個人情報（出荷から 1 年と 1 日が過ぎた受注）が消える**。控えの最初の 1 つは、期限の消去の後（同じ日の段 4）に作られる。ふだんの担当者のログインと画面、得意先の画面は、表の変更の後も変わらない（消した得意先と受注の表示が「個人情報は消去済みです」になる以外）。

## 実物の確かめ（設計の前提）

| 確かめた点 | 結果 | 設計への反映 |
|---|---|---|
| `compose.yaml` | `x-app`（`read_only: true`、`cap_drop: ALL`、`no-new-privileges`、`tmpfs /tmp`、`mem_limit 1g`、`logs` だけ書ける）。`migrate` は `command: [migrate]` と `DB_OWNER_PASSWORD`。`app` は `photos` も書け、`mem_limit 1536m`、`/tmp` は 64 MB。`db` は `max_connections=50`、`timezone=UTC`、`log_min_error_statement=panic`。**`backups` は、どの役目にも付いていない**（今の `back_up` は `compose exec db pg_dump` で、ホストの側へリダイレクトして書く）。`profiles` は未使用 | 役目 3 つ（`profiles: [ops]`）と、`app` への `backups`、`ledger`、`DB_BACKUP_PASSWORD` を足す。`db` と `migrate` には `backups` を足さない |
| `Dockerfile` | `eclipse-temurin:25-jre-noble` の 2 段。最後の段は `COPY` の後に `USER 10001:10001`。`apt` の道具は入っていない | 最後の段の最初に 1 つの `RUN`（`COPY` より前）と `LABEL` |
| `bouquet` | `KEPT_BACKUPS=5`、`back_up()`（`compose exec db pg_dump`、`pg_restore --list` の `TABLE DATA` の確認、`bouquet-<日時>.dump` の名前。ホストの時刻）。**`status` はすでにある**（版と、動いているか。止まっていると 1）。`upgrade` の順は、入れ物を作る → `migrate --pending` → `stop_app` → 件数があれば `back_up` → `launch`。`build_version` の失敗は `die`。`load_settings` は `logs/`、`photos/`（0700）を作る。`run_command` は `check-data` だけ持ち主、ほかは `as_app` | 命令の足し方は「人が使う命令」。`status` は**拡張**（置き換えない）。`upgrade` の写しを `ops` に替える |
| `backups/` の実物 | ディレクトリは 0755（`drwxr-xr-x`）。中に `bouquet-20261225-110642.dump` が 1 つ（一覧なし） | `chmod 700` と、一覧のない古い控えの扱い（D21） |
| `docker/db/01-create-app-user.sh` | 保存場所が空のときの最初の起動だけ動く。`REVOKE ALL ON DATABASE … FROM PUBLIC`、`bouquet_app` に `CONNECT` と `USAGE` | `bouquet_backup` は V8 が作る（すでにある保存場所に追加できる）。`CONNECT` を明示して与える |
| `afterMigrate.sql` | `GRANT SELECT ON flyway_schema_history TO bouquet_app` の 1 文だけ | `bouquet_backup` のパスワードの設定を足す |
| `ConnectionPools`、`DatabaseConfiguration` | `main`（20 本）、`migration`（5 本）、`healthCheck`（1 本）。`checkSchema` が真なら `main`、偽なら `migration` を作る。**`command` の集まりはない**。命令の JVM（`check-orders` ほか）は `checkSchema` が真で、今は 20 本を作る | `command`（3 本）を足し、`bouquet.database.pool` の設定値で選ぶ |
| `HealthProbe` | `READS` の一覧に、`order_delivery_change` までを持つ。1 つの文にまとめる | `service_state` を足す |
| 表の変更の番号 | `V1` から `V7`、`afterMigrate.sql` | 次は `V8__privacy_and_backup.sql` |
| 既存の表の変更のテスト | `SecondMigrationTest` から `SeventhMigrationTest` は、`target(N)` まで上げた後、`migration.migrate()` の戻りの件数を `isEqualTo(…)` で確かめる（今の期待は、`SecondMigrationTest` が 6、`ThirdMigrationTest` が 5、`FourthMigrationTest` が 4、`FifthMigrationTest` が 3、`SixthMigrationTest` が 2、`SeventhMigrationTest` が 1）。`DatabaseSchemaTest` は表の一覧（23 表）を確かめる | **番号 8 を足すと、6 つの期待値が 1 ずつ増える**。`DatabaseSchemaTest` の表の一覧は 24 表になる（`service_state`）。下の「既存テストの期待値の更新」 |
| `Fixtures.clearBusinessData` | `order_delivery_change` から `operation_entry` まで、外部キーの順に削除する。`service_state` は含まない | `service_state` を休止なしの初期の行に戻す 1 文を足す（削除ではなく更新。`CHECK` で 1 行を保つため） |
| `docker/test/bouquet-test.sh` | `UNIT1=507e37f` から `UNIT6=c5589d8`。U7 の節（1179 行付近）は `copy_sources`（今の作業ツリー）で作る。最後に「待ち受けの口（Unit ⑦）」で、版は `unit6base unit7 unit7again`。`KEPT_VERSIONS=3` | `UNIT7=514fba7`（U7 の Bolt のコミット。`git log` で確かめた）を足し、**U7 の節の `copy_sources` を `copy_sources_of "$UNIT7"` に切り替え**、「待ち受けの口」の確かめを U8 の節の最後へ移す（`unit7base unit8 unit8again`）。切り替えない理由は、U7 のとき U6 の節で説明したのと同じ（番号 8 が当たり、番号 7 だけを完全に戻す確かめが成り立たない） |
| `build.gradle.kts` | `calculationPackages`（4 つ）、`calculationClasses`（5 つ。`DeliveryChangeRules`、`LotAllocator`、`BundlingRules`、`BundlingInstructionRules`、`MonthlyCounts`）。`calculationTargetsExist` は、足した名前に当たる `.class` がなければ失敗する。`perfTest` は `-Punit=<印>`（`includeTags`）。`verify` は `check`、`e2eTest`、`totalCoverage` に依る | U8 の計算の足しは、そのクラスを作る手順と同じ変更で行う。印 `u8` を使う |
| `.github/workflows/verify.yml` | `verify`、`container`、`security` の 3 つの job、各 20 分。`container` は `fetch-depth: 0` | 変えない。`UNIT7` の版も同じ履歴から取り出す。**push しない前提で、記述のみ** |
| `.gitignore`、`.dockerignore`、`.env.example` | `backups/`、`.env`、`logs/`、`photos/` は無視。`.dockerignore` は `*` から始め、許したものだけを渡す。`.env.example` は 3 項目（`DB_OWNER_PASSWORD`、`DB_APP_PASSWORD`、`APP_PORT`） | `ledger/` を足す。`.dockerignore` は変えない。`.env.example` に `DB_BACKUP_PASSWORD` |
| `PhotoMaintenance`（U2）、`SweepThrottle`（U5） | `PhotoMaintenance` は `@Scheduled(initialDelay = PT1M, fixedRate = PT24H)`。休止の旗を見ない | 休止の間は飛ばす（`reliability-design` の 4.5）。時計と起動で動く仕事の一覧を数えるテスト |
| `Bundling.bundle`（U7） | 事前の読み取り（`orders.listByShipDate`、`itemsOf`）が、`lane.run` の外（どの門も通らない）にある | 上の「U7 の予算の表の更新」 |

## 規模のデータ（`ScaleData`）への U8 のデータ

`scalability-design` の 2 のとおり。乱数を使わず、受注の番号から決める（いつ作っても同じ内容）。業務の部品を通さず、まとめて書く。ここでは、動かす場所の側で決めることだけを書く。

| 足すもの | 内容 | 目的 |
|---|---|---|
| 操作の記録 | 受注 1 件あたり 8 行、うち `personal_content` を持つ行 3 行（最悪の 8 行を測る列も用意する）。約 300,000 行 | 期限の消去の更新の経路、V8 の部分索引の作成と効き、控えの大きさ |
| 1,000 件の受注を持つ得意先 1 人、出荷前の受注を持つ得意先 1 人 | 前者は出荷済みが大半 | 消す取引の時間（NFR1.49）、`too-many-orders` の断り |
| 消した受注 | `anonymized_at` と、個人情報の 5 つが空の形（V5 の `CHECK` を満たす） | 5 年分の確かめ、`shop_order_unerased_*` の効き |
| 求めの記録 | `ledger/erasure/` に 100 件。**実コードの書き方（`LedgerFiles`）で作る**（手書きの形にしない）。測定用に 900 件を足して 1,000 件にする | 一覧と走査の時間（NFR1.54、NFR2.31） |
| 控え | `backups/` に 40 個。実際の `pg_dump` で 1 つ作り、名前と一覧の日付を替えてコピーする | 走査と消去の時間、容量 |
| 期限が過ぎた受注 36,500 件 | 導入の日にたまった形（別の組み方。測定のときだけ） | 区切りの件数（250、500、1,000）の測定（NFR1.50）、1 日 1 回の処理の「たまった日」（NFR1.57） |
| 5 年分（`ScaleData.fiveYears`） | 受注 182,500 件（うち消した約 146,000 件）、在庫の増減 約 1,825,000 行。測定のときだけ | 実行の計画（NFR1.51）、控えの大きさ（NFR2.30） |

- 作った件数は、件数の表（`COUNTS`）で確かめる。`check-orders` がずれ 0 を返すことを、作成の直後に確かめる（U7 と同じ完了条件。**消した受注があっても、使用予定の整合は保たれる**）。確認用の番号（`CHECK-`）の受注は使わない。
- **U7 の規模のデータの変更（今日の受付済みを 200 件にする、使用予定を消す）は、そのまま使う**。U8 の足しが、U3 から U7 の測定の入力を変えないことを、`perfTest -Punit=u1` から `u8` を動かして確かめる（`cicd-pipeline.md`）。
- `ScaleData` が作る `ledger/` と `backups/` は、測定用の別のディレクトリ（テストの一時の場所）で、PC の `ledger/`、`backups/` には触れない。

## 既存テストの期待値の更新（番号 8 を足す変更）

| テスト | 今の期待 | 変更後 | 理由 |
|---|---|---|---|
| `SecondMigrationTest`（`migration.migrate()` の戻り） | 6 | 7 | 版 1 まで上げた後、V2 から V8 の 7 つが未適用 |
| `ThirdMigrationTest` | 5 | 6 | V3 から V8 の 6 つ |
| `FourthMigrationTest` | 4 | 5 | V4 から V8 の 5 つ |
| `FifthMigrationTest` | 3 | 4 | V5 から V8 の 4 つ |
| `SixthMigrationTest` | 2 | 3 | V6 から V8 の 3 つ |
| `SeventhMigrationTest` | 1 | 2 | V7 と V8 の 2 つ |
| `EighthMigrationTest`（新しい。`@Tag("u8")`） | — | 版 7 まで上げた後の `migrate()` が 1。続けて 0。**U7 の版の控え（V7 まで）を `pg_restore --clean` で戻してから、U8 の移行を行う**（V8 の物が残ったまま履歴が 7 に戻る状態）。休止の行が残ったとき、その値のまま。使い手の作成が 2 回目で重ならない | V8 だけが未適用。何度行っても同じ形（NFR14.11） |
| `DatabaseSchemaTest` の表の一覧 | 23 表 | **24 表**（`service_state`） | 表を 1 つ足す |
| `DatabaseSchemaTest` の `migrate()` が正の数 | 正 | 変えない | |

### 移行の置き換えの値（`DB_BACKUP_PASSWORD`）が届く道（レビュー R-01）

V8 の `afterMigrate.sql` は、置き換えの値 `backupPassword` が `[0-9a-f]{48}` でなければ移行を失敗にする。実物の `DatabaseMigration` は `DataSource` だけを受け取る（`new DatabaseMigration(ds)`）ので、値を渡す道を足す。

| 対象 | 変更 |
|---|---|
| `DatabaseMigration`（`bouquet.shared.database`） | コンストラクタを 2 つにする: `DatabaseMigration(DataSource)`（値なし。`verify()`、`countPending()` 用。置き換えの値は渡さない）と `DatabaseMigration(DataSource, String backupPassword)`（`migrate()` 用。Flyway の `placeholders` に `backupPassword` を渡す）。値なしで `migrate()` を呼ぶと、**明示の例外**（「DB_BACKUP_PASSWORD がありません」）にする（黙って空のパスワードを設定しない）。`afterMigrate.sql` は `${backupPassword}` を使い、形の確かめは移行の前に Java で行う（失敗の文に値を出さない） |
| `CommandActions`（`migrate`） | `migrate` 命令は環境の `DB_BACKUP_PASSWORD` を読み、2 引数のコンストラクタで渡す。`migrate --pending`（`countPending`）と、仕組み（`app`）の起動時の `verify()` は値なしのまま（**値を渡さない呼び方は影響を受けない**） |
| `TestDatabase`（`migrated()`、`separateContainer()`、`durable()`） | 既存の `OWNER_PASSWORD`、`APP_PASSWORD` と同じ作り方で、`BACKUP_PASSWORD`（`SecureRandom` の 24 バイトを 16 進数 48 文字にしたもの。固定の値は書かない）を持ち、3 つの `migrate()` に渡す。`bouquet_backup` でログインするテスト用の口（`backupDataSource()`）を足す |
| 9 つのテスト（`SecondMigrationTest` から `SeventhMigrationTest`、`DatabaseSchemaTest`、`FourthMigrationTest` の補助の呼び出しほか） | `new DatabaseMigration(target.ownerDataSource())` を `new DatabaseMigration(target.ownerDataSource(), target.backupPassword())` に替える（`verify()` に使う `new DatabaseMigration(target.appDataSource())` は変えない）。`target` は `TestDatabase` の別の入れ物（`separateContainer()` ほか）でも同じ値を返す |
| `BundlingPerformance`（`src/perfTest`。561 行付近）と、ほかの `perfTest` が移行を直接呼ぶ箇所 | 同じく 2 引数にし、`TestDatabase` の値を使う。**`perfTest` の源に `TestDatabase` がなければ、同じ作り方の小さな補助を足す** |
| 確かめ | `EighthMigrationTest` に、値なしの `migrate()` が明示の例外、形の悪い値で移行が失敗し、`bouquet_backup` のパスワードが設定されない、を足す。実際の移行を通る統合テストと `perfTest` の全部が V8 の後も通ることを、`./gradlew verify` と `perfTest -Punit=u8` の前に、Code Generation の最初の手順（1）で確かめる |

**Code Generation の最初の手順（置き場所の測定の次）に含める。** 上の「移行の置き換えの値が届く道」と、次の期待値の更新を同じ変更で行う。忘れると、`./gradlew verify` が V8 を足した途端に 6 件失敗する（U6、U7 の同じ変更の前例）。

## 運用文書（`docs/operations.md`）の更新項目

Code Generation で書く。レビューで確かめる（`security-design` の 10、`logical-components` の 5 の 10）。

| 項目 | 内容 | 出どころ |
|---|---|---|
| 控えの手順 | 「写しを手で取る」の手の `pg_dump` を `./bouquet backup` に差し替える。名前、一覧、30 日の消去、`status` で見ること。写真は引き続き手で写す（写真は控えに入らない） | NFR9.15、NFR9.17、NFR9.20 |
| 控えが個人情報を含むこと | (1) 控えは個人情報を含み、この PC の持ち主だけが読める。(2) 個人情報を消した後も、**その前に取った控えには最長 30 日残る**。(3) 戻した後は、期限の消去と求めの消し直しがされる。(4) 外へ写した控えは、写した人が 30 日で消す（仕組みは確かめられない）。(5) ディスク全体の暗号化（FileVault）を前提にする | NFR4.17、確認の問い 3 |
| 戻す手順 | `restore`（指定 3 つとその危険、`--continue`、止まる場所と続き）、所要時間の実測値、戻す前の写し、戻した後に消し直しが動くこと、確かめ (a) から (f) の見方、U7 の 5 つの確かめ | NFR7.50、NFR9.18、NFR9.19 |
| 注文番号の重なり | 保存場所が読めない故障から別の控えで戻すと、控えの時点より後の番号が再び使われ得る（読める場合は防ぐ） | NFR7.51、確認の問い 2 |
| 求めの記録（`ledger/`） | 置き場所、消さないこと、壊れた求めの見方、`ledger/` が空のときの扱い、書けないとき（`ledger-unavailable`）の見方 | NFR7.45、NFR7.46、NFR9.21 |
| **1,000 件を超えた得意先を消す手順** | 画面からも命令からも消せない（`too-many-orders`）ので、持ち主が手で行う手順。測って 4 秒に収まる件数が 1,000 より大きければ、上限を上げる | NFR1.49（**Code Generation の項目**） |
| 休止の見方 | 503 の画面、印が残ったとき、`status` の「印がないまま休止しています」 | NFR7.49 |
| 1 日 1 回の処理 | 日本時間 2:00、追い付き、PC が止まっていたとき、`./bouquet daily`、警告 36 時間、遅れの許容（確認の問い 1） | NFR7.48、NFR10.40 |
| `status` の警告 | 10 の警告の一覧と、それぞれの対処（`monitoring-design.md`） | NFR10.39、NFR10.40 |
| 数え方 | 足した出来事の数え方（`monitoring-design.md` の「手順書に足す数え方」） | NFR10.35 から NFR10.38、NFR10.43 |
| 上げる | 最初の U8 への上げは、インターネットが要る、`.env` に 1 行足される、写しは持ち主の使い手、上げている間は画面が使えない、規模のデータで測った上げる時間 | NFR14.14、NFR14.15 |
| 戻す（U7 の版に） | 「U7 の版に戻したとき」の表（消す画面と 1 日 1 回の処理が無くなる、消した個人情報は戻らない、空の氏名と住所で動く）。`rollback-check` と `--force-rollback`。完全に戻す手順（5 つ） | NFR14.11、NFR14.12 |
| 入れ物の道具を新しくする | PGDG の鍵、大きな版の更新、`postgres` の大きな版を上げるときの見直し | NFR14.14 |
| 時刻の決め方 | 日本時間の扱い、入れ物の時刻帯に頼らないこと | NFR15.9 |
| 公開の前の見直し | 控えの暗号化、控えの保存先、役割、休止中の画面、求めの記録の置き場所、個人情報の閲覧の記録（`security-design` の 13）を、U5 から U7 の一覧に足す | NFR3.52、NFR4.17 |
| 容量 | 控えの合計 5 GB、空き 10 GB 未満で警告、5 年分に近づいたときの見直し | NFR2.30 |
| 古い手の写し | `manual-` の古い写しは、U8 の仕組みが触らない（消さない、戻す対象に出さない）。残すなら `bouquet-<日付>-<時刻>.dump` の名前に替えれば、30 日の対象と戻す対象になる。要らなければ、持ち主が消す。個人情報を含むことに注意 | 実物の確かめ。人の判断に挙げる |

## BR との対応（動かす場所の側で受け持つもの）

U8 の BR（BR45.1 から BR52.4）は、業務の規則で、多くはコードで満たす（`functional-spec` と `rules.md`）。ここでは、**動かす場所と手順で受け持つもの**を挙げる。

| BR | 動かす場所での受け持ち |
|---|---|
| BR45.1、BR45.2、BR45.3 | 1 日 1 回の処理の段 2（retention）。部分索引 2 つ（V8）。時計は日本時間（2:00）。版は進めない |
| BR46.1 から BR46.6 | 画面（S9）は社内の鎖の下。求めの門（`ErasureGate`、`ErasureQueue`）と待ちの予算。接続は「残りの 2 本」の側 |
| BR47.1 から BR47.4 | `ledger/`（PC のディレクトリ。0700、0600）。1 日 1 回の処理の段 1（resume-requests）と段 6（ledger-cleanup）。起動の確かめ（`ledger/.probe`） |
| BR48.1 から BR48.3 | `service_state`（V8）と `ledger/restore-marker.json`。`ServiceStateFilter`（共通の入口）。`/health/ready` の `UP suspended` |
| BR49.1、BR49.2 | `backups/`（0700、0600）、`bouquet_backup`、道具、1 日 1 回の処理の段 4、5。30 日の消去 |
| BR49.3 から BR49.6 | `./bouquet restore`（`restore` と `redo` の役目）。印、戻す前の写し、確かめ (a) から (f)、続き |
| BR50.1、BR50.2 | `DailyRunner`、勧告ロック、6 つの段。`./bouquet daily` |
| BR51.1、BR51.2 | 画面の表示（動かす場所に足すものはない） |
| BR52.1 から BR52.4 | 記録に出さないもの（`PrivacyLogTest` が `logs/`、`ledger/`、`backups/` の一覧、命令の出力を走査）。操作の記録（K3）の種類（K11 で登録） |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
|---|---|---|---|
| `ledger/`（求めの記録、印、1 日 1 回の処理の記録） | U8 | U8 | `privacy` の `LedgerFiles`、`RestoreMarkerStore`、`DailyRunStore` だけが書く。手元の命令（`restore`、`redo`、`ops`）は、印、求めの進み具合、1 日 1 回の処理の記録以外を書き換えない。業務データの控えと戻す手順の外 |
| `backups/` | U8 | U8 | 控えの作成（`BackupService`）と消去だけが書く。戻す手順は読む（と、戻す前の写しを作る）。`redo` は付けない |
| `service_state` と休止の旗 | U8（表。`accounts` が読み書き） | U1 から U8（すべての入口が、共通の入口の 1 か所で判定される） | 休止を始める、終えるのは `PrivacyProtection` だけ（ArchUnit で呼び元を制限）。`HealthProbe` は読む |
| 勧告ロック | U8 | U8 | 1 日 1 回の処理、控え、起動の続き、手元の命令 |
| `bouquet_backup` | U8 | U8 | 控えの作成だけ。読み取り専用 |
| `command` の集まり（3 本） | U8 | U1 から U8 の手元の命令（`check-orders`、`check-data`、`create-admin` ほか） | 命令の JVM だけ。仕組み（`app`）は使わない |
| 共通の門（8 席）、暦の門（6 席）、`StaffReadGate`（2 席）、結束の列 | U1、U5、U7 | U8 は通らない | U8 は在庫に触れない。**`StaffReadGate` を使わない**（U7 の注記「U8 が使う場合は、本人に相談してから足す」は、足さないことで守る） |
| 接続の組（主）20 本、残り 2 本 | U1 | U2 から U8 | U8 は短い取引 1 本（1 日 1 回の処理）と、求めの 2 席を足す。数え方は上の表 |
| 受注、得意先、操作の記録、下書き、ログインの状態の表 | U5、U1、U2 | U8 | U8 は、K8（`anonymizeOrders`、`listUnshippedOfCustomer`、`advanceOrderNumberTo`）、K9（`suspendCustomer`、`resumeCustomer`、`anonymizeCustomer`、`suspendService`、`resumeService`、`endAllSessions`）、K3（`anonymizeEntries`）の入口だけで書く。直接書かない |
| PostgreSQL と、表の変更の番号 | U1 | U2 から U8 | U8 は番号 8 を使う |
| 入れ物の道具（`pg_dump`、`pg_restore`） | U8 | U8 | 仕組みの入れ物と役目の入れ物（同じ入れ物）。`ProcessBuilder` の引数の並びだけで起動する |
| 入れ物のメモリ | U2 | U3 から U8 | 控えの作成の子プロセスの分は未測定（上げる案は本人に相談） |

## 人の判断（暫定で進めたもの）

調整役が、下の推奨の決めで先へ進めると決めた暫定の一覧。**最終の確認は事業責任者（オーナー）が行う**。各項目は、確定の前に変えても、影響の場所の直しだけで済むように作ってある。ほかの文書の「人の判断に挙げる」「本人に相談」は、この表の行を指す。

| # | 項目 | 暫定の決め | 根拠 | 確定する人とタイミング | 変えたときの影響の場所 |
|---|---|---|---|---|---|
| 1 | 日次処理の時刻と遅れの許容（確認の問い 1。a） | 日本時間 2:00。追い付きで、PC が止まっていた日は次の起動後 5 分以降。期限の消去の遅れは通常約 2 時間、1 日抜けて約 26 時間 | 業務時間外。`tech-stack-decisions.md` の暫定（a）。定数 1 か所 | 事業責任者。Code Generation の前（`DailySchedule` の定数を決める前） | `DailySchedule`、`monitoring-design.md` の SLO と警告、`docs/operations.md` の 1 行 |
| 2 | 注文番号の重なりの許容（確認の問い 2。a） | 保存場所が読めない故障から別の控えで戻すと、控えの後の番号が再び使われ得る。読める場合は防ぐ | 暫定（a）。手順書に明記 | 事業責任者。Code Generation の前 | `restore-import` の連番の扱い、`docs/operations.md` |
| 3 | 控えの暗号化と外への複写（確認の問い 3。b） | しない。FileVault を前提にし、外へ写すのは持ち主 | 暫定（b）。外への送信を足さない（NFR 6.8） | 事業責任者。公開の前の見直し | やらないこと、`docs/operations.md`、`security-design` の 13 |
| 4 | 確認の問い 4（a） | `tech-stack-decisions.md` の暫定のとおり | 同上 | 事業責任者。Code Generation の前 | `tech-stack-decisions.md` の該当行 |
| 5 | 警告の気づき方 | 自動通知なし。`./bouquet status` を週 1 回と `upgrade` の後に動かす（手順書）。S2 に出すかは後で | 外へ送らない。画面を足すと U5 から U7 の範囲を超える | 事業責任者。最初の運用の 1 か月後 | `docs/operations.md`、`monitoring-design.md` の Alerts、S2（足すなら U8 の画面の足し） |
| 6 | 古い `manual-*.dump` と一覧のない古い控え | 仕組みは触らない。名前を `bouquet-<日付>-<時刻>.dump` に替えれば 30 日の対象になる。要らなければ持ち主が消す | 持ち主が意図して残したものを黙って消さない | 事業責任者。最初の `upgrade` の前 | `docs/operations.md`、`BackupNames`（D21 の扱い） |
| 7 | `app` のメモリ | 1,536 MB のまま。測って足りなければ 1,792 MB | 子プロセスの分が未測定 | 事業責任者。控えの作成の最初の測定の後 | `compose.yaml`、`Deployment` の resource sizing |
| 8 | U7 のコードの変更（結束の事前の読み取りを列の中に入れる案） | 変えない。通しの負荷で 20 本に貼り付いたときだけ相談 | U7 の確認済みの範囲を壊さない | 事業責任者。通しの負荷の測定の後 | `Bundling.java`（U7）、接続の予算の表 |
| 9 | 1 人あたり受注 1,000 件の上限（nfr-design から持ち越し） | 1,000 件。測って 4 秒に収まる最大の件数に決め直す | NFR 1.49 | 事業責任者。消す取引の測定の後 | `ErasureLimits.MAX_ORDERS`、`docs/operations.md` の手の手順 |
| 10 | `--force-rollback` の名前 | 仮の名前。動作の記録 `rollback.forced` を残す | 意図しない強制を避ける長い名前 | 事業責任者（名前だけ）。Code Generation の前 | `bouquet`、`docs/operations.md`、`cicd-pipeline.md` の手順 11 |
| 11 | nfr-design から持ち越した 5 件 | (a) `operation_entry` の列の権限（要件の見落とし）は V8 に入れる。(b) `upgrade` と戻す前の写しは持ち主の使い手。(c) 戻す手順の終わりの順は表の再開と K3 を先、印、旗の順。(d) 消す操作の役割の限定はしない。5 件目の 1,000 件の上限は行 9 | `nfr-design/traceability.json` の deviations。いずれも設計で決めた形 | 事業責任者（(a)、(b)）、オーナー（(c)、(d)）。Code Generation の前 | V8、`BackupService`、`RestoreImport`、`PrivacyProtection`、`rules.md` |
| 12 | `ledger/` の置き場所の判定 | bind mount 既定。測定の結果で確定 | 耐久性を先に決める | 実装者が測定し、結果を事業責任者に知らせる。Code Generation の最初 | 「置き場所」の判定、NFR 1.48 の基準 |

## やらないこと

最初の版は、この PC の中だけで動かす。U5 から U7 の「やらないこと」（HTTPS と `Secure`、接続元ごとの回数の制限、メールアドレスの探り当て対策、自動の機械の防止、署名、保存時の暗号化、外への送信、リバースプロキシ、WAF、CDN、負荷の振り分け、ダッシュボード）は、そのまま引き継ぐ。U8 で足す「やらないこと」:

| やらないこと | 理由と、残るおそれ |
|---|---|
| 控えの暗号化、控えの外への自動の複写、別のディスクへの保存 | 確認の問い 3 の暫定。ディスク全体の暗号化（FileVault）を前提にし、外へ写すのは持ち主。**PC の故障で控えも失う**おそれが残る（公開の前の見直し。`security-design` の 13） |
| PC の定期の予約（cron、launchd）による控え | `tech-stack-decisions.md` の「選ばなかったもの」。仕組みの時計と追い付きで行う |
| 控えを作るための別の入れ物（常駐） | 役目の入れ物（`ops`）が、必要なときだけ 1 回動く |
| 名前付きの保存領域の `ledger/`（測定が失敗しない限り） | 上の「置き場所」の判定 |
| 控えを `CONCURRENTLY` や動かしたままの表の変更で作ること | Flyway は 1 つの取引で適用する。アプリを止めて上げる前提 |
| 自動の通知（メール、チャット、画面の知らせ）で警告を送ること | 外への送信を足さない（NFR6.8）。警告は `./bouquet status` と `logs/` で見る（`monitoring-design.md`。S2 に出すかは人の判断に挙げる） |
| 入れ物の道具の自動更新、PGDG の鍵の自動更新 | 配置の自動化に当たる（`team.md`）。手順書に更新の手順を書く |
| `manual-` で始まる古い手の写しの自動の消去、一覧づくり | 持ち主が意図して残したものを黙って消さない。手順書で案内（人の判断に挙げる） |
| 戻す手順の画面からの実行、消す操作の一括、役割の限定 | 戻す命令は手元の命令だけ（NFR3.46）。消す操作は 1 人ずつ。役割の限定は公開の前の見直し |
| `HealthProbe` に控えと求めの記録の確かめを足すこと | 控えの失敗と `ledger/` の失敗で、仕組みを「動いていない」とみなさない（NFR10.41）。`status` で見る |

## 未測定の値

次の値は、設計者の見積もりで、測っていない。Code Generation の最初の測定と、`perfTest -Punit=u8`、Build and Test で測り、違えば、その段で直す（目標は弱めない）。

- Docker Desktop の共有ディレクトリでの `force(true)` の時間と残り方、権限の報告、空きの報告、`nice`、`compose run` の `profiles`（置き場所の判定。上の「置き場所」）。
- 道具を入れた入れ物の大きさ（約 30 MB から 50 MB）、道具の取得の時間、`pg_dump --version` の出力の形。
- 控えの作成 1.5 から 3.5 分、控えの大きさ 50 MB から 150 MB（`zstd:1`）、`backups/` の合計 5 GB 以内。
- 戻す手順 約 6 分から約 33 分（`-j 2`。`-j 3` との比べを含む）、人の時間を含む合計。
- 1 日 1 回の処理 通常の日 約 2 分から 4 分、たまった日 約 3 分から 6 分。
- 区切りの件数（250、500、1,000。初期値 500）、区切りの取引の長さ。
- 接続の内訳（通常の最大 29、全部重ねた最悪 33）と、結束の事前の読み取りを含む「残り 2 本」の占有。
- V8 の索引の作成の時間（数秒から十数秒）。
- `app` のメモリの増え（控えの作成の子プロセス）。
- `container` の走りの時間（U7 の節に U8 の節が積み上がる）。
- 規模のデータの足しが、U3 から U7 の測定に与える影響。
- 時刻 2:00 の妥当さ、遅れの許容、注文番号の重なり、控えの暗号化、`manual-` の古い写し、警告の気づき方は、技術の未測定ではなく、事業責任者と本人に確かめる確認事項。
