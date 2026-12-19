# コードの計画 - U2 アカウントと役割

## Summary

- Builds: ログインの停止（5 回失敗で 15 分）、2 時間の期限と知らせ、ログアウト、会員登録の欄ごとの誤り、戻り先、役割で出し分けるメニューと S-13
- Touches: `apps/bouquet/`（accounts、shared、web、storefront、staffconsole が中心。catalog と ordering は入口の呼び方だけ）、データベースの手順 V4（表 1 個、項目 1 個、索引 2 個）、`docs/operation/bouquet/` の手順書（更新）
- Tests: およそ 150 個を足す。部品のテスト約 50、データベースを使うテスト約 75、画面からの通しのテスト約 25。U1 の 301 個も、すべて通し続ける

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの |
| データベースの形の変更 | 下の「データベースの変更」。NFR Design の Q3 で承認済みの内容 |
| ログインと許可の仕組み | Step 6〜14。作り方は `security-design.md` のとおり |
| ライブラリ | 足さない。版も変えない |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push と Pull Request は行わない |

## データベースの変更

`V4__login_protection.sql` を足します。V1〜V3 は書き換えません。どの項目も `entities.md` にあるものです。

| 対象 | 項目 | 決まり | 元 |
| :--- | :--- | :--- | :--- |
| `accounts.login_failure`（新しい表） | `account_kind`、`email_key`、`failed_count`、`last_failed_at`、`locked_until` | `account_kind` と `email_key` の組が主キー。種類は 2 つの値だけ。`email_key` は 64 文字。回数は 1〜5。`locked_until` は、回数が 5 のときだけあり、5 のときは必ずある | LoginFailure、BR9.1〜BR9.3、NFR1.10、NFR4.10 |
| `accounts.staff_member` | `active` | 空を許さない。決まった値は `true` | StaffMember.active、BR9.4、BR12.5 |
| 索引 | `login_failure(last_failed_at)`、`login_session(last_activity_at)` | なし | BR10.7、NFR6.9 |

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| shared | 段に分けた入口のための型 | `Entrance`、`RefusalReason`、`EventLog`、`FieldReason` |
| accounts | 失敗の記録の読み書き、アドレスを変える部品と鍵の設定、計算の数の上限、期限の決まり、ログインの段、ログアウト、掃除、C2 の 3 つの入口と、その答えの型 | `AccountsScreen`、`AccountsScreenService`、`AccountsPartsService`、`LoginSessionStore`、`PasswordHasher`、`EmailAddress`、`StaffMember`、`StaffSeeder` |
| catalog、ordering | なし | `CatalogScreenService`、`OrderingScreenService` の入口の呼び方 |
| web | `/session` と `/session/extend`、戻り先の型と作り直し、知らせの文章 | `AllowedAddresses`、`WebSecurityConfiguration`、`LoginCookies`、`Alert`、`package-info.java`（使える相手に accounts の画面用の入口を足す） |
| storefront | ログアウト、戻り先の一覧 | `CustomerLoginController`、`StorefrontPages`、`Visitor`、`BouquetChoice`（戻り先に置き換わるので、使わなくなれば消す）、ほかの画面の呼び方 |
| staffconsole | ログアウト、S-13、戻り先の一覧 | `StaffLoginController`、`StaffPages`、`StaffMenu`、`MenuItem`、ほかの画面の呼び方 |
| 画面の部品 | S-13 のテンプレート（今の `staff/unavailable.html` を仕上げる） | `web/parts.html`、2 つの枠、`register.html`、2 つの `login.html`、`app.js`、`app.css` |
| 設定と手順 | `V4__login_protection.sql` | `application.yml`、`application-dev.yml`、`application-test.yml`、`build.gradle.kts`、`apps/bouquet/.env.example`、`docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` |
| テスト | U2 のテストのクラス。`src/test` と `src/e2eTest` の、今あるまとまりの下 | U1 のテストのうち、決まりを改めたもの（`rules.md` の「U1 の決まりから改めるもの」） |

`.env.local` は、作業の中で開きません。リポジトリのいちばん上にある `.env.example` と、CI の設定、Compose の設定は変えません。

## 設計の点検で残った点の答え

動かす環境の設計の点検で出た小さい指摘 3 件は、コードで次のように決めます。

| 指摘 | 決めたこと |
| :--- | :--- |
| ログインの待つ時間の上限の設定がない | 段 1、段 3、掃除、会員登録の保存だけに、保存のまとまりの初めで上限を付ける。全体の接続の設定（`socketTimeout: 6`、`statement_timeout` 5 秒）は変えず、ほかの操作に影響させない。命令の合計は PostgreSQL の `transaction_timeout` を 1 秒に、答えないときは接続の待ち（`setNetworkTimeout`）を 3 秒にする。返した接続に上限が残らないことも、テストで確かめる |
| U1 の版に戻しても動く根拠 | `active` に決まった値 `true` を付けるので、項目を知らない U1 の版の登録も通る。V4 まで進んだデータベースで、V3 までしか知らない Flyway が止まらないことと、U1 の形の `insert` が通ることを、自動テストで確かめる |
| 手順書の書き換え | 「もうあるときは、何も変えません」を「足りない項目だけを足します」に直す。スタッフのパスワードの項目の説明も合わせる。`.env.local` の最後の行に改行がないときは、改行を足してから項目を足す |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- U1 のテストは、決まりを改めたものだけを直します。ほかのテストが失敗したら、テストではなくコードを直します。
- 画面の操作する部品には、テスト用の目印（`data-testid`）を付けます。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒、計算の上限 8 回など）は変えません。届かないときは、そのまま報告します。
- 時間の境目は、テスト用の時計を進めて確かめます。待つだけの処理は書きません。

## ステップ

### 準備

- [x] Step 1: 動作を変えない準備をする。期限や回数の値を accounts の 1 つの場所に置く。テスト用の鍵を、実行のたびに作るようにする（NFR11.7、NFR4.11）
- [x] Step 2: 今あるテストが動くことと、`unit-test-instructions.md` のコマンドが `@Tag("u2")` の付いたテストだけを動かすことを確かめる

### データベースの表

- [x] Step 3 (Red): V3 までのデータに V4 を当てても、会員、スタッフ、ログイン、受注がそのまま読めること、`login_failure` の決まりに反する行が入らないこと、V4 の後に U1 の版の手順と登録が動くことのテストを書く
- [x] Step 4 (Green): `V4__login_protection.sql` を作る（NFR8.14、NFR1.10）
- [x] Step 5 (Refactor): 名前と決まりの書き方を V1〜V3 にそろえる

### 読み書き

- [x] Step 6 (Red): 次のテストを書く
  - 失敗を数える命令：1〜5 回目、停止中は変わらないこと、停止の終わりと 24 時間で 1 回目に戻ること、記録がないときの同時の 10 件でも数え落とさないこと（BR9.1、BR9.3、NFR4.7、NFR4.8）
  - ログインの状態を読む問い合わせ：ない、切れた、停止されたスタッフ、使える、の見分け（BR10.1、BR12.5）
  - 期限の更新：前の日時へ戻らない、1 秒未満は書かない、行が使われていれば待たずに飛ばす、切れたものは延びない（BR10.2、NFR1.8）
  - 掃除：古い順に 100 件まで、使われている行を飛ばす、250 件が 3 回でなくなる（BR10.7、NFR6.9）
- [x] Step 7 (Green): 失敗の記録の読み書き、`LoginSessionStore` の読みと更新と掃除を作る
- [x] Step 8 (Refactor): 重なりを除く

### 業務の決まり

- [x] Step 9 (Red): 次のテストを書く
  - 入口：断っても操作者の確認の分だけ残り、故障ではすべて消え、接続は 1 本だけ使うこと。段に分けた入口が、故障を 1 回だけ記録し、決まりの重なりを断りに変えること（NFR8.7、NFR8.10）
  - ログイン：5 回で停止、停止中の正しいパスワード、成功で記録が消える、登録のないアドレスでも同じ答えと同じ強さの計算、停止されたスタッフ、空の欄、長すぎる値、保存できない文字、同時の成功と失敗（BR9.1〜BR9.6、NFR4.9、NFR4.14、NFR8.8、NFR8.11）
  - 計算の数の上限：別々のアドレスの 30 件で同時の計算が 8 回を超えず、計算の間は接続を持たず、ログインしている人の操作が故障にならないこと。待つ時間の上限（NFR1.11）
  - 鍵：アドレスのそろえ方、変えた値が鍵で変わること、鍵がない・短い・読めないときに名前だけを出して止まること（NFR4.10、NFR4.11）
  - 期限：1 時間 59 分 59 秒と 2 時間ちょうど、C2 の 3 つの入口、断ったときも延びること（BR10.1、BR10.2、NFR4.12）
  - 会員登録：欄ごとの誤りと順番、登録済み、同時の登録、ログインの入れ替え（BR8.1、BR8.2、NFR8.10）
  - ログアウト：ほかの機器のログインが残る、切れていても消えていても同じ結果（BR11.1、NFR4.13）
  - 掃除の失敗でログインが止まらないこと（NFR8.9）
- [x] Step 10 (Green): 入口の 3 つの形、ログインの段、C1 と C2、会員登録、ログアウト、掃除を作る。catalog と ordering の 5 か所の呼び方を替える
- [x] Step 11 (Refactor): 使わなくなった入口の形を消す。複雑度 10 以下を確かめ、名前を要件の言葉に合わせる

### 入口とアドレス

- [x] Step 12 (Red): 次のテストを書く
  - 許可の表に、U2 の 4 つの操作とアドレスを足す。役割を変えると次の操作から変わること（BR12.1、BR12.4、NFR5.9、NFR5.10）
  - `/session` と `/session/extend`：残りの秒の数と CSRF の印、401 の 2 つの答え、読むだけでは延びないこと、印のない送信は 403（BR11.2、NFR5.12）
  - 戻り先：表の各行の良い値と、ほかのサイト、`//`、`\`、符号化した値、種類の違う値、長すぎる値（BR10.6、NFR5.11）
  - S-13：403、元の画面の内容が出ないこと、使える画面がないとき（BR12.2、BR12.3、NFR5.13）
  - 画面のアドレスをすべて開き、ログインしている画面では必ず期限が延びること（BR10.2）
  - ログ：停止が 1 回だけ残ること、停止されたスタッフの見分け、アドレス・変えた値・鍵が出ないこと（NFR6.6、NFR10.6〜NFR10.8）
  - データベースを止めた場合の、ログイン、延長、ログアウト。入れ直した後も停止と期限が続くこと（NFR8.8、NFR8.12、NFR8.13、BR11.1）
- [x] Step 13 (Green): `/session`、`/session/extend`、ログアウト、戻り先、S-13、メニューの出し分け、注意のログを作る
- [x] Step 14 (Refactor): 共通の部分をまとめ、まとまりの境目の検査を通す

### 画面

- [x] Step 15 (Red): 画面からの通しのテストを書く
  - 会員登録の誤り、登録済みの案内、利用目的、最初の誤りへの移動（AC2.2.2〜AC2.2.5、BR8.1〜BR8.3、NFR2.7、NFR6.8）
  - 得意先とスタッフの、失敗、5 回での停止、15 分後のログイン（AC2.3.2、AC2.3.3、AC2.3.6、AC5.1.2、AC5.1.4、AC5.1.5）
  - ログアウトと、その後の「戻る」で前の画面の内容が出ないこと（AC2.3.4、NFR6.7）
  - 5 分前の知らせ、延ばすと入れかけの内容とキーボードの位置が残ること、ほかの画面で延びたとき、ほかの画面でログインし直した後の延長、期限での移動、延ばせないとき（AC2.3.5、AC2.3.7、AC5.1.3、AC5.1.6、BR10.3〜BR10.5、NFR2.5、NFR2.6、NFR9.3）
  - 役割ごとのメニュー、S-13 と戻るボタン、得意先がスタッフ向けの画面を開いたとき（AC5.2.1、AC5.2.4、BR12.1〜BR12.4）
  - JavaScript を止めたときの、ログイン、ログアウト、期限切れ
  - 新しい状態の axe の検査と、幅 375 px で横スクロールが出ないこと（NFR2.4、NFR3.3）
- [x] Step 16 (Green): 画面、共通の部品、CSS、JavaScript を、`mockups.md` と `interaction-spec.md` に合わせて作る
- [x] Step 17 (Refactor): 画面の共通の部品をまとめる

### 環境

- [x] Step 18: `setupDev` が、足りない項目だけを足すようにする。一時フォルダーに作った例用のファイルで、今ある行が 1 文字も変わらないこと、権限、最後の改行、2 回動かしたときを確かめる。本物の `.env.local` は使わない。鍵は、値を出さずに作る（NFR4.11）
- [x] Step 19: 速さを測るテストに、S-08、S-09、S-10、S-13、ログインの失敗、ログアウト、延長を足す（NFR1.6、NFR1.7）

### 仕上げ

- [x] Step 20: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめる。かかった時間を記録する。続けて速さを測る
- [x] Step 21: 手順書を直す。書いたとおりに動くことを、例用のファイルと自動テストの範囲で確かめる
- [x] Step 22: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U2 の分） | ステップ |
| :--- | :--- | :--- |
| US5.2 役割に応じた画面だけを使う | AC5.2.1、AC5.2.4 のうち、得意先がスタッフ向けの画面を開けないこと | 9、10、12、13、15、16 |
| US5.1 スタッフとしてログインする | AC5.1.2〜AC5.1.6 | 3〜16 |
| US2.2 会員登録をする | AC2.2.2〜AC2.2.5 | 9、10、15、16 |
| US2.3 ログインとログアウトをする | AC2.3.2〜AC2.3.7 | 3〜16 |

## この計画に入れないもの

- スタッフの停止、役割の変更、ログインの停止を解く操作。U7 で道具を作ります。U2 では、テストのデータで確かめます。
- 在庫推移など、後のユニットの画面のメニュー。作るユニットが足します。
- 接続元ごとの回数の制限、20 人の負荷テスト、Safari と Edge での確認。
- push、Pull Request、マージ。オーナーの評価が終わってから、オーナーと決めます。

## Sources

- `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/` のすべての文書
- `inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`、`inception/units-generation/unit-of-work.md`、`inception/units-generation/unit-of-work-story-map.md`
- `inception/requirements-analysis/requirements.md`、`inception/user-stories/stories.md`、`inception/refined-mockups/mockups.md`、`inception/refined-mockups/interaction-spec.md`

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
