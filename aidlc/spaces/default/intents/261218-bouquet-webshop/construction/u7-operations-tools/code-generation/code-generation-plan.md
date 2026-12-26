# コードの計画 - U7 手順書の道具

## Summary

- Builds: アカウントと受注の運用の道具。Gradle のタスク 7 つ（スタッフの追加、停止、パスワードの再設定、得意先の本人の照合、会員の個人情報の消去、受注の個人情報の消去、消去の確かめ）。新しい `tool` のまとまり（画面のない入口）と、`accounts`、`ordering` の `parts` に足す道具だけの入口
- Touches: `apps/bouquet/`（`tool` が中心。accounts と ordering は `parts` の入口と、ロックと確かめの追加。`logback-spring.xml`、`build.gradle.kts`）、`docs/operation/bouquet/`（新しい 1 つの手順書と `index.md`）。データベースの手順は足さない（V8 は作らない）
- Tests: およそ 90 個を足す。部品とデータベースを使うテスト約 60、入口のテスト（同じプロセス）約 20、別のプロセス 1 本、構造のテスト 3、画面からの通しのテストは足さない。今ある U1〜U6 のテストも通し続ける

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの。手順書 `docs/operation/bouquet/アカウントと受注の運用手順書.md` を含む（Infrastructure Design の Q2） |
| 新しいまとまり | `com.bouquet.tool`。NFR Design の `logical-components.md` で承認済み。許す依存は `shared`、`accounts::parts`、`ordering::parts` だけ |
| データベースの形の変更 | なし。表も手順（V8）も足さない。道具は Flyway を動かさない |
| 今ある部品の直し（動作の変更） | ① `ordering`：受注の受け付けの保存に、会員の連絡先の行の共有ロックと、消去済みの会員を断る検査を足す（NFR7.5）。② `accounts`：ログインの状態を作る処理に、行の共有ロックと、有効・存在・保存用の値の確かめを足す（NFR4.16）。③ `accounts`：「@erased.invalid」で終わるメールアドレスを、登録とスタッフの追加で断る（BR33.3）。④ `accounts`：Argon2id の形でない保存用の値を「一致しない」にする（NFR4.17）。どれも、今のテストの期待値は変えず、足すテストで確かめる。構造の変更と動作の変更は別のコミットにする |
| 認証・認可に関わる点 | スタッフの追加、停止、パスワードの再設定は、アカウントの作成と変更です。画面からは使えず、道具（Gradle のタスク）からだけ使えます。パスワードは標準入力だけで受け取り、引数、環境変数、ログに出しません（NFR4.15、NFR6.20）。ここを承認の対象にします |
| ライブラリ | 足さない。版も変えない |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

なし。`tool` は表を持たず、`accounts` と `ordering` の `parts` の入口だけを呼びます（NFR11.19）。

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| tool（新規） | `package-info.java`（まとまりの宣言）、`ToolMain`（起動。起動の例外を 1 か所で受け、`結果: 故障`、終了の状態 2）、`ToolConfiguration`（走査の範囲、自動設定の除外）、操作ごとの処理（7 つ。引数と標準入力を確かめ、`parts` を呼ぶ）、標準入力の読み方、結果の行と終了の状態、ログの 1 行 | なし |
| accounts | `parts`：スタッフの追加、停止、パスワードの再設定、本人の照合、会員の消去、ログインの状態を切る、の入口。`internal`：停止、消去、再設定の業務ルール、「消去済み」の値、非 Argon2 の保存用の値 | `LoginSteps` などログインの状態を作る処理（共有ロックと確かめ）、`RegistrationSteps` と `EmailAddress`（`@erased.invalid` の検査） |
| ordering | `parts`：受注の消去、会員の受注の消去、残っていないことの確かめ、の入口（会員の消去の取引の持ち主）。`internal`：消去と確かめの業務ルール | 受注の受け付けの保存（共有ロックと、消去済みの断り） |
| shared | なし | なし（`EventLog` の項目は足さない） |
| 設定と手順 | `docs/operation/bouquet/アカウントと受注の運用手順書.md` | `build.gradle.kts`（タスク 7 つ、`-Punit=u7`、「すべて確かめる」の行、速さの測定）、`logback-spring.xml`（`tool` の節）、`docs/operation/bouquet/index.md` |
| テスト | U7 のテストのクラス。`src/test` の `tool`、`accounts`、`ordering` の下。速さを測る測定 | 下の「今あるテストの直し」 |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml` は変えません。

### 今あるテストの直し

- 境目の検査（まとまりどうしの呼び出しの決まり）に、`tool` を足します。
- U4 の受け付けのテストに、消去済みの会員の行を足します（期待値は変えません）。
- U2 のログインのテストに、停止、消去、再設定の直後の行を足します（期待値は変えません）。
- 上のほかのテストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| NFR 設計の 2 回目のレビューで出た点（`dev` プロファイル、待ちの秒数、起動の例外）は、レビューを受けていない | このコード生成のレビューで確かめる。接続先は `SPRING_PROFILES_ACTIVE=dev` で渡し、`tool` は `ToolMain` が足す |
| Infrastructure Design の指摘：`tool` のプロファイルが `logback-spring.xml` の判定に間に合うか（Minor） | 最初の道具のテスト（別のプロセス）で、ログが標準エラーに出て標準出力にないことを確かめる。間に合わないときは、`ToolMain` が起動の前にシステムの値で渡す形に直し、報告する |
| `-P` の名前と標準入力の行の順 | `infrastructure-design/infrastructure-specification.md` の「Gradle のタスクの入力」の表のとおり |
| 手順書の確かめ（AC5.3.1） | 最後のステップで、書いた人とは別の人（オーナー）が実機で動かす。確かめの記録の欄を空で用意し、結果はオーナーが埋める。埋まるまで、この項目は「未」と報告する |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 3 秒、待つ上限など）は変えません。届かないときは、そのまま報告します。
- 業務ルールは `parts` の入口の中に置き、`tool` は引数と入出力だけを受け持ちます。1 つの操作は 1 つの取引で、取引の持ち主は `parts` です。
- 同時の操作は、先の操作が待っていることをデータベースで確かめてから進めます。待つだけの処理は書きません。
- パスワード、氏名、電話番号、住所、メッセージは、出力、ログ、例外の文面に出しません。テストの例には、例用の値だけを使います。

## ステップ

### 準備

- [x] Step 1: 動作を変えない準備をする。`tool` のまとまりの宣言（`package-info.java`）と、境目の検査への登録を足す（構造の変更。NFR5.39、NFR11.19）
- [x] Step 2: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u7")` の付いたテストだけを動かすことを確かめる

### 今ある部品の直し（動作の変更）

- [x] Step 3 (Red): ログインの状態を作る処理が、停止、消去、再設定の直後には作らないこと。同時に停止とログインをしても、停止が先なら状態が残らないこと（NFR4.16、NFR8.58）
- [x] Step 4 (Green): ログインの状態を作る処理に、行の共有ロックと、有効・存在・保存用の値の確かめを足す。U2 のテストの期待値は変えない。別のコミットにする
- [x] Step 5 (Red): 消去済みの会員の連絡先では、受注を受け付けないこと。消去と受け付けが同時に来ても、受け付けた受注が消去の対象に入ること（NFR7.5）
- [x] Step 6 (Green): 受注の受け付けの保存に、会員の連絡先の共有ロックと、消去済みの断りを足す。U4 のテストの期待値は変えない
- [x] Step 7 (Red): 「@erased.invalid」で終わるメールアドレスを、登録とスタッフの追加で断ること（BR33.3）
- [x] Step 8 (Green): 検査を足す

### アカウントの操作（業務の決まり）

- [x] Step 9 (Red): スタッフの追加：重なったメールアドレス、短いパスワード、確認の不一致、役割なし、すべての誤りを返すこと（BR31.1、BR30.3）
- [x] Step 10 (Green): 追加の入口を作る。追加した人は、すぐログインでき、付けた役割の機能だけを使える
- [x] Step 11 (Red): スタッフの停止：停止、すでに停止している人（成功で変わらない）、最後の 1 人（LAST_ACTIVE_STAFF）、同時に 2 人の停止でも 0 人にならず、行き詰まらないこと、停止したスタッフのログインの状態が切れること（BR31.2、BR31.3、NFR5.40、NFR8.62）
- [x] Step 12 (Green): 停止の入口を作る。有効なスタッフの行を番号の小さい順にロックし、ロックの後に状態を読み直す
- [x] Step 13 (Red): パスワードの再設定：失敗の回数と 15 分の停止が戻ること、前のログインの状態が切れること、前のパスワードではログインできないこと、消去済みの会員は NOT_FOUND、停止したスタッフにも再設定できること（BR32.1、NFR8.58）
- [x] Step 14 (Green): 再設定の入口を作る
- [x] Step 15 (Red): 得意先の本人の照合：一致、一致しない（氏名の違い、電話番号の違い、登録なし、消した会員は同じ応答）、形の誤り（BR32.2、BR30.3）。登録済みの値を出力にもログにも出さないこと
- [x] Step 16 (Green): 照合の入口を作る。氏名は互換正規化、電話番号は数字だけにそろえて比べる
- [x] Step 17 (Refactor): 重なりを除き、複雑度 10 以下を確かめる

### 消去の操作（業務の決まり）

- [x] Step 18 (Red): 会員の消去：出荷日が今日以降の「受注済」があれば OPEN_ORDER_EXISTS で何も変えず、注文番号をすべて示すこと。なければ、会員と全受注の個人情報が「消去済み」、メールアドレスの形、非 Argon2 の値に置き換わり、金額、商品、日付、状態は残ること。ログインの状態とログインの失敗の記録が消えること。途中で失敗させて何も変わらないこと。2 回目は NOT_FOUND。時計を差し替えて「今日以降」の境目を確かめること（BR33.1〜BR33.3、NFR7.4、NFR8.59、NFR9.8）
- [x] Step 19 (Green): 消去の入口を作る。取引の持ち主は `ordering` の `parts`。会員の行をロックし、受注を探し、受注を置き換え、会員を置き換えて消す。順序は NFR 設計のとおり
- [x] Step 20 (Red): 受注の消去：対象（recipient、orderer、both）ごとの置き換え、会員の受注に orderer、both を指定すると断ること、受注済で出荷日が今日以降なら断ること、お届けメッセージの扱い（BR34.1、BR34.2）
- [x] Step 21 (Green): 受注の消去の入口を作る
- [x] Step 22 (Red): 消去の確かめ：消す前は残っている場所と項目の名前だけを返し、消した後は空であること。対象の既定（BR35.1）。値を返さないこと（NFR8.63）。受注 9,000 件の状態でも、命令の数が受注の数で増えないこと（NFR1.37）
- [x] Step 23 (Green): 確かめの入口を作る
- [x] Step 24 (Refactor): 重なりを除き、複雑度 10 以下を確かめる

### 道具の入口

- [x] Step 25 (Red): 入口のテスト（同じプロセス）を書く。標準入力と標準出力を差し替える
  - パスワード 2 行（一致、不一致）、氏名と電話番号の 2 行、1 行も読めないときの INVALID_INPUT（BR30.3）
  - 結果の行が最初に出ること（`結果: 成功`、`結果: 断り：理由`、`結果: 故障`）。未知の操作の名前、引数の数の誤りが INVALID_INPUT で、案内に値を書き写さないこと（NFR5.41、NFR8.60）
  - 出力とログに、パスワード、氏名、電話番号、住所、メッセージ、メールアドレスがないこと。一意の制約の違反でも、ログに値がないこと（NFR6.20、NFR6.21）
  - 1 行のログの形、想定外の故障のログ、断りが故障に入らないこと（NFR10.26〜NFR10.28）
- [x] Step 26 (Green): `ToolMain`、`ToolConfiguration`、操作ごとの処理、結果の行、ログの 1 行を作る。起動の例外は `ToolMain` の 1 か所で受ける
- [x] Step 27 (Red): 構造のテストと、別のプロセス 1 本のテストを書く。画面のアプリに `tool` の Bean がない。道具の入口に Web の Bean がない。別のプロセスで、結果の行が標準出力の最初に出て、ログが標準エラーに出ること、終了の状態、データベースに届かないときに 10 秒以内に `結果: 故障` が出ること（NFR5.39、NFR8.60、NFR8.61）
- [x] Step 28 (Green): `logback-spring.xml` に `tool` の節を足し、接続先の渡し方を整える。ログの出先が間に合わないときは、`ToolMain` が起動の前にシステムの値で渡す形に直して報告する
- [x] Step 29 (Refactor): 共通の部分をまとめ、境目の検査を通す

### 環境と手順書

- [x] Step 30: `build.gradle.kts` に、タスク 7 つ（`group = "bouquet"`、`standardInput`、環境変数は `SPRING_PROFILES_ACTIVE` と `BOUQUET_DB_PASSWORD` だけ）、`-Punit=u7`、「すべて確かめる」の行を足す。タスクの定義を確かめるテストを書く（Red、Green の順）
- [x] Step 31: 速さを測る測定を足す。温める 30 回のあと 100 回測り、受注 9,000 件で会員の消去と確かめ、スタッフの追加、パスワードの再設定を測る。受注 1,000 件の消去を 1 回動かし、消し残しがないことを確かめる。Gradle のタスクを 5 回動かして記録する（NFR1.37〜NFR1.39）
- [x] Step 32: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。続けて速さを測る（`measureSpeed`）。条件に届かないときは、値を変えずに報告する
- [x] Step 33: 手順書 `アカウントと受注の運用手順書.md` を書き、`index.md` の文書の一覧と運用コマンドの表に 7 つのタスクを足す。確かめの記録の欄は空で用意する（Infrastructure Design の手順書の節の表）
- [x] Step 34: 手順書のとおりに、作った人が 1 回動かして確かめる（AC5.3.1 の別の人の確かめの前の確認）。結果の行が読み取れること、表の形が古いときの動きを確かめる
- [x] Step 35: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U7 の分） | ステップ |
| :--- | :--- | :--- |
| US5.3 スタッフのアカウントを管理する | AC5.3.1〜AC5.3.5 | 3〜17、25〜34 |
| US5.4 個人情報を消去する | AC5.4.1〜AC5.4.3、AC3.4.7 の道具の分 | 5〜8、18〜24、25〜34 |

Step 30〜35 は、上のストーリーを、今あるデータと環境で使えるようにするためのものです（NFR1.37〜NFR1.39、NFR11.19〜NFR11.21）。

## この計画に入れないもの

- 画面からのアカウント管理、電話注文の登録の画面（U8）。電話注文の人の消去は、テスト用に用意した受注で確かめます（AC3.4.7）
- ステージングと本番で動かす手順（環境を決めるときに決める）
- 20 人の負荷テスト（画面がないため対象外）
- 再有効化（BR31 で決めない）
- push、Pull Request、マージ。オーナーの評価が終わってから、オーナーと決めます。

## Sources

- `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/` のすべての文書
- `inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`、`inception/units-generation/unit-of-work.md`
- `inception/requirements-analysis/requirements.md`
- `construction/u6-stock-projection/code-generation/code-generation-plan.md`（形の参考）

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
