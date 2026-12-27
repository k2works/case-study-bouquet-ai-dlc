# Build and Test の結果

**Collaborator:** aidlc-quality-agent

対象: `pure-aidlc` の HEAD `8070b56`（Unit ① から ⑧）。入力の成果物は、`code-generation-plan`、`unit-test-instructions`、`code-summary`。

**結果: 失敗の判定。** 命令の失敗は 0。目標は `Not Met` が 17 件、`Unverified` が 15 件（`build-and-test-summary.md` の `## Target Verification Matrix`）。

## Sources

- `logs/u8-step41-verify.txt`、`logs/u8-checkpoint-verify.txt`、`logs/u8-step41-docker.txt`。
- `build/reports/jacoco/test/jacocoTestReport.xml`。
- 各 Unit の `code-generation/code-summary.md`、`tdd-evidence.md`、`traceability.json`。

## 実行したもの、していないもの

| 段 | 命令 | この段階で実行 | 結果と証拠 |
|---|---|---|---|
| ビルド | `./gradlew compileJava compileTestJava compileIntegrationTestJava compileE2eTestJava compilePerfTestJava --offline -q` | した | 終了 0。出力なし（`-q`）。作業の木に変更を足していない |
| 小さなテスト、つないだテスト、画面のテスト、整形、行の割合 | `./gradlew verify` | していない（約 19 分。直近の成功を引用） | 成功。単体 369（成功 369、失敗 0、飛ばした 0）、統合 840（失敗 0）、画面 209（失敗 0）。`BUILD SUCCESSFUL in 18m 52s`。`logs/u8-step41-verify.txt` |
| 区切りの検証 | `./gradlew verify`（`aidlc` の区切り） | していない | `logs/u8-checkpoint-verify.txt`: `exit_code=0`、`verified: true`。同じ Unit の最初の区切りは `logs/u8-checkpoint-verify-1-failed.txt`（`exit_code: 1`、`verified: false`）で、直して再実行し成功した |
| 入れ物での通し | `docker/test/bouquet-test.sh` | していない（直近の成功を引用） | 成功 569、失敗 0。`logs/u8-step41-docker.txt` |
| 速さの測定 | `./gradlew perfTest -Punit=<u>` | していない | 各 Unit の `tdd-evidence.md` の記録。目標に届かない値は下 |

重い実行を再度しなかった理由: 直近の成功の実績が `8070b56` の作業の木に対するもので、この段階の変更はファイルの追加だけ（`aidlc/` の下）。約 19 分と測定の PC の負荷を避けた。

## テストの数（`verify`）

| 種別 | 合計 | 成功 | 失敗 | 飛ばした |
|---|---|---|---|---|
| 小さなテスト（`test`） | 369 | 369 | 0 | 0 |
| つないだテスト（`integrationTest`） | 840 | 840 | 0 | 0 |
| 画面のテスト（`e2eTest`、Playwright の Chromium と WebKit） | 209 | 209 | 0 | 0 |
| 入れ物での通し（`bouquet-test.sh`） | 569 | 569 | 0 | — |

統合の数は、各 Unit の記録で 840 から 841 とある。直近の `verify` の出力は 840。

## 行の通過

- 全体: 92.5%（行 12,347 が通過、998 が通過しない）。`totalCoverage` の目標は 80%。
- 計算のパッケージ: `calculationCoverage` が通った（パッケージごとに 95% 以上）。
- 全体の実行（`./gradlew verify`）の `totalCoverage` が証拠。Unit だけの命令の行の割合は、全体の行の目標の証拠にしない。

## 失敗の詳細

命令の失敗（コンパイル、テスト）はなかった。失敗の判定の原因は、目標の判定だけである。

### Not Met（17 件）

| 目標 | 値 | 原因の見立て |
|---|---|---|
| NFR1.22、1.24、1.25、1.27、1.30、4.10（U5） | 暦 95% が 2.96〜5.6 秒（目標 3 秒）。登録 3.5〜6.0 秒、ログイン 4.6〜6.4 秒（目標 2 秒）。確定の取引の中の平均が 325〜640 ミリ秒（目標 0.1 秒）。ヒープと同時 50 件 | 通しの負荷で、最初の 50 件が同時に暦を計算する。パスワードの確かめの枠。測定の PC の負荷。実装の限界の可能性もある |
| NFR1.37、7.29（U6） | 通しの負荷が 3 回中 1 回しか通らない。暦の門の待ちの最悪 2.1〜2.4 秒 | 暦の門（6 席）の待ち。他のプロジェクトも動く PC の負荷（15〜50） |
| NFR1.38、1.40、1.46、7.35、7.36、7.40（U7） | 暦の門を埋めた間の 503。上限 50 件の取引が 1.46〜1.67 秒（目標 1.5 秒）。列の待ち 5.07 秒 | 暦の門の席の数。上限の件数が静かな PC の値 |
| NFR1.48、1.52、2.33（U8） | 求めの記録の書き込み 55〜70 ミリ秒（目標 50）。接続の使用中の最大が 19 本（目標 18 以内） | 試験の道具の書き方（製品と同じ書き方は 9.7 ミリ秒以下）。通しの負荷の PC の負荷（12.9〜21） |

### Unverified（15 件）

- U5 NFR1.26（断りが出ず、直接の測定がない）。
- U8 NFR1.53、1.54、1.55、1.56、1.57、1.58、1.59、2.31、13.10（未測定）。
- U6 固有の NFR の 31 件の ID（追跡に行がない。`G-U6-A` から `G-U6-D`）。
- TDD の順番（`BT-08`。U6 の一部で赤を観測していない自己申告）。

## 失敗の扱い（失敗の梯子）

1. **段階の中の直し**: 該当しない。原因は、この段階の設定やスクリプトにはなく、生成した製品のコードの目標と、測定の環境と、未測定の作業にある。
2. **分類と影響の見積もり**: 次の 3 種に分ける。

| 分類 | 対象 | 直しの候補（影響） |
|---|---|---|
| A. 測定の環境 | U5、U6、U7、U8 の通しの負荷（負荷平均 4〜65 の PC） | 静かな PC で `perfTest` を 3 から 5 回測り直す。手間は小さい（半日）。費用なし。リスク: 再測定でも届かなければ B に移る |
| B. 設計の定数 | 暦の門の席（6）、パスワードの確かめの枠、結束の上限（50 件）、接続の予算（18 本） | 定数を 1 か所で直す（例: 上限 40 件、席の増減）。手間は中（1 から 2 日。測り直しを含む）。リスク: 接続の予算を崩す。事業責任者の確認が要る値がある |
| C. 未測定の作業 | U8 の 9 件（5 年分の控え、全体の戻す手順ほか） | 測定の道具を足して測る。手間は大（2 日程度）。`BOUQUET_TEST_MEASURE=1` の節と、1 日 1 回の処理の全体の測定を作る |
| D. 追跡の欠け | U6 固有の 31 件の ID | `traceability.json` に行を足し、測定の証拠を結ぶ。手間は小（半日）。製品のコードは変えない |

3. **自律の loop-back**: `Construction Autonomy Mode: autonomous` だが、この実行は loop-back を起こしていない（`## Loop-Back Log` の項目は 0）。人の判断が要る値（暫定値、上限の件数、席の数）が分類 B にあるため、調整役に判断を渡す。分類 A、C、D は、コード生成を開き直さずに実行できる作業である。
4. **人への確認**: 調整役が、上の分類ごとの選択肢を人に示す。目標を緩める選択肢は、置かない。

## Loop-Back Log

この実行では、loop-back は 0 回（空）。追記専用。再入のときは Modify を選び、Redo は使わない。

## ブラウザの検証の場所

画面のテストは、本物のブラウザのエンジン（Playwright の Chromium と WebKit）で動いた。Node や DOM の代用の統合テストは、画面の振る舞いの証拠にしていない。

## 既知の不安定さ

- `Retention` の同時書き換えの試験。
- e2e の WebKit の Tab 操作が、高負荷で 1 回失敗した（単独の再実行では通る）。
- 負荷が基準を超えた PC での性能の測定（負荷平均 4〜65）。

## Assumptions & Open Questions

- [assumption] 直近の成功の記録（`logs/u8-step41-*`）は、現在の `8070b56` の作業の木に対するものとみなした。この段階の `git status` は、`aidlc/` の下の変更だけ。
