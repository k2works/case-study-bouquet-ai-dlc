# U3 のコードの計画

## Summary

- Builds: 使い始めの在庫の登録、廃棄の記録、在庫数の修正、廃棄率の集計、不足の一覧と試算、在庫予定の画面（一覧と単品の日別）、今日の作業の画面
- Touches: `src/` の stockplanning（計算の部分を含む）、staffweb と画面、操作の記録の種類 3 つ、表の変更 1 つ（番号 3）、`docker/test/`、`docs/operations.md`、`contract-summary.md` に追加
- Tests: 約 120 件を足す（小さなテスト約 40、本物の PostgreSQL とつないだテスト約 55、ブラウザを動かすテスト約 25）。失敗するテストを先に書く
- Adds: 1 つ（`stock_change.submission_key`）。要件が求めた二重の送信の防ぎ方（NFR7.8）の保存先で、`## Assumptions` に書く

もと: 同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/`、`contract-summary.md`（K5、K6、K10）、`unit-of-work-story-map.md`。

## 承認すると、この PC に入るもの

新しく取り込む部品はない。テスト用の入れ物とブラウザは、Unit ① で入れたものを使う。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| 戻した後の U2 の版が、番号 3 の列と、廃棄、修正の増減の行を見ても動くか | 入れ物の段で、戻した直後の起動と、廃棄、修正の行がある状態の在庫予定の表示を確かめる。動かなければ、番号 3 を戻せる形にするかを本人に相談する | 4、21 |
| 並べる数の上限 4 と文の時間切れ 1.5 秒の場所 | 今日の作業の部品だけが持つ専用の実行の枠（4 本）と、読み込みの取引の中の `SET LOCAL statement_timeout`。接続の組の大きさは、`application.yml` の値を読み、`code-summary.md` に書く | 17、23 |
| 送信の印の「空」の意味 | NULL とする。空の文字列は入口で NULL に直す | 4、13 |
| 全体 80%、計算の部分 95% | `./gradlew verify` が見る。計算の部分は `stockplanning/calculation` | 24 |
| 契約の書き足し | K5 に `listShortages` と `simulate` の形、K6、K10 の使い方を確かめ、足りない名前は `contract-summary.md` に書く。今ある名前と意味は変えない | 1 |

## 作り方の決まり

- Unit ①、② の決まり（パッケージ、`data-testid`、1 つの振る舞いごとに、失敗するテスト、通すコード、整える）を守る。
- Unit ①、② のテストは、通したままにする。業務の決まりが変わったために直すテストは、どれをなぜ直したかを `tdd-evidence.md`（この計画と同じ場所）に書く。期待を緩めるためには直さない。
- 失敗を見た結果と、通った結果を、手順ごとに `tdd-evidence.md` に残す。
- 保存を知らない計算の部分（`stockplanning/calculation`）は、保存と画面の部品を使わない（ArchUnit が守る）。

## 手順

### 土台

- [x] Step 1: `contract-summary.md` の K5（`listShortages`、`simulate`、使い始めの登録）、K6、K10 の形を確かめ、足りない名前と、`submissionKey` の引数を書き足す。後の手順で使う骨組みを置く。（BR13、BR17、NFR7.8）
- [x] Step 2: `u3` の印（`@Tag("u3")`）を付けたテストが 1 件動くことを確かめ、`unit-test-instructions.md` の命令を使えるようにする。（NFR13.5）

### 表と保存（データの形）

- [x] Step 3: Red。U1、U2 の表とデータに番号 3 の変更を当てられること、2 回続けても変わらないこと、送信の印が空でもよく、空でないものだけ一意であること、U2 までの増減の行が印なしのまま残ること、期間の絞り込みが索引を使うこと（実行の計画）、`bouquet_app` の権限のテストを書く。（NFR7.8、NFR2.8、NFR14.6）
- [x] Step 4: Green。`V3` の変更を書く。今ある列は変えない。
  - `stock_change.submission_key`（空でもよい）と、空でないものだけの一意の索引: NFR7.8、StockChange
  - 入荷分の部分索引（残りが 1 以上、`(item_code, arrival_date)`）と、期限の索引（`expiry_date`、残りが 1 以上）: NFR2.8、NFR1.10、StockLot
  - 増減の索引（業務の日付、種類と業務の日付）: NFR2.8、NFR1.13、StockChange
- [x] Step 5: Refactor。名前と権限の書き方をそろえる。

### 読み書き

- [x] Step 6: Red、Green、Refactor。入荷分と増減の読み書き。単品ごとの残りのあるものの読み込み、版つきの更新（版が違えば何も変えない）、増減の追加（印つき）、期間と種類での増減の集計、入荷分と増減の合計の一致を含める。（BR14.3、BR15.5、BR15.6、BR16、NFR7.6、NFR7.7、NFR9.9）

### 計算（保存を知らない部分）

- [x] Step 7: Red、Green、Refactor。不足、発注の最終日、間に合うか、廃棄の見込み、期限切れの本数、廃棄率の計算。境目（0 本、期限の当日、リードタイムちょうど）を含める。計算の部分の行の通過を 95% 以上にする。（BR17.1 から BR17.3、BR16.1 から BR16.4、BR19.1 から BR19.4、NFR13.5）

### 業務の処理

- [x] Step 8: Red と Green。使い始めの在庫の登録（1 回に 1 単品、日本時間の日付、増減 1 件）。（US1.5、BR13.1 から BR13.3）
- [x] Step 9: Red と Green。廃棄の記録。理由は傷みと数え違いだけ、残りより多い本数と 0 本の断り、取り消しがないこと、期限が来た入荷分の一覧。（US8.1、BR14.1 から BR14.4）
- [x] Step 10: Red と Green。在庫数の修正。増やせる理由と、傷みで増やせないこと、本数が変わらない修正の断り、2 人の同時の修正で後の人が断られること。（US4.6、BR15.1 から BR15.6）
- [x] Step 11: Red と Green。廃棄率の集計（期間の両端の日を含む、日本時間の境目）。（US8.2、BR16、NFR15.4）
- [x] Step 12: Red と Green。`listShortages`、`simulate`。読んだ予定の上に重ねるだけで書かないこと、`getForecast` と同じ計算であること。（BR17.4、BR17.5、NFR1.14）
- [x] Step 13: Red と Green。送信の印の二重の防ぎ方。同じ印の 2 回目は何も変えず「すでに記録しました」、同時の 2 つは片方だけが通ること、廃棄を同じ入荷分に 50 回同時に送って残りが負にならないこと。（NFR7.7、NFR7.8）
- [x] Step 14: Refactor。3 つの操作に共通の処理（入口の確かめ、取引、操作の記録）を整える。

### 入口

- [x] Step 15: Red。在庫予定、今日の作業、廃棄、修正、廃棄率、使い始めの登録のすべての入口が、ログインなしと得意先の ID で使えず、どの社内の担当者でも使えることのテストを書く。本数、理由、日数、日付、期間の範囲外と型違いの送信が拒まれることも含める。（NFR3.13 から NFR3.15、Q5）
- [x] Step 16: Red と Green。操作の種類の名前 3 つの登録、動作の記録の 3 つの出来事（`todo.source-failed`、`stock.rejected`、`stock.duplicate-submission`）。個人の情報が出ないこと。（NFR4.8、NFR10.10、NFR10.11）
- [x] Step 17: Red と Green。今日の作業の部品。種類の登録、種類ごとに自分で計算して並べて読むこと、1.5 秒の打ち切り（専用の枠 4 本、`SET LOCAL statement_timeout`）、1 つの失敗でほかの種類が出ること、読み直し。入口とコントローラを作る。（US3.4、BR18、NFR1.11、NFR8.5、NFR2.9）

### 画面

- [x] Step 18: Red。S3、S3-1、S3-2、S3-3、S3-4、S2 のテストを、Chromium と WebKit で書く。確かめの小窓のキーボード、JavaScript なしの確かめの画面、axe、幅 768 と 1,280、文字と記号での区別を含める。（US3.1 から US3.4、US8.1、US8.2、US4.6、NFR11.6、NFR11.7、NFR12.4）
- [x] Step 19: Green。Thymeleaf の画面、CSS、短い JavaScript（U2 の小窓の部品を使う）を作る。
- [x] Step 20: Refactor。画面の共通の部品を整える。作った画面を自分で開いて見て、直す。

### 動かす場所、測定、文書

- [x] Step 21: `docker/test/bouquet-test.sh` に、U2 の版（コミット `5e7b334`）から U3 に上げる、戻す、もう一度上げること、戻した直後の起動、廃棄と修正の行がある状態の在庫予定の表示、控えと戻しの後の合計の一致を足す。（NFR14.6、NFR9.9）
- [x] Step 22: `docs/operations.md` に、廃棄と修正の画面の使い方、廃棄率の見方、二重の送信の出方、足した出来事の数え方、戻したときに変わることを書く。（NFR14）
- [x] Step 23: `ScaleData` に期限切れの入荷分、廃棄、修正を足し、S3、S2、廃棄と修正、集計、不足の一覧と試算を、50 人の負荷の中でも測り、結果をファイルに残す。超えたら直し、目標は変えない。（NFR1.10 から NFR1.15、NFR2.7）
- [x] Step 24: `./gradlew verify` と `docker/test/bouquet-test.sh` を通し、対応表、まとめ、作ったファイルの一覧を作る。（NFR13.5）

## Assumptions

- Step 4 の `stock_change.submission_key`: 二重の送信を防ぐ保存先が要る（NFR7.8）が、上流の要件は保存先の列まで決めていない。空でもよい列と、空でないものだけの一意の索引とする。戻しても U2 の版は列を見ずに動く（Step 21 で確かめる）。

## 物語との対応

| 物語 | 手順 |
|---|---|
| US1.5（使い始めの在庫） | 3、4、8、15、18 |
| US3.1（在庫予定の一覧） | 4、6、7、12、18、19 |
| US3.2（単品の日別） | 6、7、18、19 |
| US3.3（不足と試算） | 7、12、18、19 |
| US3.4（今日の作業） | 16、17、18、19 |
| US4.6（在庫数の修正） | 6、10、15、18、19 |
| US8.1（廃棄の記録） | 6、9、13、15、18、19 |
| US8.2（廃棄率） | 6、7、11、18、19 |

## この計画でしないこと

- 得意先の画面、発注、注文。後の単位が作る。U3 は、その単位が呼ぶ `listShortages`、`simulate`、今日の作業の種類の登録の口までを作る。
- 毎日の控えの自動化。U8 が作る。
- 今この PC で動いている仕組みと、そのデータを変えること。③を使い始めるときは、本人が `./bouquet upgrade` を動かす。
- コミットと push は、作ったものの見直しと確認が終わってから、`pure-aidlc` だけに行う（push は本人の指示まで行わない）。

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
