# 組み立ての手順：mvp（U1〜U9）

フレール・メモワール WEB ショップ（`apps/bouquet`）を、開発用の PC で組み立てて確かめる手順です。U1〜U9 をまとめた統合先 `claude/windows-aidlc-run`（`c9b8f7e`）で確かめました。運用の手順は [アプリケーション開発環境セットアップ手順書](../../../../../../../docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md) を正とし、ここではこの段階で使う部分だけをまとめます。

組み立てのコマンドと確かめる範囲は、U1〜U9 の各 Unit の `code-generation-plan.md`（作る順序とステップ）、`code-summary.md`（作ったファイルと試験の数）、`unit-test-instructions.md`（Unit の試験の動かし方）から取りました。

## 1. 要るもの

| ツール | この段階で確かめた版 | 確認コマンド |
| :--- | :--- | :--- |
| JDK | OpenJDK 25.0.1 | `java -version` |
| Maven | 3.9.9 | `mvn -v` |
| Node.js | 22.23.4（gulp の CLI 3.1.0、ローカル 5.0.1） | `node -v`、`npx gulp --version` |
| Google Chrome、Microsoft Edge | PC に入っているもの | 画面の試験（Playwright の `chrome` と `msedge` の channel）で使う |

- Docker とデータベースのサーバーは要りません。H2（2.2.224 に固定）のファイルを使います
- クラウドの資源、有料のサービス、認証情報は使いません（project.md の Forbidden）

## 2. 依存の取り込み

```bash
npm ci        # リポジトリの最上位。gulp と運用のタスクの依存
```

Java の依存は、Maven が最初の組み立てのときに取り込みます（`~/.m2/repository`）。新しいライブラリは足していません。

## 3. 環境

| 項目 | 値 |
| :--- | :--- |
| 検査のデータ | 試験ごとに一時のフォルダーに H2 のファイルを作る。`apps/bouquet/var/`（依頼者のデータ）には触れない |
| `BOUQUET_PORT`、`BOUQUET_VAR_DIR` | 起動するときだけ使う。検査では指定しない |
| `-Djdk.net.unixdomain.tmpdir` | `pom.xml` の surefire と failsafe の `argLine` に、`apps/bouquet/target` を指す値がすでにある |
| ほかに設定するファイル | なし |

## 4. 組み立てのコマンド

| したいこと | コマンド | 中身 |
| :--- | :--- | :--- |
| すべての検査 | `npx gulp bouquet:verify` | `mvn -B -ntp -f apps/bouquet/pom.xml verify` |
| 速さの測り | `npx gulp bouquet:perf` | `mvn -B -ntp -f apps/bouquet/pom.xml verify -Pperf` |
| 組み立てて起動 | `npx gulp bouquet:start` | `package -DskipTests` のあと、jar の写しを `java -Xmx512m -jar` で動かす |

`bouquet:verify` の段の順番（`apps/bouquet/pom.xml`）：

1. 書き方：Spotless（google-java-format 2.0.0、使わない import）を validate の段で確かめる
2. 書き方：Checkstyle 14.5.0（`checkstyle.xml`。警告を 1 つでも失敗にし、試験のコードと HTML も含む。循環的複雑度は関数ごとに 10 以下）
3. 組み立て：`javac -Xlint:all -Werror`（警告を 1 つでも失敗にする）
4. 試験：surefire の `*Test`（JaCoCo の記録を取る）
5. jar：spring-boot の repackage で `apps/bouquet/target/bouquet.jar`
6. 画面と結合の試験：failsafe の `*IT`（組み立てた jar を動かすものと、試験の中で起動するもの。Chrome と Edge）
7. カバレッジ：JaCoCo の report と check（全体の行 80% 以上、`com.example.bouquet.*.domain` の各部品の行 90% 以上）

同じ `target` を使うので、`bouquet:verify`、`bouquet:perf`、`bouquet:start` を同時に動かさないでください。

## 5. 組み立てを確かめる

- 終了コードが 0 で、最後に `BUILD SUCCESS` が出る
- `apps/bouquet/target/bouquet.jar` ができる
- `apps/bouquet/target/surefire-reports/` と `failsafe-reports/` に、失敗とエラーの 0 件の結果がある
- `apps/bouquet/target/site/jacoco/index.html` に、カバレッジの表がある
- 速さの測りでは、`apps/bouquet/target/perf/` に、測った項目ごとの結果（PC の CPU、メモリー、ブラウザーの版を含む）が残る

## 6. 基盤のコード

このアプリには、IaC（Terraform、CDK、CloudFormation）はありません。最初の版は PC の中だけで動かすため、クラウドへの配置の確かめは、この計画にありません。

## 7. よくある失敗

| 出るもの | 理由と、すること |
| :--- | :--- |
| Spotless の `check` が失敗 | 書き方が google-java-format と違う。`mvn -f apps/bouquet/pom.xml spotless:apply` で直してから確かめ直す（この段階ではアプリのコードを直さない） |
| Checkstyle の警告 | 警告を 1 つでも失敗にしている。基準を緩めない |
| 画面の試験で、ブラウザーが見つからない | Chrome か Edge が入っていない。どちらも要る。飛ばさずに失敗にしている |
| `Address already in use`、データのファイルが開かれている | 前に動かしたアプリが残っている。自分で動かしたものを止める（`bouquet:start` は Ctrl+C） |
| jar を上書きできない | 動いている jar がある。アプリを止めてから組み立て直す |
| `unixdomain` の一時ファイルを作れない | `argLine` の `-Djdk.net.unixdomain.tmpdir` が要る。`pom.xml` の設定のまま動かす |
