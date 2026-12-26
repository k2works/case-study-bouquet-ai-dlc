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

## 戻し 1 のあとの再実行（2026-12-25）

プログレッシブの JPEG の画素数の上限を 1,200 万から 1,000 万画素に下げた（U3 の修正 1）あとに、同じ検査をすべて動かし直しました。上の「動かしたコマンド」から「速さの測りの結果」までの値は、最初の実行の記録として残します。

| 段 | コマンド | 終了コード | 結果 |
| :--- | :--- | ---: | :--- |
| 組み立てと全体の検査 | `npx gulp bouquet:verify` | 0 | `BUILD SUCCESS`。surefire 1,443 件、failsafe 246 件、失敗 0、エラー 0、飛ばし 0。JaCoCo の check 通過 |
| 速さの測り | `npx gulp bouquet:perf` | 0 | `BUILD SUCCESS`。24 件すべて通過 |
| 写真のメモリーの繰り返し | `verify -Pperf -Dit.test=PhotoMemoryPerf` を 3 回 | 0、0、0 | 上限の写真は 3 回とも 56.8 MB（基準 64 MB 以下。余裕 7.2 MB） |

- 全体の `bouquet:verify` は、1 回目に `StartupIT.opensProjectionOnFileOfUnit2`（H2 のファイルが使用中）と `OrderToProjectionScreenIT.connectsArrivalToProjection[2]`（通知が見つからない）の 2 件が失敗しました。原因は特定できていません。この回の実行中、前の作業の Java の処理が PC に残っていたことは確認しており（H2 のファイルの取り合いの可能性。未検証）、画面の通知が出なかった 1 件は、同じ負荷の影響かもしれません（未検証）。その 2 件を単独で動かすと通過し、その後に全体を動かし直した `bouquet:verify` は失敗 0 でした
- カバレッジ：全体の行 96.37%（5,068 行が通り、191 行が通らない）。`inventory` 100.0、`inventoryprojection` 100.0、`ordering` 98.9、`productcatalog` 96.5、`staffaccess` 100.0。下限（全体 80%、`domain` 90%）を満たしています
- 失敗した試験の基準や条件は変えていません

## Loop-Back Log

### Loop-back 1 — 2026-12-25T05:01:37Z

- **Diagnosis**：`PhotoMemoryPerf`（NFR2.9）で、プログレッシブ JPEG 1,200 万画素（上限）の写真 1 枚で増えたメモリーが、全体の `bouquet:perf` で 64.8 MB になり、上限の 64 MB を超えた。同じ試験だけの再実行は 55.2 MB で通過した。U3 の code-summary は、この上限の余裕が 3 MB ほどしかなく、JDK を上げたときは測り直すよう書いていた。試験の手順の不具合ではなく、余裕のない上限と環境のゆらぎが原因である
- **Root-cause stage**：code-generation（`u3-catalog`）。写真の確かめでプログレッシブ JPEG の画素数の上限（`PhotoCheck.MAX_PROGRESSIVE_JPEG_PIXELS`）を 1,200 万に決めたこと
- **Planned fix**：上限を 1,200 万画素から 1,000 万画素に下げ、余裕を作る（見積もり：5.1 バイト/画素で約 51 MB）。上限を書いた文書（BR20.1、BR22.7、entities、W23、NFR1.11、NFR2.9、TSD-10、SC8 ほか）と試験の期待を合わせて直す。64 MB の基準は動かさない。値は U3 の計画で確かめ、人が計画の承認で決める
- **Estimated impact**：手間は U3 の計画の承認からのやり直しと、上限を書いた約 15 の文書の更新。費用は 0 円。危険は、依頼者が決めた案 A の上限を下げるため受け付ける写真が減ることと、再測定でまた超える可能性（その場合は 3 回の戻しの範囲で、さらに下げるか、人が基準を判断する）

- **結果（2026-12-25）**：計画の修正を入れ、`bouquet:verify` と `bouquet:perf` が通過しました。NFR2.9 は 56.8 MB で Met（余裕 7.2 MB、見込みの 10 MB 以上には届いていない）。ループは 1/3 回を使いました
