# U1 のコードの計画

## Summary

- Builds: 社内のログイン、仕入先・単品・商品の登録と変更、日別の在庫予定の表、確認用のデータ、起動と版の命令、自動の確認
- Touches: 新しく作る `src/`、`build.gradle.kts`、`gradle/`、`compose.yaml`、`Dockerfile`、`bouquet`、`docs/operations.md`、`.github/workflows/verify.yml`。今あるファイルは `.gitignore` に 6 行足すだけ
- Tests: 約 130 件（小さなテスト約 70、本物の PostgreSQL とつないだテスト約 40、ブラウザを動かすテスト約 20）。失敗するテストを先に書く

もと: 同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/`、`contract-summary.md`（K1 から K5、K9、K11）、`unit-of-work-story-map.md`。

## 承認すると、この PC に入るもの

どれも公開元の公式の配布場所から取り込む。版は固定し、Gradle には取り込んだ部品の番号の一覧を残す。

| 種類 | 名前と版 | 使い道 |
|---|---|---|
| 組み立て | Gradle 9.9.4（公開されている確認用の番号と照らす） | 組み立てとテスト。プロジェクトに付属の命令を作る |
| 組み立ての部品 | Spring Boot 4.2.1、Spotless 8.12.0（google-java-format 2.0.0）、Error Prone 2.54.0 とその Gradle 用の部品 5.2.0、JaCoCo 0.8.16 | 起動できる形にする、整形、検査、割合 |
| 仕組みの部品 | Spring Boot のまとまり（web、security、thymeleaf、jdbc、flyway、actuator は使わない）、PostgreSQL の接続の部品 42.7.15、Flyway 12.11.0、BouncyCastle 1.87 | 画面、ログイン、保存、表の変更、パスワード |
| テストの部品 | JUnit 6.1.3、AssertJ 3.27.7、Testcontainers 2.0.5、ArchUnit 1.5.1、Playwright 1.66.1、axe-core の Playwright 用 4.14.1 | テスト |
| テスト用のブラウザ | Playwright 1.66.1 が指定する Chromium と WebKit。すでにこの PC にある版なら取り込まない | 端から端のテスト |
| 入れ物 | `postgres:18.7`、`eclipse-temurin:25-jre-noble`。どちらもこの PC にある | 保存場所、仕組み |

GitHub の自動の確認だけで使うもの: `actions/checkout`、`actions/setup-java`、`actions/upload-artifact`（版は SHA で固定）、Gitleaks 8.30.1、OSV-Scanner 2.8.0（公開元の配布物を、確認用の番号と照らす）。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| 前の版に戻すと、表の検査で起動しないおそれ | 起動のときは「コードにある変更がすべて済んでいるか」を見る。保存場所のほうが新しいのは許す。上げ戻しの確かめは、表の変更を 1 つ足した版と組で行う | 3、28 |
| 保存場所の 2 人の使い手の作り方 | 入れ物の最初の使い手を `bouquet_owner` とし、`DB_OWNER_PASSWORD` を渡す。最初の起動のときだけ動く処理が `bouquet_app` を作る。権限は、表を作る変更の中で表ごとに書く。Compose は、入れ物ごとに要る値だけを渡す | 3、27 |
| 命令がどちらの使い手で動くか | 表の変更と、確認用のデータを消す処理だけが `bouquet_owner`。管理者を作る、出し直す、確認用のデータを足すは `bouquet_app`。`add` の中の消す処理も `bouquet_owner` で動くため、確認用のデータの 2 つの命令は全体を `bouquet_owner` で動かす | 18、24 |
| 待つ時間の合計 | 同時の数の空き 5 秒、つなぎの空き 5 秒、行を待つ 5 秒で、最長 15 秒。ログインの空きも 5 秒待ち、超えたら BR1.7 の文を返す | 4、9 |
| 8080 番の空きの確かめ | `lsof` で、IPv4 と IPv6 の両方の待ち受けを見る | 27 |
| 入れ物の細部 | 保存場所の置き場所は `/var/lib/postgresql` に付け、名前をそのまま使う。動いているかの確かめは、仕組みの入れ物に入れる小さな Java の処理で行う。`logs/` は、命令を動かした人の番号で書く | 27 |
| GitHub の確認 | 全部の履歴を読む。push ごとに必ず動かし、飛ばさない | 29 |
| 見守りの数 | 見る数は 5 つ。失敗 0.3%、記録 800 MB で先に気づけるようにし、手順書に書く | 30 |
| パスワードの確かめの時間 | 1 回 100 から 300 ミリ秒 | 9 |
| 毎日の控えがない間 | U8 ができるまで、PC が壊れるとデータを失う。手で写しを取る方法を手順書に書く | 30 |

## 作り方の決まり

- パッケージの根は `bouquet`。下に `shared`、`staffweb`、`cli`、`accounts`、`catalog`、`stockplanning`、`operationlog` を置く。
- 手順の中では、振る舞い 1 つごとに「失敗するテスト、通すコード、整える」を繰り返す。層の単位の Red、Green、Refactor は、その繰り返しのまとめである。
- 失敗を見た命令の結果と、通った結果を、手順ごとに `tdd-evidence.md`（この計画と同じ場所）に残す。コミットは、`team.md` のとおり作業のまとまりで 1 つにするため、テストが先だったことはこの記録で示す。
- 画面の操作できる部品に `data-testid` を付ける。

## 手順

### 土台

- [x] Step 1: プロジェクトの形を作る。`settings.gradle.kts`、`build.gradle.kts`、Gradle の付属の命令、`src/main/java/bouquet/`、`application.yaml`、`.gitignore` への追加（`build/`、`.gradle/`、`.env`、`logs/`、`backups/`、`.bouquet/`）。（NFR13.3、NFR14.1）
- [x] Step 2: テストを動かせるようにする。`test`、`integrationTest`、`e2eTest`、`perfTest` を分け、整形、検査、割合（全体 80%、`bouquet.stockplanning.calculation` 95%）を付ける。空のテストで、`unit-test-instructions.md` の命令が動くことを確かめる。（NFR13.2、NFR13.3）

### 表と保存（データの形）

- [x] Step 3: Red。空の PostgreSQL 18 に表ができること、2 回続けても変わらないこと、コードにない新しい変更があっても起動できること、`bouquet_app` が `operation_entry` と `stock_change` を変えも消しもできず、表の形も変えられないこと、重なりと範囲の決まりが効くことのテストを書く。（NFR3.1、NFR9.3、NFR14.2、BR7.2）
- [x] Step 4: Green。表の変更を書く。列の意味は `entities.md` のとおりで、索引は `performance-design.md` による。つなぎ 20 本、待つ時間、同時の数 8 と 4、確かめ専用の 1 本も設定する。
  - `supplier`（supplier_id、name、contact、is_active、is_used、version、updated_by、updated_at）: US1.1、Supplier
  - `item`（item_code、name、supplier_id、shelf_life_days、lead_time_days、purchase_unit、is_active、is_used、version、updated_by、updated_at）: US1.2、Item
  - `product`（product_code、name、description、price_including_tax、photo、photo_description、is_active、is_used、version、updated_by、updated_at）: US1.3、Product
  - `product_recipe_line`（product_code、line_no、item_code、quantity）: US1.3、Product の RecipeLine。`line_no` は並び順のため
  - `staff_member`（staff_id、name、is_admin、password_proof、is_temporary、temporary_expires_at、failed_count、locked_until、is_active、version）: US2.2、US2.3、StaffMember
  - `login_session`（session_hash、account_kind、account_id、started_at、last_used_at）: US2.2、LoginSession
  - `stock_lot`（lot_id、item_code、arrival_date、expiry_date、received_quantity、remaining_quantity、origin、purchase_number、version）: US3.2、StockLot
  - `stock_change`（stock_change_id、lot_id、kind、quantity、quantity_before、quantity_after、business_date、order_number、staff_id、recorded_at）: US3.2、StockChange
  - `planned_use`（planned_use_id、order_number、item_code、ship_date、quantity）: US3.2、PlannedUse
  - `planned_arrival`（purchase_number、item_code、expected_arrival_date、quantity）: US3.2、PlannedArrival
  - `operation_entry`（entry_id、occurred_at、actor_kind、staff_id、operation_kind、target_kind、target_id、order_number、customer_id、content、personal_content、anonymized_at）: US9.1、OperationEntry
  - `health_probe`（id、checked_at）: NFR10.3。動いているかの確かめ専用の 1 行
- [x] Step 5: Refactor。名前と権限の書き方をそろえ、テストが通ったままであることを確かめる。

### 読み書き

- [x] Step 6: Red。まとめての確定と取り消し、断りの前に残す変更（BR3.14）、単品の行をコードの順に押さえること、版の比べ方、重なりの知らせ、今日以降だけを 4 回で読むこと、大きなまとまりの中からの読み取りのテストを書く。（NFR7.1、NFR7.2、NFR8.1、NFR1.3、BR1.4、BR1.5、BR1.8）
- [x] Step 7: Green。`shared` のまとめての確定と、4 つの部品の読み書きを作る。
- [x] Step 8: Refactor。同じ形の処理をまとめる。

### 業務の処理

- [x] Step 9: Red と Green。担当者とログイン。最初の管理者、出し直し、5 回で 15 分、8 時間、仮のパスワード、決め直し、Argon2id と同時の数 4。境目の時刻（ちょうど 15 分、24 時間、8 時間）を含める。（US2.3 の AC2.3.5、US2.2 の AC2.2.1 から AC2.2.3、BR3、NFR4.1、NFR5.1、NFR5.3）
- [x] Step 10: Refactor。担当者とログインを整える。
- [x] Step 11: Red と Green。操作の記録を足す。パスワードと連絡先の値が残らないことを含める。（US9.1、BR7）
- [x] Step 12: Refactor。操作の記録を整える。
- [x] Step 13: Red と Green。仕入先、単品、商品の登録、変更、一覧、使われた印。すべての誤りをまとめて返すこと、先の変更の知らせ、2 回押しを含める。（US1.1、US1.2、US1.3 の U1 の分、BR1、BR2、NFR8.1）
- [x] Step 14: Refactor。基本情報を整える。
- [x] Step 15: Red と Green。日別の在庫予定の計算だけの部分。もとの資料の表（AC3.2.1）と、`functional-spec.md` の 9 つの場合をそのままテストにする。（US3.2、BR5、NFR15.1）
- [x] Step 16: Refactor。計算を整え、行の 95% を確かめる。
- [x] Step 17: Red と Green。入荷分、使用予定、入荷予定の受け取りと、`getForecast`。（US3.2、AC3.2.2 の U1 の分、BR4、NFR7.2）
- [x] Step 18: Red と Green。確認用のデータを入れる、消す。（BR6）
- [x] Step 19: Refactor。在庫と予定を整える。

### 入口

- [x] Step 20: Red。宛先の名前、合言葉、ログインの要る入口、仮のパスワードの進み先、開こうとした画面の決まり、画面の守り、ログアウト、残り時間、`/health/live` と `/health/ready`、失敗の画面のテストを書く。許す 4 種類のほかは拒まれることを、全部の入口で調べる。（NFR3.1 から NFR3.6、NFR5.2、NFR6.1、NFR10.3、BR3.9）
- [x] Step 21: Green。関門と入口を作る。Cookie の名前は `bouquet_pure_staff` と `bouquet_pure_csrf` とする。
- [x] Step 22: Refactor。入口を整え、部品の頼り方のテスト（ArchUnit）を足す。
- [x] Step 23: Red と Green。動作の記録。1 行 1 件の形、問い合わせ番号、秘密の値が出ないこと、担当者は ID だけ。（NFR10.1、NFR10.2、NFR10.4 から NFR10.6、NFR4.2）
- [x] Step 24: Red と Green。命令の受け口（`migrate`、`create-admin`、`reset-admin-password`、`check-data add`、`check-data remove`）。失敗は 0 でない番号で終わる。（AC2.3.5、BR3.12、BR6）

### 画面

- [x] Step 25: Red。S1、S1-2、S8、S3-1、共通の枠、ページ分け、失敗の画面のテストを、Chromium と WebKit で書く。最初の管理者のログインから、単品の登録、在庫予定の表までを通す 1 本を含める。キーボードだけの操作、JavaScript なしの登録、axe、360 と 1,280 の幅、初めの表示 300 KB 以下も確かめる。（US1.1 から US1.3、US2.2、US3.2、NFR1.5、NFR11、NFR12、NFR15.2）
- [x] Step 26: Green と Refactor。Thymeleaf の画面、CSS、短い JavaScript（切れる前の知らせ、保存中の表示、構成の行）を作り、整える。

### 動かす場所と自動の確認

- [x] Step 27: `Dockerfile`、`compose.yaml`、`.env.example`、命令 `./bouquet` を作る。待ち受けが `127.0.0.1` だけであること、8080 番が使われているときに起動しないこと、`.env` の権限を、`./bouquet` のテストで確かめる。今動いている 8080 番の仕組みには触らず、テストでは空いている番号を使う。（NFR6.1、NFR4.3、NFR14.1、NFR14.3）
- [x] Step 28: 版を上げる、写しを取る、戻すを、表の変更を 1 つ足した試しの版と組で確かめる。試しの版と、試しに作ったデータと入れ物は消す。（NFR14.2、NFR9.1、NFR9.3）
- [x] Step 29: `.github/workflows/verify.yml` を作る。`verify`、`container`、`security` の 3 つを、`pure-aidlc` への push だけで動かす。（NFR4.3、NFR4.4、NFR13.3）
- [x] Step 30: `docs/operations.md` に、準備、起動、停止、版の上げ方、戻し方、手での写し、問い合わせ番号の探し方、見る数、毎日の控えがないことを書く。（NFR14）
- [x] Step 31: 規模のデータを別の保存場所に入れて、速さを測る。10 人の同時の利用、100 種 90 日、ログインを測り、結果をファイルに残す。（NFR1.1 から NFR1.4、NFR2.1 から NFR2.3）
- [x] Step 32: `./gradlew verify` を通し、対応表と作ったファイルの一覧を作る。（NFR13.1 から NFR13.3）

## 物語との対応

| 物語 | 手順 |
|---|---|
| US1.1、US1.2、US1.3（U1 の分） | 3、4、6、7、13、14、25、26 |
| US2.2（社内） | 9、10、20、21、25、26 |
| US2.3（AC2.3.5） | 9、24 |
| US3.2（U1 の分） | 15 から 19、25、26 |
| US9.1（記録を残す分） | 3、4、11、12 |

## この計画でしないこと

- 発注、注文、写真、停止と削除、担当者の登録、操作の記録を見る画面。後の単位が作る。
- コミットと push。①の確認と承認が終わってから行う。
- 今動いているほかの入れ物や仕組みを、止めたり変えたりすること。
- Safari と VoiceOver での手の確かめ。画面ができた後に、本人と相談して行う。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。\n- **Methodology evidence**: 進め方の聞き取りで、本人が TDD を選んだ。\n- コードの行の 80% 以上をテストで通す。\n- push の前に、手元で全部のテストを通す。push の後に、GitHub でも同じ確認（CI）を動かす。失敗したら、次の作業より先に直す。\n- 直接 push するため、`org.md` の既定である「取り込む前に CI を通す」は、上の進め方に置き換える。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:f7adf48ce95a9dd8780bf8f73f058509a4d3ccc61c6f294adfad5bc35b29d295",
  "contract_sha256": "sha256:ca3a36b042f1f7e400b0ce467cb0af203a0cd34e28deb804d42849147247c0b0"
}
```
