## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/infrastructure-design/infrastructure-specification.md > 表の変更（番号 8）の「パスワードの設定」行、既存テストの期待値の更新 | V8 の `afterMigrate.sql` は、環境の `DB_BACKUP_PASSWORD` が `[0-9a-f]{48}` でなければ移行を失敗にする。しかし実コードの `DatabaseMigration` は `DataSource` だけを受け取る作りで、置き換えの値を渡す口がない。さらに `TestDatabase.migrated()`、`separateContainer()`、`durable()` と 9 つのテスト、`BundlingPerformance` は環境の値を持たず、この移行を直接呼ぶ。設計どおりに足すと、`SecondMigrationTest` から `SeventhMigrationTest`、`DatabaseSchemaTest` だけでなく、移行を通る統合テストと速さのテストの全部が V8 を足した途端に失敗する。「既存テストの期待値の更新」の表には、期待値 +1 と表の一覧だけが載っていて、この破れは載っていない | `DatabaseMigration` の作り方（置き換えの値を受け取るコンストラクタか引数。`migrate` 命令が環境から渡す形）と、`TestDatabase`（ランダムな値の渡し方。既存の `OWNER_PASSWORD`、`APP_PASSWORD` と同じ作り方）、`BundlingPerformance` への足しを、「既存テストの期待値の更新」の表と Code Generation の最初の手順に入れる。値を渡さない呼び方（`migrate --pending` と `countPending`）は影響を受けないことも 1 行書く | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/infrastructure-design/infrastructure-specification.md > 運用文書の更新項目の「古い手の写し」「1,000 件を超えた得意先を消す手順」、やらないこと、実態として memory.md が空 | 人の判断に残す項目（警告の気づき方、古い手の写し、`app` のメモリ、U7 のコード変更の相談、nfr-design から持ち越した 1,000 件の上限、`--force-rollback` の名前、時刻 2:00、控えの暗号化）が、各表の中に「人の判断に挙げる」「本人に相談」「仮」と散らばるだけで、承認の場で 1 か所にまとまって見える形になっていない。「人の判断に挙げる」という書き方が指す一覧がこの成果物の中にない。`infrastructure-design/memory.md` も空の雛形のまま。1,000 件の上限は、運用文書の項目と「測って決める」の 1 文だけで、残る判断として書かれていない。`--force-rollback` が仮の名前であることも `rollback` の表の 1 か所だけにある | 成果物の中（`infrastructure-specification.md` の末尾などに「人の判断（暫定で進めたもの）」の節）に、各項目の暫定の決め、その根拠、確定する人とタイミング、変えたときの影響の場所を 1 つの表で並べる。nfr-design から持ち越した 1,000 件の上限の判断も入れる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/infrastructure-design/infrastructure-specification.md > 入れ物の道具の「取りに行く先」と形の例 | 本文は「署名の鍵の指紋を `RUN` の中で照合する」と書くが、形の例には照合がなく、`curl` と `gnupg` を入れたまま最後の段に残す。入れ物の大きさの見積もり（30 から 50 MB）にも、この 2 つの分が入っていない。実行時は管理者でなく読み取り専用の入れ物だが、不要な道具が残る | 形の例に指紋の照合を入れる（値は Code Generation で写す）。鍵の取得だけ別の段で行い、最後の段へは鍵のファイルだけ持ち込むか、同じ `RUN` で `apt-get purge` する案を選ぶ。大きさの見積もりを、残すものに合わせて直す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/infrastructure-design/infrastructure-specification.md > 戻し方は 2 つ、人が使う命令の `rollback` | 実コードの `rollback` は、先に `APP_VERSION` を戻し先の版に替えてから `launch` する。`rollback-check` は U8 の入れ物にしかない命令なので、版を替える前の今の版で動かさなければならない。設計はこの順を書いていない。順を誤ると、U7 の入れ物には `rollback-check` がなく、確かめが飛ばされて印があっても戻ってしまう | `rollback` の手順に「`APP_VERSION` を替える前に、今の版で `rollback-check` を動かす」と明記し、入れ物の確かめの手順 11 に、この順が守られていることの確かめを足す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/infrastructure-design/infrastructure-specification.md > 入れ物の役目（`ops` の行）、BR との対応の NFR3.51 | `ops` は `DB_OWNER_PASSWORD`、`DB_APP_PASSWORD`、`DB_BACKUP_PASSWORD` を 3 つとも持つ。`./bouquet daily`（`bouquet_app` で動く）も同じ入れ物なので、持ち主の資格が環境に入る。「毎日動く仕組みに持ち主の資格を持たせない」（NFR 3.51）は仕組み自身（`app`）についての決めで守られているが、手で動かす `daily` では環境に持ち主の資格がある | 手で動かす `daily` と `backup --kind upgrade` で、環境の値を分ける（`./bouquet` が命令ごとに必要な値だけを `-e` で渡す）か、逸脱として `traceability.json` の deviations に 1 行足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/infrastructure-design/infrastructure-specification.md > 同時の門と接続の「残り 2 本」 | 残り 2 本を、U5 の履歴、下書き、S6、S9、U6 の読み書き、`StaffReadGate`（最大 2）、結束の事前の読み取り（最大 10 同時）、`ErasureGate`（2 席）が取り合う。席の合計だけで 2 本を超え、最悪の重なりでは求めが接続待ちで断られる。断られるだけで壊れず、退き道 (a) から (e) と通しの負荷の記録があるので、致命ではないが、U7 の見積もり（3 本）から 1 本減って余裕が薄い | 通しの負荷で記録する「最大の使用中の本数」に、求めの門の拒み（`connection` の原因）の数を足し、20 本に貼り付いたときに退き道 (c) へ進む条件を数で書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール | このステージには定義なし。実行していない | 実コード（`compose.yaml`、`Dockerfile`、`bouquet`、`DatabaseMigration`、`afterMigrate.sql`、`TestDatabase`、`verify.yml`、`backups/` の権限）と手で突き合わせた。`traceability.json` の coverage は 77 件すべて OK |

**実現可能性の確かめ（実コードとの突き合わせ。いずれも設計と合った）**

- compose の役目: `x-app` の `<<` は `volumes` を置き換えるので、`ops`、`restore`、`redo` で別の `volumes` を書く形は成り立つ。`compose run` の名指しは `profiles` を有効にする（測定 (7) で確かめる設計）。`${DB_BACKUP_PASSWORD:-}` で U7 の `.env` を壊さない点も妥当。
- bind mount: `backups/` は実物が 0755 で、`load_settings` が `chmod 700` する設計は実態と合う。`ledger/` の耐久性は、置き場所の判定を Code Generation の最初の測定に置き、失敗したときの退き道（名前付きの保存領域）まで書いてあり、測らずに決めていない。
- `postgresql-client-18`: 土台が noble で、`USER` の前に `RUN` を置く位置と、`.dockerignore` が許可式で `backups/`、`ledger/` を入れない点は実物と合う。外へ出るのは入れ物を作るときだけで、`team.md` の「手元の PC だけ」と矛盾しない。取れないときは `upgrade` の段 2（表にも仕組みにも触れる前）で止まり、現行の `build_version` の失敗の扱いと同じ位置に収まる。
- V8 とロール: `DatabaseMigration` の `*:future`、`bouquet_owner` が `POSTGRES_USER` であること、`01-create-app-user.sh` が `PUBLIC` の `CONNECT` を外すこと（`CONNECT` の明示が要る）は、実物と合う。何度行っても同じ形の理由（`pg_restore --clean` の後で履歴だけ 7 に戻る）も妥当。
- 接続の見積もり: 29、33、26 の算数は合う。`command` の 3 本は、実コードで `checkSchema` が真の命令が `main` の 20 本を作る問題を直す。
- `upgrade` の流れ: 写しを持ち主の使い手で取る（`bouquet_backup` がまだない）、軽い主クラスで表の版の確かめを使わない、の 2 点は整合する。U7 の `infrastructure-specification` の予算（17 本、残り 3 本）からの数え直しと、U7 のコードを変えない扱い（R-08）も整合する。
- テストと CI: `UNIT7=514fba7` が `git log` に実在する。U7 の節の `copy_sources` を `copy_sources_of "$UNIT7"` に切り替える理由（`*:future` は未来の版だけを許す）は、実コードの `ignoreMigrationPatterns` と合う。`verify.yml` を変えない方針も、`container` job が `docker/test/bouquet-test.sh` を動かす実物と合う。

### Summary

動かす場所の設計は、実コードとの突き合わせで大きな破れがなく、前 Unit（U7）の予算と前例に整合し、手元の PC だけの前提も守っている。承認の前に直したい点は 2 つ。移行の置き換えの値（`DB_BACKUP_PASSWORD`）が `DatabaseMigration` とテストの土台に届く道が設計にないこと（既存の移行テストが広く落ちる）。人の判断として残すべき暫定が、承認の場で 1 か所に見えない形で散らばっていること。Major は 2 件で上限内なので READY とするが、この 2 点は承認の前に反映するのが望ましい。
