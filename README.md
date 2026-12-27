# 花束問題のケーススタディ

[![verify](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/verify.yml/badge.svg?branch=take-3)](https://github.com/k2works/case-study-bouquet-ai-dlc/actions/workflows/verify.yml?query=branch%3Atake-3)
[![Heroku デモ](https://img.shields.io/badge/Heroku-デモ環境-430098?logo=heroku&logoColor=white)](https://bouquet-demo-take3-60c4301b9cc5.herokuapp.com/login)
[![GitHub Pages](https://img.shields.io/badge/GitHub_Pages-AI--DLC_の記録-222?logo=github&logoColor=white)](https://k2works.github.io/case-study-bouquet-ai-dlc/take-3/)
![Java 25](https://img.shields.io/badge/Java-25-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL 18](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)

## 概要

> フラワーショップ「フレール・メモワール」は店舗売りとは切り離してWEBショップ事業を立ち上げた。WEBで注文を受け付けて、指定された日付に指定場所に花束を届けるという形態。
>
> 当初は受注も少なく手作業で管理出来ていたが、受注が増えるにつれシステム化の必要性が出てきた。「新鮮な花を大切な記念日に」を売り文句にしていることもあって、廃棄される在庫が多く、受注の増加にともなって利益が伸びていないため。
>
> *花束問題V1.2 事業と問題の概要*

- [花束問題V1.2](https://www.benkyoenkai.org/contents/Practice/Bouquet1-2)

### take-3 ブランチの目的

このブランチ（`take-3`）は、**AI-DLC の比較検証**のために、花束問題を AI-DLC（`/aidlc`）で作った版です。

| 項目 | 内容 |
| :--- | :--- |
| 検証すること | AI が計画・生成し、人が承認ゲートで検証する進め方で、同じ花束問題をどこまで作れるか |
| 条件 | claude-code-booster **なし**、AI-DLC 2.12.0 だけ、チームの知識（`aidlc/spaces/default/knowledge`）**なし** |
| 進め方 | scope は mvp。Intent `261219-bouquet-web-shop` を 8 つの Unit（8 つの Bolt）に分け、Unit ごとに設計、計画の承認、TDD でのコード生成を行い、最後に Build and Test と CI Pipeline まで進めた |
| 記録 | AI-DLC の記録は `aidlc/spaces/default/intents/261219-bouquet-web-shop/`。Build and Test は失敗の判定で、品質目標は `Not Met` が 17 件、`Unverified` が 15 件残っている（性能と同時実行の目標が中心。`construction/build-and-test/build-and-test-summary.md`） |
| 作るもの | 得意先の WEB 受注、商品（単品・花束）、在庫予定と廃棄、発注と入荷、結束と出荷、届け日の変更と取り消し、個人情報の消去と控え、担当者のログインを持つ Java 25 / Spring Boot / PostgreSQL 18 のアプリ（リポジトリ直下、パッケージ `bouquet.*`、Gradle Kotlin DSL、`./bouquet` コマンド） |
| 品質の基準 | 行カバレッジは全体で 80% 以上（直近の実績 92.5%）、計算のパッケージは 95% 以上。整形・検査・全部のテストを `./gradlew verify` でまとめて確かめる |
| 範囲 | 最初の版は開発用の PC で動かす（待ち受けは `127.0.0.1`）。デモ環境だけは Heroku に置く（架空のデータのみ。[手順書](docs/デモ環境セットアップ手順書.md)） |

`main` にはマージしません。ほかの条件の版とは、フェーズの区切りごとに成果物を比べるだけにします。

### デモ環境

架空のデータだけの Heroku 環境です。入口は 2 つあり、どちらも、ログイン画面にデモ用の ID（メールアドレス）とパスワードが入っています。そのまま「ログインする」を押せば入れます。パスワードは起動のたびに作り直し、ソースには書いていません。

| 入口 | アドレス | 見られるもの |
| :--- | :--- | :--- |
| 担当者（管理者） | `https://bouquet-demo-take3-60c4301b9cc5.herokuapp.com/login`（ID `demo`） | 単品・商品・在庫予定・発注と入荷・受注 |
| お客様（得意先） | `https://bouquet-demo-take3-60c4301b9cc5.herokuapp.com/shop/login`（`demo-customer@example.com`） | 花束の一覧、届け日の暦、注文の入力・確かめ・確定、注文の履歴 |
- 起動のたびに、中身を架空のデータから作り直します。入れたデータは、再起動で消えます。
- 配備・設定・止め方は [デモ環境セットアップ手順書](docs/デモ環境セットアップ手順書.md) にあります。

## 前提

| ソフトウェア | バージョン | 備考 |
| :----------- | :--------- | :--- |
| Java（JDK） | 25 | 組み立てとテスト。`./bouquet` も使う |
| Docker Desktop | 最新 | 保存場所（PostgreSQL 18）と仕組みの入れ物。統合テストも使う |
| Git | 最新 | |

## 構成

- [構築](#構築)
- [配置](#配置)
- [運用](#運用)
- [開発](#開発)

## 詳細

### Quick Start

```bash
./gradlew verify
./bouquet setup
./bouquet create-admin sato 佐藤
./bouquet start
```

- `./gradlew verify` は、整形、検査、全部のテスト、行の割合をまとめて確かめます（約 19 分）。
- `./bouquet setup` は、`.env` と入れ物を作り、表を用意します。`create-admin` は、最初の管理者を作り、仮のパスワードを 1 回だけ示します。
- `./bouquet start` が示す場所（ふだんは `http://localhost:8080`）を開きます。この PC の中からだけ開けます。

### 構築

#### 組み立てと検査

Gradle（Kotlin DSL）で、整形（Spotless）、検査（Error Prone）、テスト、行の割合（JaCoCo）をそろえています。

| したいこと | 命令 |
| :--- | :--- |
| 整形、検査、全部のテスト、行の割合 | `./gradlew verify` |
| 小さなテストだけ | `./gradlew test` |
| 本物の PostgreSQL とつないだテスト | `./gradlew integrationTest` |
| 整形をそろえる | `./gradlew spotlessApply` |

#### AI アシスタント（AI-DLC）

`.claude/` と `aidlc/` に、AI-DLC の道具と、この Intent の記録があります。チームの決まりは `aidlc/spaces/default/memory/` にあります。

**[⬆ back to top](#構成)**

### 配置

最初の版は開発用の PC の中だけで動かします。デモ環境だけは、依頼者の指示で Heroku に置きます。

| 環境 | 場所 | 手順 |
| :--- | :--- | :--- |
| 開発用の PC | `./bouquet`（入れ物と PostgreSQL 18） | [動かす手順](docs/operations.md) |
| デモ環境（架空のデータのみ） | Heroku（アプリ `bouquet-demo-take3`） | [デモ環境セットアップ手順書](docs/デモ環境セットアップ手順書.md) |

`take-3` に push すると、GitHub Actions の `verify` が動きます。通ると、続けて `deploy-demo` がデモ環境へ配備します。

PC の中でデモを試すには、次の命令を使います。

```bash
docker/demo/local.sh up
docker/demo/local.sh down
```

**[⬆ back to top](#構成)**

### 運用

日々の操作、版を上げる、前の版に戻す、控えと戻しは [動かす手順](docs/operations.md) にあります。

| したいこと | 命令 |
| :--- | :--- |
| 起動する、止める | `./bouquet start`、`./bouquet stop` |
| 版と、動いているかを見る | `./bouquet status` |
| 控えを取る、控えから戻す | `./bouquet backup`、`./bouquet restore <控えの名前>` |
| 版を上げる、前の版に戻す | `./bouquet upgrade`、`./bouquet rollback <版>` |

**[⬆ back to top](#構成)**

### 開発

- 業務の言葉（単品、商品、在庫予定など）は、用語をそろえて使います。
- テストを先に書き、失敗を確かめてから、最小の実装を書きます（TDD）。push の前に、手元で `./gradlew verify` を通します。
- 変更は `pure-aidlc` に集めて直接 push します。`take-3` は、この版の完成を示すブランチで、デモ環境の配備もここから行います。

**[⬆ back to top](#構成)**

## 参照

- [花束問題V1.2](docs/bouquet-v1.2.md)
- [動かす手順](docs/operations.md)
- [デモ環境セットアップ手順書](docs/デモ環境セットアップ手順書.md)
