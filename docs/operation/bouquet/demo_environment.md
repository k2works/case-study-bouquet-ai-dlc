---
type: Runbook
title: "デモ環境手順書（Heroku）"
description: "bouquet のデモ環境（Heroku bouquet-demo、Eco dyno、H2）の構成、配備、確認、停止の手順。Java アプリケーションデモ環境構築ガイドの値を埋めたもの。"
tags: [operation, demo, heroku]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T04:20:00Z }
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
| 認証 | **なし**（公開。URL を知っていれば誰でも開ける。2026-12-25、k2works の決定。実データを入れない） |

> Bolt 1 の前提 P2（認証なし・公開環境に出さない）の**デモ環境に限った例外**です。認証方式（未確定事項 6）の決定後に見直します。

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
