---
type: Runbook
title: "デモ環境手順書（Heroku）"
description: "bouquet のデモ環境（Heroku bouquet-demo、Eco dyno、H2）の構成、配備、確認、停止の手順。Java アプリケーションデモ環境構築ガイドの値を埋めたもの。"
tags: [operation, demo, heroku]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-27T00:47:28Z }
---

# デモ環境手順書（Heroku）

[Java アプリケーションデモ環境構築ガイド](../../reference/Javaアプリケーションデモ環境構築ガイド.md)の値を、bouquet に当てはめたものです。考え方と失敗例はガイドを参照してください。

| 項目 | 値 |
| :--- | :--- |
| アプリ名 | `bouquet-demo`（stack `container`、region `us`） |
| URL | https://bouquet-demo-2ecb835da2ba.herokuapp.com/admin/items |
| dyno | Eco（月 5 USD。アカウントの全 Eco dyno で共通） |
| プロファイル | `dev`（H2 のインメモリ。再起動でデータは消える） |
| 配備 | **手元から**（CI の自動配備は作らない。2026-12-25、k2works の決定） |
| 配備のブランチ | `take-4` |
| 認証 | パスワード + OTP（ADR-0007）。ただし下の自動入力により、URL を知っていれば誰でも経営者として入れる（公開。2026-12-25、k2works の決定。実データを入れない） |

### 開発・デモ環境のログインの自動入力（2026-12-25、k2works の指示）

`dev` プロファイル（デモ環境と、`./gradlew bootRun`）では、ログイン画面に次が入力済みの状態で表示されます。起動時に、このアカウントが OTP 登録済みの経営者として作られます（DB が空の再起動のたびに再作成）。

| 項目 | 値 |
| :--- | :--- |
| ログイン ID | `demo-owner` |
| パスワード | `demo-owner-password` |
| 認証コード | 認証コードの画面に、現在のコードを入力済み（固定の秘密鍵から計算） |

- 値は `application.yml` の `dev` プロファイルにあります（`bouquet.account.demo-login`）。開発・デモ専用の公開の値で、実データを入れない環境に限ります。
- `prod` では有効にできません（有効にすると起動を止めます）。本番の経営者は、従来どおり環境変数（`INITIAL_OWNER_LOGIN_ID`・`INITIAL_OWNER_PASSWORD`）から作ります。
- 直前のログインから 30 秒以内は、同じ認証コードを再利用できないため拒まれます。少し待ってからページを開き直します。拒まれた回数は、ロックの回数に数えられます（5 回で 15 分）。
- デモ環境へは、配備すると反映されます。デモ環境の URL を知っていれば誰でも経営者として入れるため、**実データを入れないこと**を守ります。

- ログインの失敗は、送信元（IP）ごとにも数えます（Bolt 4・H4）。既定は 10 分で 20 回で、超えると、その送信元からのログインを受け付けず `/login?throttled` へ戻します（設定: `bouquet.account.login-throttle.max-failures`・`window-minutes`）。記録はメモリだけで、再起動で消えます。締め出されたときは、10 分待つか、デモ環境を再起動します。送信元は `X-Forwarded-For` から求めるため、Heroku のルーターが付けた値を信頼しています（他の配備では前提を確かめること）。

> 認証は Bolt 3 で実装済み（ADR-0007）です。この自動入力は、実データのないデモ環境に限った例外で、公開の資格情報を画面に入れています。実データを入れる環境では無効にします（`prod` では起動を止めます）。
> 出荷（`/admin/shipments`）はフローリストと経営者だけが開けます。デモ環境は経営者で入るので、画面を確かめられます。

### デモデータ（業務を再現した初期データ）

`dev` プロファイルでは、起動のたびに、フレール・メモワールの業務を再現したデータを登録します（`bouquet.demo-data.enabled`。DB が空のときだけ。実装は `DemoDataRunner`）。表へ直接は書かず、各 Unit のサービスを通して作るので、在庫の確保や出荷の消し込みも本物の経路で成立します。日付は起動した日からの相対です。

| 区分 | 内容 |
| :--- | :--- |
| 仕入先 | 花園フラワーマーケット、グリーンファーム南房総（2 件） |
| 単品 | 赤バラ・ピンクバラ・カーネーション・白ユリ・カスミソウ・ガーベラ・ユーカリ（7 件。品質維持日数・購入単位・リードタイム付き） |
| 商品 | 記念日の赤バラ花束・母の日のカーネーション・やさしいピンクブーケ・ガーベラのお祝い花束・白ユリの贈答花束（5 件） |
| 在庫 | 今日入荷した 7 単品のロット。ガーベラは仕入先の欠品で発注より 10 本少ない（入荷の差異） |
| 入荷待ち | 赤バラ・ガーベラ・カスミソウ・白ユリの発注済（在庫の推移に入荷予定として出る） |
| 得意先 | `demo-customer-1`〜`demo-customer-3`（パスワード `demo-customer-password`。山田・佐藤・鈴木） |
| 電話の客（Bolt 6） | 「高田 聡」（連絡先 090-0000-0009。ログインなし）。電話注文の検索（`/admin/orders/new?q=高田`）と得意先の管理（`/admin/customers`）で見える。架空のサンプル |
| 届け先の履歴（Bolt 6） | `demo-customer-1`（山田）は、注文で保存された「山田 一郎」「山田 春子」と、契約で足した「山田 太郎」の 3 件。注文画面の「過去の届け先から選ぶ」で見える |
| 顧客のデモアカウント（Bolt 7） | `demo-shop`（パスワード `demo-shop-password`。認証コード登録済み）。ログイン画面の「顧客（demo-shop）として試す」で入力済みになり、顧客向けの商品一覧を確かめ、注文してから注文履歴を確かめられる（受注は持たない） |
| 届け日の変更（Bolt 7） | 山田 花子の「これから出す」受注（届け日 3 日後）に、5 日後への変更の申込が 1 件（申込中）。判断の画面（`/admin/date-change-requests`）と、顧客の注文詳細の「変更の申込中」（`demo-customer-1` でログインして確かめる）を確かめられる |
| 受注 | 8 件。今日出す 5 件（届け日は明日。うち 1 件は出荷済）と、これから出す 3 件 |
| 不足 | 白ユリが輸送中に傷み（廃棄 3 本）、今日出す白ユリの 2 件ぶん（10 本）に足りない。出荷の画面に「不足」が出る |

- デモの流れの例: 出荷の画面で今日出す受注と必要な花材を見る → 白ユリの不足を確かめる → 出荷を登録する（足りる受注は出荷済になり、在庫が減る）→ 在庫の推移・発注・入荷の画面で入荷待ちを見る。
- フェーズ 2（Bolt 5）のデモの流れの例:
  - **更新**: 単品の画面で白ユリの編集（品質維持日数を変える）→ 在庫推移で、入荷待ちの期限だけが更新後の日数で数え直され、すでに入荷したロットの期限は変わらないことを見る。商品の画面で価格や構成を更新しても、すでにある受注の中身（受注の詳細の構成）が変わらないことを見る。
  - **絞り込み**: 受注の画面で、出荷日（今日から今日）や状態「出荷済」で絞り込む → 件数と一覧が変わる → 詳細を開いて「受注一覧へ戻る」で条件が保たれ、詳細に「届け日の変更回数」が出ることを見る。
  - **不足と廃棄予定**: 在庫推移で、白ユリの不足の日（▲ 不足）と、単品ごとの「最初の不足日」「廃棄予定の合計」を見る。出荷の画面で、不足の本数と、不足の影響を受ける受注の印（▲ 花材が不足）、「本日の出荷済 N 件」、登録メッセージの届け先の名前を見る。
- デモ環境は、いつ起動しても「今日出す受注」を作れるよう、受付の締めを 23:59 にしています（`dev` の `bouquet.order.cutoff-time`。既定は 12:00）。このため、デモ環境では、夜まで当日出荷の注文を受け付けます。
- 得意先の資格情報も、開発・デモ専用の公開の値です。`prod` では有効にできません（起動を止めます）。デモデータは再起動で初期状態に戻ります。
- 出荷漏れ（出荷日が過ぎた受注）は、受注を過去の日付で作れないため、デモデータには含めません。

## 届け日の変更の運用（Bolt 7。US-17・US-18）

得意先は、受注済で変更が 3 回未満の受注について、元の出荷日の前日までに、新しい届け日を申し込めます（注文履歴・詳細の「届け日を変更する」）。受注スタッフ（と経営者）が、在庫を見て確定か不可を決めます。結果は画面で伝わります（メールは送りません）。

| 手順 | 担当 | 内容 |
| :--- | :--- | :--- |
| 1. 申込を確かめる | 受注スタッフ | 管理メニューの「届け日の変更」（`/admin/date-change-requests`）で、申込中の一覧（古い順）を開く。受注一覧・詳細にも「変更の申込中」の印が出る。通知は出ないので、**営業時間の始まりと昼に一覧を確かめる** |
| 2. 判断する | 受注スタッフ | 「判断する」で、新しい出荷日の前後 7 日の在庫推移を見る（この受注の確保を除いた値。不足の日に「不足」の印）。「確定できない見込み」と出たら、原則として不可にする |
| 3. 確定・不可 | 受注スタッフ | 確定すると、受注の届け日・出荷日が更新され、変更回数が 1 増え、確保が新しい出荷日へ移る。確定の時点で在庫が足りなければ、変更せず、申込は不可になる（理由が画面に出る）。不可は変更回数に数えない |
| 4. 結果を伝える | 受注スタッフ | 得意先の注文詳細に、「届け日を変更しました」または「変更できませんでした。元の届け日のままお届けします」が出る。**不可の場合は、得意先が画面を見に来ないことがある。出荷日が近いものは電話などで案内する**（一覧は、いまの届け日が近い順に並ぶ）。元の出荷日を過ぎても判断されずに残った申込は、不可にして閉じる（自動では閉じない。次の Bolt の課題） |

- **当日の変更**: 元の出荷日の当日以降は、画面から申し込めない。電話などで受け、受注スタッフが対応を決める（画面の申込の対象外）。
- **同じ受注の二重の申込**: 申込中のものがあるあいだは、重ねて申し込めない（結果を待つ）。判断のあとは新しく申し込める。
- **二重の判断**: 同時に確定・不可を押しても、先の 1 回だけが有効になる。後の操作には「すでに判断済み」と出る。
- **ログに残る項目（B13）**: 確定・不可のたびに、アプリケーションのログ（INFO）に「担当（ログイン ID）・受注 ID・申込 ID」を残す。氏名・住所などの個人情報は出さない。専用の監査テーブルは、本番運用の前に必要かを判断する（Bolt 7 の引き継ぎ）。
- **確認のしかた（ログ）**: `heroku logs -a bouquet-demo --tail` で「届け日の変更を確定しました」「届け日の変更を不可にしました」を探す。

## 構成

- イメージは `apps/bouquet/Dockerfile` の `demo` ステージ（`runtime` に H2 を足したもの）。本番の成果物（`runtime`）に H2 は入りません。
- Config Vars: `SPRING_PROFILES_ACTIVE=dev`、`JAVA_TOOL_OPTIONS`（`-Xmx300m` など。512 MB に収める）、`DEMO_REVISION`（配備したコミット）。
- `log-runtime-metrics` を有効化済み。メモリは約 260 MB（2026-12-25 の確認）。

## 初回のセットアップ（実施済み）

```bash
heroku login
heroku container:login
heroku apps:create bouquet-demo --stack container --region us
heroku config:set -a bouquet-demo SPRING_PROFILES_ACTIVE=dev \
  "JAVA_TOOL_OPTIONS=-Xmx300m -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=64m -XX:MaxMetaspaceSize=192m"
heroku labs:enable log-runtime-metrics -a bouquet-demo
```

Windows では、`JAVA_TOOL_OPTIONS` の値の空白を含む引数は PowerShell から渡します（Git Bash では `C:\Program` のエラーで設定されないことがあった）。設定後は `heroku config -a bouquet-demo` で確かめます。

## 配備（手元から）

develop ではなく **take-4 の先頭**（`origin/take-4` に push 済み、CI が緑）から配備します。

```bash
SHA=$(git rev-parse HEAD)
docker buildx build --target demo --provenance=false --sbom=false \
  --label org.opencontainers.image.revision=$SHA \
  --output type=image,name=registry.heroku.com/bouquet-demo/web,oci-mediatypes=false \
  apps/bouquet
docker push registry.heroku.com/bouquet-demo/web
heroku container:release web -a bouquet-demo
heroku ps:type web=eco -a bouquet-demo
heroku config:set -a bouquet-demo DEMO_REVISION=$SHA
```

- `buildx` に `oci-mediatypes=false`・`--provenance=false`・`--sbom=false` が必要です（Heroku は Docker v2 の manifest だけを受ける）。
- 初回のビルドは数分かかります。

## 確認

```bash
heroku ps -a bouquet-demo
heroku config -a bouquet-demo
```

| 確かめること | 期待する結果 |
| :--- | :--- |
| `/admin/items`、`/admin/suppliers`、`/admin/products` | 200 |
| 仕入先を登録する（DB を使う操作） | 303 で一覧へ戻り、一覧に表示される（500 にならない） |
| `DEMO_REVISION` | 配備したコミット |
| ログのメモリ（`sample#memory_total`） | 450 MB 未満。R14・R15 がない |

## デモの前に・ロールバック・停止

```bash
heroku restart -a bouquet-demo           # データを初期状態に戻す（デモの前）
heroku releases -a bouquet-demo
heroku rollback v<番号> -a bouquet-demo
heroku ps:scale web=0 -a bouquet-demo    # 停止（課金の時間も止める）
heroku ps:scale web=1 -a bouquet-demo    # 再開
```

- Eco は 30 分アクセスがないとスリープします。デモの数分前に一度開いておきます。
- アプリの削除（`heroku apps:destroy`）は取り消せません。人が確かめてから手で実行します。
