# ビルドの手引き

**Collaborator:** aidlc-quality-agent

対象: `pure-aidlc` の HEAD `8070b56`（Unit ① から ⑧）。入力の成果物は、`code-generation-plan`、`unit-test-instructions`、`code-summary`（各 Unit の `construction/u*/code-generation/`）。

## Sources

- 各 Unit の `unit-test-instructions.md`（道具と準備の節）。
- `build.gradle.kts`（`verify`、`perfTest`、`calculationCoverage`、`totalCoverage` の定義）。
- `docs/operations.md`（起動、戻す手順）、`docker/test/bouquet-test.sh`。

## 準備するもの

| 項目 | 内容 |
|---|---|
| Java | OpenJDK 25（この PC は `25.0.2`）。Gradle のラッパー（`./gradlew`）が Gradle を用意する |
| Docker | 動いていること。つないだテスト、画面のテスト、速さの測定、入れ物での通しが、入れ物の PostgreSQL を使う |
| ブラウザ | 画面のテストは Playwright の Chromium と WebKit を使う（Gradle の依存で入る） |
| 環境変数 | 資格情報はコードに書かない。`compose.yaml` と `docs/operations.md` に従う。`BOUQUET_TEST_MEASURE=1` は戻す手順の所要時間を測るときだけ |
| 余白 | 全体の検証は約 19 分。他の重い作業を止めて動かす（負荷平均が基準の 4 を超えると、時間の目標を測る回が不安定になる） |

## 依存関係の入れ方

1. 作業場所の最上位（`case-study-bouquet-pure`）に移る。
2. `./gradlew --version` で Gradle と Java を確かめる。
3. 依存はロックファイル（`gradle.lockfile`、`buildscript-gradle.lockfile`）で固定されている。変更は `git diff` に出ない。出たら、依存を足した記録を確かめる。

## ビルドの命令

| 目的 | 命令 | 期待 |
|---|---|---|
| 全ソースセットのコンパイル | `./gradlew compileJava compileTestJava compileIntegrationTestJava compileE2eTestJava compilePerfTestJava --offline -q` | 終了 0（この段階で実行し、成功） |
| 整形の検査 | `./gradlew spotlessCheck` | 終了 0 |
| 全部（整形、検査、頼り方、全テスト、行の割合） | `./gradlew verify` | 終了 0。単体 369、統合 840、画面 209 |
| 入れ物での通し | `docker/test/bouquet-test.sh` | 成功 569、失敗 0 |

`verify` は、`check`（小さなテスト、つないだテスト、整形、`calculationCoverage`）、`e2eTest`、`totalCoverage`（全体の行 80% 以上）をまとめる。`perfTest` は入っていない。

## ビルドの確かめ

1. コンパイルの命令が終了 0 で終わる。
2. `./gradlew verify` が `BUILD SUCCESSFUL` で終わる。`build/reports/jacoco/test/jacocoTestReport.xml` が更新される。
3. `docker/test/bouquet-test.sh` の最後の行が `./bouquet のテスト: 成功 569、失敗 0`。
4. `git status` に、意図しない変更がない（`gradle.lockfile` の変更なし）。

## 困ったとき

| 症状 | 原因の候補 | 対処 |
|---|---|---|
| つないだテストが接続できない | Docker が止まっている | Docker を起こして、もう一度動かす |
| 画面のテストが 1 件だけ落ちる（WebKit の Tab、`page.content()`） | 負荷平均が高いときの遷移の遅れ | 他の作業を止めて、そのテストだけを単独で再実行する |
| `Retention` の同時書き換えのテストが落ちる | 既知の不安定さ（U8） | 単独で再実行する。続けて落ちるときは、直す対象 |
| 速さの測定が目標に届かない | 負荷の高い PC。または実装の限界 | 静かな PC で 3 回以上測る。目標は緩めない |
| `pg_dump` が zstd で落ちる | この PC の道具が zstd に対応していない | 入れ物の中の道具で動かす（`docker exec`） |
| `gradle.lockfile` が変わる | 依存を足した | 足した記録を確かめる。意図がなければ戻す |

## 配置と戻し

手元の PC だけで動かす。自動の配置はしない。起動、戻し（前の版へ）、完全に戻す、上げ直す手順は `docs/operations.md` と `docker/test/bouquet-test.sh` が確かめている。この段階では、配置も適用もしない。

## Assumptions & Open Questions

None.
