# コードの計画 - U9 在庫推移のグラフ

## Summary

- Builds: S-07（在庫推移）の表の下に、14 日分の在庫予定数の棒グラフ（SVG）を足す。縦の幅と目盛りを求める部品（`ChartScale`）、棒と目盛りと数値と日付の座標の一覧を作る部品（`StockChart`）、代わりの文章を作る部品（`ChartSummary`）、画面の部品（`ProjectionController`）の組み立て、テンプレート `projection.html` のグラフの部分、`app.css` のグラフのクラス。
- Touches: `apps/bouquet/`（`staffconsole` の部品とコントローラー、テンプレート `projection.html`、`static/app.css`、`build.gradle.kts` は変えない、`SpeedTest` に測定を 1 つ足す）、`docs/operation/bouquet/`（セットアップ手順書の速さの測定の節と `index.md` の `measureSpeed` の行）。
- Tests: およそ 35 個を足す。計算の単体テスト約 20（縦の幅 8、座標 6、代わりの文章 6）、画面の部品とデータベースのテスト約 6、構造のテスト 2、画面からの通しのテスト 7、速さの測定 1。今ある U1〜U8 のテストは、変えずに通す。

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの。`staffconsole` の 3 つの部品と、そのテストのクラス、画面からの通しのテストのクラス。新しい手順書は作らない |
| 新しいまとまり | なし |
| データベースの形の変更 | なし。表も手順（V8）も足さない |
| 今ある部品の直し（動作の変更） | `ProjectionController`：状態が `NORMAL` のときだけ、グラフ用の値を作ってモデルに足す。作れなかったときは、グラフ用の値を足さず、表は出し、想定外のエラーを記録する。`projection.html` に、表の下のグラフの部分を足す。`app.css` にクラスを足す。U6 の S-07 の動き（表、まとめ、案内、権限）は変えない |
| 認証・認可に関わる点 | なし。S-07 の入口の許可をそのまま通る。許可の表に行を足さない（BR39.6） |
| ライブラリ | 足さない。版も変えない。グラフはサーバーが書き出す SVG で、JavaScript を使わない |
| 表示の安全 | `style` 属性と `<style>` を使わない。SVG の要素と属性は、許した一覧（`svg`、`g`、`rect`、`line`、`text`）に限る。CSP は変えない（NFR5.50） |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

なし。グラフは U6 の結果（`ProjectionView` の `days` の日付と `balance`）から描きます。読み取りも書き込みも足しません（NFR1.44）。

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| staffconsole の部品 | `ChartScale`（縦の幅と目盛り）、`StockChart`（座標の一覧）、`ChartSummary`（代わりの文章）。入力だけで結果が決まる普通のクラスで、`java.*` と `projection.screen` の型だけを使う | なし |
| staffconsole の画面 | なし | `ProjectionController`（状態が `NORMAL` のときにグラフ用の値を作り、失敗したら記録して足さない。作る部分は、テストで差し替えられる形） |
| テンプレートと見た目 | なし | `templates/staff/projection.html`（表の下のグラフの部分。`th:each`、`th:attr`、`th:class`）、`static/app.css`（枠、棒、マイナスの棒、数値、日付、0 の線、目盛りのクラス） |
| 設定と手順 | なし | `docs/operation/bouquet/` のセットアップ手順書の「テストと速さの測定」の節と `index.md` の `measureSpeed` の行（グラフの行と測り方） |
| テスト | `src/test/java/com/bouquet/staffconsole/` に `ChartScaleTest`、`StockChartTest`、`ChartSummaryTest`、`ProjectionChartTest`（画面の部品とデータベース）。`src/e2eTest/java/com/bouquet/` に `StockChartScreenTest`（`@Tag("u9")`） | `SpeedTest`（`@Tag("speed")` の測定を 1 つ足す）、`ModuleBoundaryTest` または `SourceRulesTest`（部品の import の検査と、V8 のファイルがないことの検査を足す） |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml`、`build.gradle.kts` は変えません。

### 今あるテストの直し

- 今あるテストの期待値は変えません。S-07 の表のテスト（`ProjectionOpenTest`、`ProjectionScreenTest` など）が、グラフを足した状態でそのまま通ることを確かめます。
- テストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| NFR 設計のレビュー：失敗の起こし方 | `BrokenInsert` は表への追加を失敗させるだけで、グラフの値の作成には効かない。グラフ用の値を作る部分を、コンストラクターで渡す小さな関数にして、テストで例外を投げさせる。この継ぎ目は、コードの報告に書く |
| 許した属性の一覧 | `x`、`y`、`x1`、`y1`、`x2`、`y2`、`width`、`height`、`viewBox`、`text-anchor`、`class`、`role`、`aria-label`、`aria-hidden`、`focusable`。`title` は使わない |
| インフラ設計のレビュー：`-Punit` は `verifyAll` に効かない | U6 の S-07 のテストを変えずに通す確かめは、手元で `test e2eTest -Punit=u6` を 1 回動かして報告に載せる。CI は `verifyAll` を動かす |
| 速さの測定 | S-07 全体の既存の測定（U6）を、グラフを足した状態で再実行する。グラフ用の値を作る時間と、テンプレートが SVG を書き出す時間は、`SpeedTest` の新しいテストで、画面の外で測る。条件の値は U6 のとおり |
| マイナスの記号 | 表もグラフも U+2212 の「−」。表との一致は、文字を取り出して比べる |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 条件の値（カバレッジ 80%、複雑度 10、速さの目標など）は変えません。届かないときは、そのまま報告します。
- 計算は、部品の中だけに置きます。テンプレートは値を出すだけで、計算しません。
- グラフの文字は、日付、整数、固定の文言だけです。単品の名前、得意先の情報は入れません。
- ログに、グラフの値、日付、単品の名前を出しません。

## ステップ

### 準備

- [x] Step 1: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u9")` の付いたテストだけを動かすことを確かめる。U6 の S-07 のテストが `-Punit=u6` で動くことを確かめる

### 縦の幅と目盛り（業務の決まり）

- [x] Step 2 (Red): `ChartScale` のテスト。機能設計の 5 つの例（最大 35 最小 0 → 40/0/10、最大 40 最小 −6 → 40/−10/10、最大 4 最小 −6 → 4/−6/2、すべて 0 → 5/0/5、最大 −2 最小 −26 → 0/−30/10）。5 区間ちょうどと 6 区間になる境目。目盛りの数値が間隔の倍数であること
- [x] Step 3 (Green): `ChartScale` を作る。間隔の決め方は小さな関数に分ける

### 座標の一覧

- [x] Step 4 (Red): `StockChart` のテスト。14 日分の棒の位置と高さ、0 の線の位置、プラスの棒は 0 の線より上、マイナスの棒は下に伸びること、0 の棒の高さが 0 で数値が 0 の線の上にあること、14 日より少ない入力で崩れないこと、数値の文字にマイナスは U+2212 が付くこと、すべての文字が数字と日付と固定の文言だけであること
- [x] Step 5 (Green): `StockChart` を作る

### 代わりの文章

- [x] Step 6 (Red): `ChartSummary` のテスト。最も多い日（日付と数量）、不足する日が 0 日・1 日・3 日・4 日以上（「ほか N 日」）、不足の数量は絶対値（「6 本不足」）、最大がマイナス、すべて 0。同じ最大は最初の日
- [x] Step 7 (Green): `ChartSummary` を作る
- [x] Step 8 (Refactor): 重なりを除き、複雑度 10 以下を確かめる。3 つの部品が `java.*` と `projection.screen` の型だけを使うことを確かめる構造のテストを足す（NFR11.25）。V8 のファイルがないことの検査も足す

### 画面の部品

- [x] Step 9 (Red): `ProjectionController` の組み立てのテスト。状態が `NORMAL` のときだけグラフ用の値がモデルに入ること。`NO_ITEMS`、`NOT_COUNTED`、U6 の読み取りの失敗では入らないこと。グラフ用の値を作る部分が例外を投げたとき、グラフ用の値が入らず、表は出て、想定外のエラーが 1 行記録され、その行に値、日付、単品の名前が入っていないこと（NFR8.71、NFR10.24）。ログインなし、役割が合わない場合は U6 のとおり断られ、仕入スタッフと受注スタッフは同じ内容（BR39.6）
- [x] Step 10 (Green): 組み立てと、グラフ用の値を作る部分の継ぎ目を足す

### テンプレートと見た目

- [x] Step 11 (Red): 画面からの通しのテスト（`StockChartScreenTest`）。表の「在庫予定数」14 個の文字と、棒の数値 14 個の文字が一致する（NFR11.26）。不足の日があるデータで、マイナスの棒が 0 の線より下で、赤く、数値に「−」が付く（AC4.8.1、AC4.8.2）。SVG の要素と属性が許した一覧の中にあり、`style` 属性がない（NFR5.50）。ブラウザーで CSP 違反が 0 件で、棒が見える。画像の説明に最も多い日と不足する日が入っている（NFR2.31）。JavaScript を止めても出る（NFR2.32）。幅 1280 px で画面全体の横スクロールが出ず、14 本、数値、日付が見える。幅が狭いときは枠の中だけがスクロールし、キーボードで動かせる（NFR3.9）。axe の違反 0 件：不足の日あり、廃棄の日あり、どちらもなし、すべて 0、すべてマイナス、グラフを出さないとき（NFR2.29）
- [x] Step 12 (Green): `projection.html` のグラフの部分と、`app.css` のクラスを足す。許した一覧の外の要素と属性を使わない
- [x] Step 13 (Refactor): テンプレートの重なりを除し、境目の検査を通す

### 環境と手順書

- [x] Step 14: `SpeedTest` に、グラフ用の値を作る時間と SVG を書き出す時間を、画面の外で測るテストを足す（`@Tag("speed")`）。U6 の S-07 の測定（受注 9,000 件と数えた日が 14 日前の単品、受注 36,500 件と数えた日が 1 年前の単品）を、グラフを足した状態で再実行し、95 番目の値を出す。結果をコードの報告に書く（NFR1.44、NFR1.45）
- [x] Step 15: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。グラフの計算の部分の行カバレッジを記録する（目標 90%）
- [x] Step 16: U6 の S-07 のテストが変わらず通ることを、`test e2eTest -Punit=u6` で確かめ、結果を報告する。グラフの部分を外した状態で S-07 の表が出ること（戻し方）は、テンプレートを実際に外す代わりに、モデルに `chart` がない状態（グラフ用の値の作成が例外を投げる継ぎ目）で `projection.html` を実際に描くテスト（`ProjectionChartTest`）で確かめた。表の 14 行が出て、グラフの部分は出ない
- [x] Step 17: セットアップ手順書の「テストと速さの測定」の節と、`index.md` の `measureSpeed` の行に、グラフの行と測り方を短く足す。所要時間の目安は、測った値に直す
- [x] Step 18: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U9 の分） | ステップ |
| :--- | :--- | :--- |
| US4.8 在庫推移をグラフで見る | AC4.8.1、AC4.8.2 | 2〜13 |

Step 14〜18 は、上のストーリーを、今あるデータと環境で使えるようにするためのものです（NFR1.44〜NFR1.46、NFR11.25、NFR11.26）。

## この計画に入れないもの

- グラフの操作（拡大、日付の選択、ポップアップの説明）。US4.8 の範囲外
- 14 日より長い期間、複数の単品の重ね表示、画像や表計算の書き出し
- 在庫の値の再計算や、U6 の入口と計算の変更
- 20 人の負荷テスト（Build and Test で U6 と合わせて 1 回）
- push、Pull Request、マージ。オーナーの評価が終わってから、オーナーと決めます。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "失敗するテストを 1 つ書いて失敗を確認し、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "brownfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra`, `classic` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 失敗するテストを 1 つ書いて失敗を確認し、そのテストを通す最小限の実装を書き、テストが通る状態でリファクタリングする。\n- **Methodology evidence**: `CLAUDE.md` の TDD の三原則と、開発体制についてのオーナーの回答に基づきます。\n- テストの量は Standard を下限にします。本番で使う機能は、これより減らしません。\n- 全体の行カバレッジは 80% 以上を必須にします。在庫推移などの業務ルールの部分は 90% を目標にします。目標に届かなくても、マージは止めません。\n- E2E テスト（画面から通しで動かすテスト）は、Bolt ごとに主要な流れを 1〜数本作ります。すべての受入条件を E2E で確かめることはしません。\n- `main` に入れる前に、CI でビルド、lint、すべてのテストを実行します。1 つでも失敗したら入れません。\n- テストフレームワークは、技術スタック選定で決めます。"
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
    "runner_step": "Verify the existing test runner/configuration and record the exact unit-scoped command.",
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
      "Verify the existing test runner/configuration and record the exact unit-scoped command.",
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
  "input_sha256": "sha256:c07707abe073f8a81b5dcc9f438ed70970540e8efa8bb806f3b9c226bf0935d4",
  "contract_sha256": "sha256:2d6fd39b58a963f70bcd67a3095ce8c0360856fbc151be80a7b95c6f07707cdf"
}
```

## Sources

- `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/` のすべての文書
- `inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`、`inception/units-generation/unit-of-work.md`
- `inception/requirements-analysis/requirements.md`
- `construction/u8-phone-order/code-generation/code-generation-plan.md`（形の参考）
