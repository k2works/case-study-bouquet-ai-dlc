# 使う技術の決定

もと: `nfr-requirements-questions.md` の回答、`requirements.md` の NFR、`functional-spec.md`、`rules.md`、`contract-summary.md`。この決定は、U1 だけでなく、後の 7 つの単位にも使う。

版の番号は 2026-12-19 に公開元の一覧で確かめた。パッケージはまだ何も入れていない。コードの計画で一覧を示し、承認を得てから入れる。

## 一覧

| 分野 | 選んだもの | 決めた人 |
|---|---|---|
| 言語 | Java 25 | 本人（Q1 と確認） |
| 仕組みの土台 | Spring Boot 4.2、Spring MVC、Spring Security | 本人（Q1 と確認） |
| 画面 | Thymeleaf でサーバー側で作る。足りない動きだけに、短い JavaScript をファイルに分けて書く | 本人（Q1、Q3） |
| 見た目 | 自分で書く CSS。色、文字、余白は 1 か所に置く | 本人（Q3） |
| データの保存場所 | PostgreSQL 18（Docker） | 本人（Q2） |
| データの読み書き | Spring の JDBC（`JdbcClient`）。SQL を直接書く | AI の案を本人が承認 |
| 表の変更の管理 | Flyway | AI の案を本人が承認 |
| 組み立て | Gradle 9（Kotlin の書き方）。決まった版を取り込む付属の命令を使う | AI の案を本人が承認 |
| テスト | JUnit、Testcontainers、Playwright（Java 版）、axe、JaCoCo | AI の案を本人が承認 |
| 整形と検査 | Spotless と google-java-format、Error Prone、ArchUnit | AI の案を本人が承認 |
| 自動の確認 | GitHub Actions | `team.md` の決まり |
| 動作の記録 | Spring Boot に付く Logback | AI の案 |

細かな版は、Spring Boot がそろえた組み合わせを使い、ほかは計画の時点の安定した版に固定する。

## TD-1 Java と Spring Boot、Thymeleaf

- **背景**: AI は TypeScript と React Router を推奨した。本人は、Thymeleaf を使う並行中のプロジェクトと構成を合わせて比べるため、Java と Spring Boot を選んだ。
- **決定**: Java 25、Spring Boot 4.2、Thymeleaf を使う。
- **よい点**: 比べるときに、言語と土台の違いが混ざらない。まとめて確定する処理、ログイン、入力の確かめ、健康の確かめが土台にそろっている。画面をサーバーで作るため、受け付ける側での確かめ（NFR3）に合う。
- **気を付ける点**: 画面の細かな動きには JavaScript が別に要る。切れる前の知らせ、保存中の表示、構成の行の追加に限って書き、JavaScript が動かなくても登録と変更はできるようにする。
- **選ばなかったもの**: TypeScript と React Router、TypeScript と Next.js。比べる目的に合わない。

## TD-2 PostgreSQL 18

- **背景**: 同じ単品への処理を順番に行い（NFR7）、途中の失敗ですべてを戻す必要がある。
- **決定**: PostgreSQL 18 を Docker で動かす。この PC の中からだけつながるようにする（NFR6）。
- **よい点**: 行を押さえて順番に処理できる。控えを取る道具がそろい、U8 で使える。
- **気を付ける点**: 起動に Docker が要る。この PC ではほかのデータベースも動いているため、名前と番号が重ならないようにし、ほかのものには触らない。
- **選ばなかったもの**: SQLite。書き込みが全体で 1 つずつになり、公開するときに作り直しが要る。

## TD-3 SQL を直接書く

- **背景**: 行を押さえる順番（K5）、版の比べ方（NFR8）、今日以降だけを読む問い合わせ（NFR2.3）を、はっきり決めたい。
- **決定**: Spring の JDBC の `JdbcClient` を使う。値は必ず別に渡す（NFR3.4）。
- **よい点**: 何が読まれ、押さえられるかがコードから分かる。追加の部品が要らない。
- **気を付ける点**: 表と Java の形の対応を手で書く。本物の PostgreSQL を使うテストで確かめる。
- **選ばなかったもの**: JPA は、対応を自動にできるが、いつ何が書かれるかが見えにくい。MyBatis は、SQL を分けて置けるが、部品と決まりが増える。
- **比べるとき**: 並行中のプロジェクトの中身は見ていない。本人は案のとおりでよいと答えた。

## TD-4 1 つの仕組みに、部品ごとの区切り

- **背景**: `components.md` と ADR で、1 つのプログラムの中を部品に分けると決めている。
- **決定**: 部品ごとに Java のパッケージを分け、外から使える入口だけを公開する。頼り方の向きは ArchUnit のテストで守る。在庫予定の計算は、Spring と保存場所を知らない Java だけで書く（ADR-002）。
- **選ばなかったもの**: Gradle の中で細かく分けること。8 つの単位の初めには手間が大きい。区切りはテストで守れる。

## TD-5 テストの道具

| 種類 | 道具 | 確かめること |
|---|---|---|
| 小さなテスト | JUnit | 計算、入力、境目の時刻 |
| つないだテスト | JUnit、Spring のテスト、Testcontainers の PostgreSQL 18 | 保存、まとめての確定、同時の操作、入口の守り |
| 端から端のテスト | Playwright（Chromium と WebKit）、axe | 画面の流れ、キーボード、WCAG |
| 形のテスト | ArchUnit | 部品の頼り方 |
| 行の割合 | JaCoCo | 80% 以上 |

本物の PostgreSQL を使うのは、行を押さえる動きが代わりの物では確かめられないためである。

## TD-6 外部の部品の、知られた問題を調べる道具

- **決定**: OSV-Scanner を GitHub の自動の確認で使う。重大か高い問題で失敗にする（NFR4.4）。
- **理由**: 無料で、登録や鍵が要らない。Gradle が固定した版の一覧を読める。
- **選ばなかったもの**: OWASP Dependency-Check は、初めの情報の取り込みが長く、鍵を求められる。GitHub の知らせだけでは、確認を失敗にできない。
- **気を付ける点**: 重さでの切り分けを道具だけでできないときは、結果を読む短い処理を足す。動かし方は動かす場所の設計で決める。

## 要件との対応

| 技術 | 満たす要件 |
|---|---|
| Spring Security | NFR3.1 から NFR3.6、NFR5.2 |
| PostgreSQL、JDBC | NFR2.2、NFR2.3、NFR3.4、NFR7、NFR8、NFR9 |
| Flyway | NFR9.3、NFR14.2 |
| Thymeleaf、自分で書く CSS | NFR1.5、NFR3.4、NFR11、NFR12、NFR15.2 |
| Logback、Spring Boot の健康の確かめ | NFR10 |
| JUnit、Testcontainers、Playwright、axe、JaCoCo、ArchUnit、Spotless、Error Prone | NFR11、NFR12、NFR13 |
| Gradle と Docker | NFR14 |
