# コードの計画 - U5 在庫と入荷予定の入力

## Summary

- Builds: 在庫と入荷予定の入力画面（S-06）、版を比べる保存（同時の更新で上書きしない）、数え直しでの置き換え、使える最後の日の表示と受け付けの判断（C3）、U6 が読む契約 C6、V7 の手順（新しい表 3 つ）
- Touches: `apps/bouquet/`（新しい `inventory` のまとまりが中心。shared、staffconsole、web は一部）、データベースの手順 V7（表 3 個、索引 1 個）、`docs/operation/bouquet/` の手順書 2 つ（更新）
- Tests: およそ 110 個を足す。部品のテスト約 35、データベースを使うテスト約 60、画面からの通しのテスト約 15。今ある U1〜U4 のテストも通し続ける

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル | 下の「作るファイルと変えるファイル」にあるもの |
| 新しいまとまり | `com.bouquet.inventory`（`internal`、`screen`、`parts`）。NFR Design の `logical-components.md` で承認済み |
| データベースの形の変更 | 下の「データベースの変更」。NFR Design と Infrastructure Design で承認済みの内容。今ある表には触れない |
| 許可の仕組み | S-06 の入口とアドレスに、今ある操作者の確認（仕入スタッフだけ）を付ける。仕組みそのものは変えない |
| 設計の文書の更新 | `inception/refined-mockups/interaction-spec.md` に、行 50 行と入荷予定 50 件の上限、同じ入荷日の重なりの断りの文章を足す（機能設計のレビューで、文章がないと指摘された点）。足す文章はコードの文章と同じにする |
| ライブラリ | 足さない。版も変えない |
| 手元でのコミット | テストが通る区切りごとに、今の作業ブランチにコミットする。push、Pull Request、マージは行わない |

## データベースの変更

`V7__inventory.sql` を足します。V1〜V6 は書き換えません。新しい表だけを足すので、止まる条件はありません（Infrastructure Design の Q1）。

| 対象 | 足すもの | 決まり | 元 |
| :--- | :--- | :--- | :--- |
| `inventory` | スキーマ | 新しく作る | 機能設計の entities.md、NFR8.48 |
| `inventory.item_stock` | `item_id`（単品の番号） | 主キー。単品を指す外部キー | ItemStock.itemId、BR26.3 |
| 同じ | `counted_on`（日付） | 空を許さない | ItemStock.countedOn、BR24.1 |
| 同じ | `version`（整数） | 1 以上の検査。保存のたびに 1 増える | ItemStock.version、BR26.2 |
| 同じ | `updated_at`（日時） | 空を許さない。日本時間 | ItemStock.updatedAt、BR26.3 |
| 同じ | `updated_by_staff_id`（スタッフの番号） | 空を許さない。外部キーにしない（スタッフが消えても記録は残す） | ItemStock.updatedByStaffId、BR26.3 |
| 同じ | `updated_by_name`（文字列） | 空を許さない。氏名の写し | ItemStock.updatedByName、BR26.3、BR19.3 と同じ考え |
| `inventory.stock_lot` | `item_id`、`arrived_on` | 主キー（2 つ）。`item_stock` を指す外部キー（記録を消したら行も消える） | StockLot、BR24.2 |
| 同じ | `quantity`（整数） | 0 以上の検査 | StockLot.quantity、BR24.2 |
| `inventory.expected_arrival` | `arrival_id`（番号） | 主キー | ExpectedArrival.arrivalId、BR25.1 |
| 同じ | `item_id` | `item_stock` を指す外部キー | ExpectedArrival.itemId |
| 同じ | `arrives_on`（日付）、`quantity`（整数） | 空を許さない。数量は 1 以上の検査 | BR25.1 |
| 同じ | 索引 | （`item_id`、`arrives_on`） | NFR1.29、BR25.3 |

行 50 行、入荷予定 50 件の上限は、表の制約にはせず、アプリの `Limits` と入力の検査で守ります（数えた日より前の古い入荷予定が数に入ってしまうため）。制約と索引の名前、型、押さえ方は、U3、U4 の手順と同じ形で、コードを書くときに決めます。

## 作るファイルと変えるファイル

| まとまり | 新しく作るもの | 変えるもの |
| :--- | :--- | :--- |
| inventory（新規） | `package-info.java`（まとまりの宣言）。`internal`：在庫の記録と行と入荷予定の読み書き、入力の検査、保存の順番（軽い版の読み取り、検査、版つきの書き込み）、一覧と選んだ単品の読み取り、使える最後の日の求め方（C3 を呼ぶ）、表の名前の定義。`screen`：S-06 に返す形（在庫の入力の形、保存の入力の形、単品の選択の行、保存の結果）。`parts`：C6（数えた日、入荷日ごとの在庫、入荷予定）と、その入口 | なし |
| shared | なし | `Limits`（行 50、入荷予定 50）、`EventLog`（`inventory.stock.saved`、`inventory.stock.conflicted`。文字を渡せない型）、`RefusalReason`（足りなければ。DUPLICATE と OUT_OF_RANGE は今あるものを使う） |
| catalog | なし | なし（C3 の `usableUntil` を使う。呼び出しの形は変えない） |
| staffconsole | S-06 の入口（単品の一覧、選んだ単品の入力、保存、使える最後の日を求める GET）、S-06 の入力の欄の部品 | `StaffMenu`、`MenuItem`、`StaffPages`（メニューの「在庫と入荷予定」。仕入スタッフだけ） |
| web | `FieldErrors` に S-06 の文章 | `FieldErrors`、許可の表（S-06 のアドレスを仕入スタッフだけに） |
| 画面の部品 | `templates/staff/inventory.html`（S-06）、保存していない変更の確認の小窓 | `web/parts.html`、`app.css`、`app.js`（使える最後の日のその場の表示、保存していない変更の確認） |
| 設定と手順 | `V7__inventory.sql` | `build.gradle.kts`（速さを測る操作の設定が要るときだけ）、`docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md`、`docs/operation/bouquet/index.md` |
| テスト | U5 のテストのクラス。`src/test` と `src/e2eTest` の `inventory` と今あるまとまりの下 | 下の「今あるテストの直し」 |

`.env.local` は、作業の中で開きません。`.env.example`、CI の設定、Compose の設定、`application.yml` は変えません。

### 今あるテストの直し

- メニューの項目と許可の表のテストに、U5 の行を足します。
- 境目の検査（まとまりどうしの呼び出しの決まり）に、inventory を足します。
- 上のほかのテストが失敗したら、テストではなくコードを直します。確かめる中身は弱めません。

## 設計の点検で残った点の答え

| 点 | 決めたこと |
| :--- | :--- |
| 数えた日を前の日に直したとき、数えた日より前の入荷予定が 50 件を超えて見えるか（機能設計の Minor） | 画面に出す件は 50 件まで。数えた日以降で 50 件を超える入荷予定を持つ状態は、保存の検査で作れない（保存時の件数は、数えた日以降の件で数える）。超える状態になる数え直しは断る（上限の断り）。テストで確かめる |
| 速さを測るテストを CI に入れない理由（NFR1.29） | 時間の測定は機器で揺れ、CI を不安定にするため。手元で測って報告に書く（`cicd-pipeline.md` のとおり） |
| 10 秒の待ちの設定（NFR8.49）は U1 から引き継ぐか | U1 の設定を使う。新しい設定は足さない（`application.yml` は変えない） |
| `repeatable read` の取引（C6） | C6 の読み取りだけで使う。技術の表に新しい項目は足さず、`tech-stack-decisions.md` の注記のとおり、使い方をコードのコメントではなくテストで示す |
| 画面と GET の文章（行 50 行、DUPLICATE） | interaction-spec に文章を足し、画面とテストで同じ文章にする |

## 進め方

- テストを 1 つ書き、失敗を確かめ、通す最小限を書き、整えます。下の Red、Green、Refactor は、この繰り返しを層ごとにまとめたものです。Red では、失敗した出力を記録します。
- 構造の変更と動作の変更は、別のコミットにします。テストが失敗している状態ではコミットしません。
- 画面の操作する部品には、テスト用の目印（`data-testid`）を付けます。
- 条件の値（カバレッジ 80%、複雑度 10、速さ 1 秒、待つ上限など）は変えません。届かないときは、そのまま報告します。
- 同時の操作は、先の操作が待っていることをデータベースで確かめてから進めます。待つだけの処理は書きません。

## ステップ

### 準備

- [x] Step 1: 動作を変えない準備をする。`Limits` に行 50、入荷予定 50 を足す。`EventLog` に U5 の行の型（文字を渡せない）を足す。`inventory` のまとまりの宣言（`package-info.java`）と、境目の検査への登録を足す（構造の変更。NFR11.13、NFR11.14）
- [x] Step 2: 今あるテストがすべて通ることと、`unit-test-instructions.md` のコマンドが `@Tag("u5")` の付いたテストだけを動かすことを確かめる

### データベースの表

- [x] Step 3 (Red): 次のテストを書く
  - V6 までのデータに V7 を当てても、今ある表とデータが変わらないこと。新しい表が空でできること（NFR8.48）
  - 在庫の記録の主キー（単品ごとに 1 つ）、版 1 未満の拒否、数えた日と更新者の空の拒否、存在しない単品の拒否（NFR1.30、NFR8.40）
  - 在庫の行の主キー、数量 0 以上の検査、記録を消したら行も消えること
  - 入荷予定の数量 1 以上の検査、`(item_id, arrives_on)` の索引が使われること（NFR1.29）
- [x] Step 4 (Green): `V7__inventory.sql` を作る。表 3 個と索引 1 個を足す
- [x] Step 5 (Refactor): 書き方を V1〜V6 にそろえる

### 読み書き

- [x] Step 6 (Red): 次のテストを書く
  - 単品の一覧：1 回の問い合わせで、単品と数えた日と「今日は未入力」を返す。単品 100 件と 200 件で問い合わせの回数が同じこと（NFR1.28）
  - 選んだ単品の読み取り：記録なしは版 0、行なし。数えた日以降の入荷予定だけ。数えた日より前の入荷予定は出ず、消えずに残ること（BR25.3）
  - 保存の書き込み：版が合うときだけ更新し、行を置き換え、入荷予定を追加、修正、削除し、更新者を記録すること。初めての保存は挿入し、同時の 2 件目は 0 行になること（BR26.1〜BR26.3、NFR8.39、NFR8.40）
  - 途中で失敗したら、記録も行も入荷予定も変わらないこと（NFR8.42）
  - C6：数えた日、入荷日ごとの在庫、数えた日以降 `to` までの入荷予定を、読み取り専用の 1 つの取引で返すこと。数えた日がなければ空。保存と同時に読んでも、同じ時点の内容であること（NFR8.47）
- [x] Step 7 (Green): 一覧、選んだ単品の読み取り、版つきの保存の書き込み、C6 の読み取りを作る
- [x] Step 8 (Refactor): 重なりを除く

### 業務の決まり

- [x] Step 9 (Red): 次のテストを書く
  - 在庫の入力の検査：数えた日が必須で今日まで。行の入荷日が数えた日より前、数量が 0 以上の整数、同じ入荷日の重なりは DUPLICATE、行 50 行まで、使える最後の日が数えた日より前の行は OUT_OF_RANGE（詳細つき）。数量 0 の行は、使える最後の日を過ぎていても通る（BR24.1、BR24.2、NFR8.46、AC1.2.2）
  - 入荷予定の検査：数量 1 以上、新しく入れる、または日付を変える件は今日以降、今日より前の件は直せず削除もできない、50 件まで、同じ日に複数の件を持てること（BR25.1、BR25.2、NFR8.45）
  - 保存の順番：操作者、単品 NOT_FOUND、版の軽い読み取りで ALREADY_UPDATED、入力の検査、書き込み。版が違うときは検査より先に断ること（BR26.4）
  - 数え直し：前の在庫がすべて置き換わる。数えた日を前の日に直すと、数えた日より前になった入荷予定が計算に入らなくなり、後ろの日に戻すと入ること。入力にない入荷予定は削除されず残ること（BR24.3、BR25.3、NFR8.44）
  - 同じ版で同時に 10 件の保存：1 件だけ通る。記録のない単品への同時の初回の保存 2 件と 10 件：遅い方は ALREADY_UPDATED で、故障にならない。別々の単品への同時の保存：すべて通る（NFR8.39〜NFR8.41）
  - 断られたとき、何も変わらず、入力が返ること（NFR8.43）
  - 日付の境目：今日の入荷予定、昨日、数えた日の翌日、入荷日と数えた日が同じ、使える最後の日の当日と前日（時計を差し替える。NFR9.6）。品質維持日数を変えた後の保存（AC1.2.2）
  - 行と入荷予定の件数の上限：数え直しで、数えた日以降の入荷予定が 50 件を超えるときは断ること
  - ログ：保存と先に更新された断りが別の行で、入力の誤りでは出ないこと。スタッフの氏名と単品の名前が出ないこと（NFR10.19〜NFR10.21、NFR6.15）
  - データベースを止めた場合の保存：待つ時間の上限で断られ、入力が残ること（NFR8.49）
  - 2 つのプログラムを同じデータベースにつないだ、同じ単品への同時の保存（NFR1.30）
  - 画面を通さない悪い値の一覧（長すぎる文字、負の数、巨大な数、存在しない番号）（NFR5.31、NFR5.33）
- [x] Step 10 (Green): 入力の検査、保存の順番、使える最後の日の求め方（C3 を呼ぶ）、ログを作る
- [x] Step 11 (Refactor): 複雑度 10 以下を確かめ、名前を要件の言葉に合わせる

### 入口とアドレス

- [x] Step 12 (Red): 次のテストを書く
  - 許可の表に、S-06 のアドレスを足す。仕入スタッフだけが使え、受注スタッフとログインなしへの応答が同じこと。メニューの「在庫と入荷予定」が仕入スタッフだけに出ること（NFR5.30、AC5.2.2、AC5.2.3）
  - 保存は POST だけで、印がなければ 403 になること。単品の選択は GET のリンクで、アドレスに残る値に個人情報が入らないこと（NFR5.31、NFR5.32）
  - 応答に `Cache-Control: no-store` が付くこと。応答にスタッフの氏名の写し以外の個人情報が出ないこと。作り変えた文字が文字として出ること（NFR5.34、NFR6.14、NFR6.16）
  - 使える最後の日を求める GET が、仕入スタッフだけに答えること（BR24.6）
  - inventory の表を、ほかのまとまりが直接読まないこと（境目の検査。NFR11.14）
- [x] Step 13 (Green): S-06 の入口、アドレスの一覧、メニューの行き先を作る
- [x] Step 14 (Refactor): 共通の部分をまとめ、まとまりの境目の検査を通す

### 画面

- [x] Step 15 (Red): 画面からの通しのテストを書く
  - 単品の選択、在庫の入力と保存（「保存しました。」）、入荷予定の追加と修正と削除（AC4.1.1〜AC4.1.5、AC4.2.1、AC4.2.2、AC4.2.4）
  - 「今日は未入力」の印、入荷日を入れたときの使える最後の日のその場の表示、過ぎている行の誤りの文章（AC4.1.3、AC4.1.4、AC1.2.2）
  - 先に更新されていた断り：更新した人と時刻、入力が残ること、「最新の内容を見る」で入力欄が最新に変わり、自分の入力が直せない参考として残ること（AC4.3.1、AC4.3.2）
  - 保存していない変更の確認の小窓（別の単品やメニューを選んだとき）。JavaScript を止めた保存（NFR2.20）
  - 役割ごとに使える画面（AC5.2.2、AC5.2.3 の在庫と入荷予定の分）
  - キーボードだけの操作を 1 本。新しい画面と状態の axe の検査。決まった幅と長い文字で横スクロールが出ないこと（NFR2.17〜NFR2.21、NFR3.6）
- [x] Step 16 (Green): 画面、共通の部品、CSS、JavaScript を、`mockups.md` と `interaction-spec.md` に合わせて作る。interaction-spec に、行 50 行と入荷予定 50 件の上限、DUPLICATE の文章を足す
- [x] Step 17 (Refactor): 画面の共通の部品をまとめる

### 環境

- [x] Step 18: 速さを測るテストのデータに、単品 200 件（うち 20 件は在庫の行 50 行と入荷予定 50 件）と、古い入荷予定 1,000 件を持つ単品を足し、S-06 を開く、単品を選ぶ、保存、先に更新された断り、C6 を足す（NFR1.25、NFR1.26、NFR1.29）
- [x] Step 19: 「すべて確かめる」を、何もない状態から動かす。カバレッジ 80% 以上、警告 0 件、複雑度 10 以下を確かめ、かかった時間を記録する。続けて速さを測る（`measureSpeed`）。条件に届かないときは、値を変えずに報告する
- [x] Step 20: 手順書と `index.md` を直す（表の変更 V7 を順の一覧に足す。止まる条件がないことを書く）。書いたとおりに動くことを、使い捨てのデータベースと自動テストの範囲で確かめる
- [x] Step 21: U4 の版を V7 の後のデータベースで 1 回動かし、注文ができることを見る（U4 のコードを別のフォルダーに取り出し、使い捨てのデータベースで動かす）
- [x] Step 22: 受入条件、決まり、条件と、コードやテストの対応の表を作る

## ストーリーとの対応

| ストーリー | 受入条件（U5 の分） | ステップ |
| :--- | :--- | :--- |
| US4.1 数えた在庫を入れる | AC4.1.1〜AC4.1.5、AC4.1.6 のうち保存 | 3〜17 |
| US4.2 入荷予定を入れる | AC4.2.1、AC4.2.2、AC4.2.4 のうち修正と削除、AC4.2.5 | 3〜17 |
| US4.3 同時の更新で上書きしない | AC4.3.1、AC4.3.2 | 3〜17 |
| US1.2 届け日の計算 | AC1.2.2 | 9〜16 |
| US5.2 役割に応じた画面だけを使う | AC5.2.2、AC5.2.3 の在庫と入荷予定の行 | 12、13、15、16 |

Step 18〜22 は、上のすべてのストーリーを、今あるデータと環境で使えるようにするためのものです（NFR1.25、NFR1.26、NFR1.29、NFR8.48、NFR11.13）。

## この計画に入れないもの

- 在庫推移の計算と画面（U6）。数えた日から 14 日分、廃棄、不足（US4.4〜US4.7）。C6 は、U6 が読む形で用意するところまで
- 受注の出庫予定の集計（U4 が C5 で提供済み）
- 20 人、90 日分の負荷テストの実行（NFR1.27。Build and Test で行う）、Safari と Edge での確認。結果の正しさを見る同時のテストは入れる
- 止まったときの探す操作と直す操作（V7 は新しい表だけを足すので、止まる条件がない）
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
