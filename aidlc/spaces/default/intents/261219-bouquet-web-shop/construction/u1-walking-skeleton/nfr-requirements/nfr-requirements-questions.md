# U1 の性能、安全、技術 — 確認したいこと

前提とした文書: U1 の `functional-spec.md` と `rules.md`、`requirements.md`（NFR1 から NFR15）、`contract-summary.md`、`design-system-mapping.md`。A が推奨である。決まったことは聞き直さない。技術は、U1 だけでなく、後の 7 つの単位も使う。

この PC で確かめたこと: Node.js 24、Java 25、.NET 10、Go 1.26、PHP 8.5、Docker 29、PostgreSQL 18 の道具が入っている。CPU は Intel Core i7-1068NG7（2.3 GHz、4 コア）、メモリは 32 GB。

## Q1. [開発担当] 使う言語と、画面を作る仕組み

A. TypeScript と Node.js 24、React Router（サーバーで画面を作り、React で動かす）。画面から計算まで 1 つの言語で書け、入力の確かめを受け付ける側で必ず行う形に合う（推奨）
B. TypeScript と Next.js。使う人は多いが、画面を自動で覚えておく仕組みがあり、「いつも最新の在庫」を守るための設定が増える
C. Java と Spring Boot。業務の仕組みでの実績が多いが、動きのある画面には別に JavaScript が要り、言語が 2 つになる
X. Other (please specify)

[Answer]: C — Thymelefを使う並行稼働のプロジェクトと構成を合わせて比較するため

## Q2. [開発担当] データの保存場所

A. PostgreSQL 18 を Docker で動かす。同じ単品への処理を順番に行う仕組みと、控えを取る道具がそろい、後でインターネットに公開するときも変えずに済む。起動には Docker が要る（推奨）
B. SQLite。ファイル 1 つで Docker が要らないが、書き込みが仕組み全体で 1 つずつになり、公開するときに見直しが要る
X. Other (please specify)

[Answer]: A

## Q3. [開発担当] 画面の部品

A. ブラウザに元からある部品（入力欄、表、dialog など）を使い、見た目は 1 か所に決めた色、文字、余白で作る。読み上げとキーボードの対応を標準の動きに任せられ、頼る外部の部品が少ない（推奨）
B. 出来合いの画面部品の集まりを入れる。早く見た目が整うが、画面案の色や動きに合わせる直しと、更新への追従が要る
X. Other (please specify)

[Answer]: A

## Q4. [事業責任者] 速さを確かめる基準の PC

画面の表示と保存の 95% が 2 秒以内、在庫予定が 3 秒以内という目標を、どの PC で確かめるかを決める。

A. この PC（Intel Core i7-1068NG7、メモリ 32 GB）を基準にする（推奨）
B. 店で使う予定の、別の PC を基準にする（Other で機種を書く）
X. Other (please specify)

[Answer]: A

## Q5. [開発担当] 動作の記録を残す期間

エラーや遅い処理を後で調べるための記録を、この PC のファイルに残す。個人情報とパスワードは書かない。担当者の操作の記録（消せない記録）とは別のものである。

A. 30 日分を残し、古いものから自動で消す（推奨）
B. 7 日分を残す
C. 90 日分を残す
X. Other (please specify)

[Answer]: A

## Q6. [開発担当] 使う外部の部品に、安全上の問題が見つかったとき

GitHub での自動の確認で、使っている部品に知られた問題がないかを毎回調べる。

A. 重大と高いものがあれば確認を失敗にして、次の作業より先に直す。それより軽いものは一覧に示すだけにする（推奨）
B. どの重さでも失敗にする
C. 示すだけで、失敗にはしない
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Java と Spring Boot を使い、画面は Thymeleaf でサーバー側で作る。並行して動いているプロジェクトと構成を合わせ、比べられるようにするため（Q1）
- Q2 から Q6 は、返信で触れられていないため、推奨のとおりとする
- データは PostgreSQL 18 を Docker で動かす（Q2）
- 画面はブラウザに元からある部品で作り、足りない動きだけに短い JavaScript を使う（Q3）
- 速さは、この Mac（Intel Core i7-1068NG7、メモリ 32 GB）で確かめる（Q4）
- 動作の記録は 30 日分を残す（Q5）
- 外部の部品に重大か高い問題があれば、自動の確認を失敗にして先に直す（Q6）
- 細かな構成は、AI の案として次のとおりとする。並行するプロジェクトの中身は見ていないため、違う点は本人が直す
- Java 25、Spring Boot 4.2、Spring Security、Gradle（Kotlin の書き方）
- データの読み書きは Spring の JDBC（SQL を直接書く）、表の変更の管理は Flyway
- テストは JUnit、Testcontainers、Playwright（Java 版）、axe。行の割合は JaCoCo で測る
- 整形は Spotless と google-java-format、検査は Error Prone、部品の頼り方の確かめは ArchUnit

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
