# ビルドの手順 - フレール・メモワール WEB ショップ（U1〜U9）

アプリケーションは `apps/bouquet/`（Java 25、Spring Boot、Gradle）にあります。ここに書くコマンドは、すべてリポジトリのいちばん上のフォルダーから動かします。確定した手順書は `docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md` です。ここは、その手順を Build and Test のために並べ直したものです。食い違うときは `aidlc/` のこのファイルに合わせます。

## 1. 要るもの

| 要るもの | 版 | 確かめるコマンド |
| :--- | :--- | :--- |
| Java | 25 | `java -version` |
| Docker（Docker Compose を含む） | Compose v2 以上。動かしておく | `docker compose version` |
| Node.js | 24 以上（CI は 26） | `node -v` |
| Git | 新しいもの | `git -v` |

- Gradle は `apps/bouquet/gradlew` が決まった版を自分で用意します。入れる必要はありません。
- テストは、Testcontainers が PostgreSQL 18 の入れ物を自分で作り、終わると消します。`.env.local` も、開発用のデータベース（`dbUp`）も要りません。開発用のデータには触りません。
- 外から取り込むライブラリは、`gradle.lockfile` と `package-lock.json` で版を固定しています。この段階では、ライブラリもビルドの設定も変えません。

## 2. 準備（最初に 1 回）

| すること | コマンド |
| :--- | :--- |
| JavaScript と CSS の検査の道具と、テスト用の Chromium を入れる | `apps/bouquet/gradlew -p apps/bouquet installNpmPackages installTestBrowser` |

- 画面からの通しのテスト（`e2eTest`）は、Playwright で本物の Chromium を動かします。`verifyAll` は `installTestBrowser` を含みます。
- 動かして使う開発用のスタッフの作成（`setupDev`）は、アプリを手で動かすときだけ要ります。テストには要りません。

## 3. ビルド

| すること | コマンド |
| :--- | :--- |
| コンパイルと組み立て（実行できる jar を作る） | `apps/bouquet/gradlew -p apps/bouquet assemble` |
| 何もない状態から、ビルド、検査、すべてのテスト、カバレッジを確かめる | `apps/bouquet/gradlew -p apps/bouquet verifyAll --no-build-cache --rerun-tasks` |

`verifyAll` は、CI と同じです。次をすべて含み、1 つでも合わなければ失敗します。所要時間は、普通の手元の PC で約 15 分です。ほかの重い作業が動いていると、もっとかかります。

1. `assemble`（コンパイルと jar）
2. 形と書き方の検査：`spotlessCheck`（Java の形）、`lintJavaScript`（ESLint、複雑度を含む）、`checkWebFormat`（JavaScript と CSS の形）、Checkstyle（`main`、`test`、`e2eTest`）
3. `test`（部品とデータベースのテスト）と `e2eTest`（画面からの通しのテスト）
4. `jacocoTestCoverageVerification`（部品のテストと画面からの通しのテストを合わせた行カバレッジ 80% 以上）

## 4. ビルドの確かめ

| 確かめること | どう確かめるか |
| :--- | :--- |
| ビルドが通った | コマンドの終了の状態が 0 で、最後に `BUILD SUCCESSFUL` と出る |
| 警告が 0 件 | コンパイラーは `-Xlint:all -Werror`（警告が 1 つでもあれば失敗）、Checkstyle は `maxWarnings = 0`、ESLint と Spotless も、違反があれば失敗する設定です |
| 複雑度が 10 以下 | Checkstyle と ESLint の複雑度の規則を含む検査が、失敗せずに終わる |
| カバレッジが 80% 以上 | `jacocoTestCoverageVerification` が失敗せずに終わる。値は `apps/bouquet/build/reports/jacoco/test/jacocoTestReport.csv` で読める |
| テストの結果 | `apps/bouquet/build/reports/tests/test/index.html` と `apps/bouquet/build/reports/tests/e2eTest/index.html`（結果の XML は `apps/bouquet/build/test-results/`） |
| 失敗したときの画面の写真 | `apps/bouquet/build/e2e-artifacts/` |

## 5. 速さを測る（`verifyAll` には入らない）

速さを測るテストには `@Tag("speed")` が付いていて、ふだんのテストと CI からは外れます。`measureSpeed` だけが動かします。

| すること | コマンド |
| :--- | :--- |
| 20 人の負荷テストだけを動かす（約 3 分） | `apps/bouquet/gradlew -p apps/bouquet measureSpeed --tests 'com.bouquet.LoadTest.*'` |
| 1 人で操作したときの速さを測る（画面、電話注文、手順書の道具。約 30 分） | `apps/bouquet/gradlew -p apps/bouquet measureSpeed --tests 'com.bouquet.SpeedTest' --tests 'com.bouquet.PhoneOrderSpeedTest' --tests 'com.bouquet.ToolSpeedTest'` |
| 速さの測定のすべて（約 35 分。`-Punit` では絞れない） | `apps/bouquet/gradlew -p apps/bouquet measureSpeed` |

- 結果は標準出力の `速さ |`（1 人の測定）と `負荷 |`（20 人の測定）で始まる行に出ます。`apps/bouquet/build/test-results/measureSpeed/` の XML にも残ります。
- 測るときは、ほかの重い作業を止めます。値は、測った PC での値です。

## 6. うまくいかないとき

| 症状 | 原因と対処 |
| :--- | :--- |
| `docker` につながらない、Testcontainers が入れ物を作れない | Docker を動かしてから、もう一度動かします。`docker ps` で確かめます |
| 入れ物の起動が遅く、テストが時間切れになる | 前のテストの入れ物が残っていないかを `docker ps` で見ます。止めるのは、自分が動かしたものだけにします |
| `spotlessCheck` が失敗する | `apps/bouquet/gradlew -p apps/bouquet spotlessApply` で形を直してから、もう一度動かします |
| JavaScript と CSS の形で失敗する | `npm --prefix apps/bouquet run format` を動かします |
| Chromium が見つからない | `apps/bouquet/gradlew -p apps/bouquet installTestBrowser` を動かします |
| 許可の表のテストなど、1 件だけ失敗する（テスト用のログインの失敗） | 以前から、重い負荷のときに時々出る一時的な失敗です。その 1 件だけを `--tests` で絞って、もう一度動かします。もう一度動かしても失敗するときは、本物の失敗です。結果には、どちらかを書きます |
| 速さのテストが遅い | 同じ PC で、ほかの重い作業（別のプロジェクトのテストなど）が動いていないかを `uptime` の負荷で確かめます |

## 7. この段階のビルドの結果

実際に動かした結果は、`test-results.md` に書いています。
