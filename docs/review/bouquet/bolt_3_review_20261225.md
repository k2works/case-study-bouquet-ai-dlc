---
type: Review
title: "レビュー結果 - Bolt 3（unit-account・unit-customer・unit-order）の開発成果物（2026-12-25）"
description: "Bolt 3 で作った認証（パスワード + OTP）・得意先・注文のコード、スキーマ、テスト、画面、文書を XP エージェント 5 名で並列レビューした統合レポート。高重要度の指摘と、修正済み・人の判断待ちの区分を含む。"
tags: [review, development, bolt-3, account, customer, order, security]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T09:00:00Z }
---

# レビュー結果 - Bolt 3（unit-account・unit-customer・unit-order）

## レビュー対象

- 認証・認可: `account` の二段階認証（Spring Security、パスワード + TOTP、ロック、リカバリコード）、ロール別の URL 保護
- 得意先・注文: `customer`、`order`（注文の受付、確保との原子性、冪等性、受注の参照、電話注文）
- スキーマ: `V3__account.sql`、`V4__customer_order.sql`
- テスト: ユニット、結合、認可の行列、認証の通し、並行（H2・PostgreSQL）、BDD（認証・認可・得意先・注文）、ArchUnit、PIT
- 計画: [Bolt 3 計画](../../development/bouquet/bolt_3_plan.md)、[ADR-0007](../../adr/bouquet/0007-authentication.md)

レビューは xp-programmer、xp-tester、xp-architect、xp-technical-writer、xp-user-representative の 5 名が並列に実施しました。これは AI によるレビューであり、人のレビューではありません。いずれも読み取り専用で、コードは変更していません。

## 総合評価

認証の設計の芯は健全です。パスワードの確認だけでは業務の画面に入れず（`PRE_AUTH`）、OTP の再利用を拒み、存在しないログイン ID でも照合の時間を揃え、`denyAll` を既定にしています。注文は、確保と受注の保存を 1 つのトランザクションにし、注文キーで二重の確定を防いでいます。Unit 間の依存は ArchUnit で守られ、並行のテストは H2 と実 PostgreSQL の両方で通ります。

弱点は 4 つです。第 1 に、**公開環境に出す前に止めるべき設定の問題**（prod の DB 設定の誤配置。修正済み）。第 2 に、**OTP を登録していないアカウントが、パスワードだけで守られている**こと。第 3 に、**利用者の導線**（QR コードがない、電話注文を得意先のログイン ID で引く、OTP を失った人の救済がない）。第 4 に、**設計文書と運用手順書が実装に追いついていない**こと。

## 改善提案（重要度順）

対応は、「修正済み」以外は AI の提案です。決定は人が行います（修正する / 許容する / 保留する）。

### 高

| # | 提案 | 指摘元 | 状況 |
| :--- | :--- | :--- | :--- |
| H1 | prod プロファイルの `datasource` が `server:` の下にあり、本番で `DB_URL` などが読まれず H2 が使われる | architect、technical-writer | **修正済み**（`2e972c7`）。骨格のコミット（`5d0d67f`）からの不具合。prod での起動テストの追加は未実施（人の判断） |
| H2 | デモ環境（`dev`）が、リポジトリの既定の OTP 暗号化鍵で動く。`dev`・`test` 以外では既定鍵のとき起動を失敗させる、またはデモにも鍵の設定を必須にする | architect | 人の判断待ち（確認必須: セキュリティ・環境変数） |
| H3 | OTP 未登録のアカウント（初期経営者、スタッフ、OTP リセット後）は、パスワードだけで乗っ取れる。初回パスワードの変更の強制、またはワンタイムの登録トークンを使う | architect、programmer | 人の判断待ち（ADR-0007 の追補） |
| H4 | ロックがアカウント単位だけで、DoS に使える。ロック中は bcrypt を通さず応答が速い。ロック解除後に 5 回ずつ無制限に試せる | programmer、architect | 人の判断待ち（IP 単位の流量制限、指数的なロック時間、時間の均一化） |
| H5 | 運用手順書に環境変数（`OTP_ENCRYPTION_KEY`、`INITIAL_OWNER_LOGIN_ID`、`INITIAL_OWNER_PASSWORD`）がなく、デモ環境に経営者を作れない。`heroku restart` で H2 が初期化される | technical-writer、architect | 未対応（`docs/operation/` の更新は、デモ反映の指示と合わせて行う） |
| H6 | `ui_design.md`、`data-model.md`（表定義の `order_key`、`acc_*` の表）、ADR-0007（status、QR コード・ライブラリの記述）が実装とずれている。計画 232 行の完了条件を満たしていない | technical-writer | 一部修正済み（版の表、ER 図の列、domain-model）。残りは未対応 |
| H7 | 認証アプリの登録画面に QR コードがない。32 文字のキーを手で入力させる | user-representative、technical-writer | 人の判断待ち（QR のライブラリは新しい依存で、確認必須。当面はキーの 4 文字区切りの表示を提案） |
| H8 | 電話注文が「得意先のログイン ID」で引く作りで、氏名・電話番号で探せない。未登録の客を店が登録する手段もない | user-representative | 人の判断待ち（US-16 の前倒しか、暫定の運用） |
| H9 | `AccountTest` の「連続 4 回の失敗の後に成功すると回数が戻る」が偽陽性（再利用で失敗し、ロックで回数が 0 に戻るため通っていた） | tester | **修正済み**（`e04b175`） |
| H10 | `OrderServiceTest` の「構成が変わっても受注の構成は変わらない」が、構成を変えていない | tester | **修正済み**（`e04b175`） |
| H11 | 認可のテストが GET だけで、状態を変える POST をロール別に見ていない | tester | **修正済み**（`e04b175`。17 件を追加） |
| H12 | 並行テストが、固定名の H2 にコミット済みのデータを残し、他テストの件数の検証を狂わせうる | tester | **修正済み**（`e04b175`。`ConcurrentOrderScenarios` に後片付け）。Bolt 2 の `ConcurrentReservation*` は未対応 |

### 中

| # | 提案 | 指摘元 | 状況 |
| :--- | :--- | :--- | :--- |
| M1 | 同じ注文キーの同時の確定で、負けた側が冪等な結果（`Placed(duplicate=true)`）ではなく業務エラーになる。不変条件（受注 1 件・確保 1 件）は守られる | programmer、architect、tester | 人の判断待ち。現状の挙動を設計どおりとして許容するか、再読込で冪等にするか |
| M2 | 受注一覧が N+1 クエリ（受注ごとに得意先、明細ごとに単品）。一括で引く契約を足す | programmer、architect | 保留（Bolt 4 以降、受注が増える前に） |
| M3 | 「契約は DTO だけ」の ArchUnit 規則が間接的で、`AccountService` の公開型に `Role` が出ている。Unit の循環の禁止がない | architect | 人の判断待ち（規則の追加） |
| M4 | 冪等の境界のテストがない（同じキーで内容が違う、在庫不足の後の再送） | tester | 保留（仕様を決めてからテストで固定） |
| M5 | タイムゾーンの境界（JST の日付が変わる時刻、締めの秒）のテストがない | tester | 保留 |
| M6 | PIT の対象がドメインだけで、`OrderService.place` の分岐が変異の対象外。account の生存変異（`PasswordPolicy` の境界、`Totp` の窓） | tester | 保留（一度、application 層を対象にして確かめる） |
| M7 | 締め時刻を注文の前に示し、在庫不足の案内を届け日の言葉で書く（出荷日基準の日付が出ている）。「注文キー」「単品」など内部の用語が画面に出る | user-representative、technical-writer | 人の判断待ち（画面改善） |
| M8 | 認証アプリもリカバリコードも失った人の救済手順がない | user-representative | 人の判断待ち（運用の決定） |
| M9 | ログインのたびの OTP の手間が、得意先の離脱にどう効くか | user-representative | 人の判断待ち（NFR-S-01 との相談） |
| M10 | リカバリコードの確認で bcrypt が最大 10 回走る。入力の正規化（大文字・ハイフン）がない | programmer、architect | 保留 |
| M11 | `update` のたびに秘密鍵の再暗号化とリカバリコードの全削除・再挿入を行う | programmer | 保留 |

### 低

OTP の登録画面の分岐を、サーバー側の値に寄せる（programmer）。`FormOutcome` 型で拒否の持ち出しを整理する（programmer）。ロール名と `ROLE_` 接頭辞の一元化、`changeSessionId` の重複の整理（programmer、architect）。暗号文の AAD と鍵の版（architect）。`PRE_AUTH` に短い期限（architect）。ログイン画面にロック時の案内（technical-writer）。`AuthenticationFlowTest` の時計の固定（tester）。BDD の並行ステップの名前（tester）。

## 矛盾事項

| # | 視点 A | 視点 B | 論点 | 推奨判断 |
| :--- | :--- | :--- | :--- | :--- |
| 1 | architect: 毎回の OTP は堅い | user-representative: 得意先には重く、離脱を招く | 二段階認証の適用範囲 | ADR-0007 の判断（全ロールで OTP）を維持し、離脱を測る。緩和（信頼できる端末）は NFR-S-01 と合わせて人が決める |
| 2 | programmer: 失敗の回数を合算する意図を明記 | architect: 合算を良い点とする | パスワードと OTP の失敗の合算 | 合算を維持し、ADR-0007 と `AccountTest` の名前に意図を書く |

## ふりかえりに記録する学び

- 固定名の H2 は JVM 内で共有される。コミットするテスト（並行）は、作ったデータを自分で消す。
- 失敗の回数を保存するため、認証の失敗は例外にせず結果として返してコミットしている。例外に書き換えるとロックが効かなくなる。この振る舞いを守るテストを足す余地がある。
- 設定ファイルの字下げの誤りは、起動して初めて分かる。prod プロファイルの起動テストが要る。
- 受入シナリオの `@wip` 除去とステップ定義は、実装後にまとめて行った。次の Bolt では、実装の前にステップ定義の骨格を置く。

## 完了条件の確認

| 条件 | 結果 |
| :--- | :--- |
| 全エージェントのフィードバックが収集済み | 5 名とも収集済み |
| 統合レポートが作成済み | 本書 |
| 高の指摘に対応方針が決定済み | 修正済み 6 件（H1、H9〜H12 と H6 の一部）。残りは AI の提案。決定は人（最後の承認の一覧で求める） |
