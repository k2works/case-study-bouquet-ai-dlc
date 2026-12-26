# 結果：Build and Test（mvp、U1〜U9）

動かした日：2026-12-25。統合先 `claude/windows-aidlc-run`（`c9b8f7e`）。上流は各 Unit の code-generation-plan、unit-test-instructions、code-summary です。

## 動かしたコマンド

| 段 | コマンド | 終了コード | 結果 |
| :--- | :--- | ---: | :--- |
| 組み立てと全体の検査 | `npx gulp bouquet:verify`（`mvn -B -ntp -f apps/bouquet/pom.xml verify`） | 0 | `BUILD SUCCESS`。Spotless、Checkstyle、`javac -Xlint:all -Werror`、surefire、jar、failsafe、JaCoCo の check がすべて通過 |
| 速さの測り | `npx gulp bouquet:perf`（`verify -Pperf`） | 1 | `BUILD FAILURE`。24 件中 23 件通過、1 件失敗（`PhotoMemoryPerf`） |
| 失敗の再確認 | `mvn -B -ntp -f apps/bouquet/pom.xml verify -Pperf -Dit.test=PhotoMemoryPerf …` | 0 | 同じ試験だけで通過（最大 55.2 MB） |

## 試験の件数（今回の `bouquet:verify`）

| 種類 | 件数 | 失敗 | エラー | 飛ばし |
| :--- | ---: | ---: | ---: | ---: |
| surefire（`*Test`） | 1,443 | 0 | 0 | 0 |
| failsafe（`*IT`） | 246 | 0 | 0 | 0 |
| 合計 | 1,689 | 0 | 0 | 0 |

## カバレッジ

JaCoCo の check が通過しました（`All coverage checks have been met.`）。全体の行 96.37%、`domain` の各部品は 96.5〜100.0% です。報告は `apps/bouquet/target/site/jacoco/` にあります。

## 失敗の詳細

- 試験：`com.example.bouquet.productcatalog.domain.PhotoMemoryPerf.staysWithinSixtyFourMegabytes`（NFR2.9、SC8）
- 内容：`Expecting empty but was: ["プログレッシブの JPEG 1,200 万画素（上限）"]`。この写真 1 枚で増えた最大が 64.8 MB で、上限の 64 MB を超えた
- 記録：`apps/bouquet/target/perf/photo-memory.md`（同じ試験だけの再実行で 55.2 MB に上書きされています。失敗した回の値は上の通りです）
- 見立て：測りは、写真ごとに 3 回の最大を取り、別の処理のワーキングセットを 10 ミリ秒ごとに読みます。他の測りに続けて動かした回と、単独で動かした回で、10 MB ほど違いました。余裕が 3 MB ほどしかなかったため（U3 の code-summary）、環境のゆらぎで超えます。基準を上げることも、試験を外すことも、この段階ではしていません

## 速さの測りの結果

`apps/bouquet/target/perf/` に、項目ごとの結果（PC の CPU、メモリー、ブラウザーの版を含む）があります。失敗は上の 1 件だけです。

## Loop-Back Log

まだ、ありません。
