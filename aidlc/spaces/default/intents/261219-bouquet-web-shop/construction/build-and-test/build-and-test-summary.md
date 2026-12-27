# Build and Test のまとめ（Unit ① から ⑧ の全体）

**Collaborator:** aidlc-quality-agent

対象: ブランチ `pure-aidlc`、HEAD `8070b56`（Unit ⑧）。Unit のコミットは U1 `507e37f`、U2 `5e7b334`、U3 `bf35954`、U4 `f76d31b`、U5 `4630030`、U6 `c5589d8`、U7 `514fba7`、U8 `8070b56`。

**結論: 成功とは言えない（失敗の判定）。** ビルドとテストの命令は成功し、全体の行の通過も目標を超えた。しかし、性能と同時実行の目標に、`Not Met` が 17 件、`Unverified` が 15 件ある。目標は緩めていない。満たしたことにもしていない。

## Sources

- 入力の成果物: `code-generation-plan`（8 Unit 分の `construction/u*/code-generation/code-generation-plan.md`、各 `## Testing Contract`）、`unit-test-instructions`（8 Unit 分の `unit-test-instructions.md`）、`code-summary`（8 Unit 分の `code-summary.md`）。
- 目標の元: 各 Unit の `nfr-requirements/*.md` と `nfr-design/*.md`、各 Unit の `code-generation/traceability.json` と `tdd-evidence.md`。
- 実行の証拠: `logs/u8-step41-verify.txt`、`logs/u8-checkpoint-verify.txt`、`logs/u8-step41-docker.txt`、`build/reports/jacoco/test/jacocoTestReport.xml`。
- 追跡: `aidlc engine sensor-traceability --stage build-and-test` の出力（`cross-unit-traceability.md` に写した）。
- `aidlc-state.md`: Test Strategy は Standard、Scope は mvp、Construction Autonomy Mode は autonomous、`ci-pipeline` は EXECUTE で `[ ]`（未実施）。

## Assumptions & Open Questions

- 重い全体の実行（`./gradlew verify` 約 19 分、`docker/test/bouquet-test.sh`、`perfTest`）は、この段階で再実行していない。直近の成功実績のログを証拠として引いた。実行したのは軽い確認（全ソースセットのコンパイル）だけ。
- [assumption] 性能の目標（NFR1 と NFR2 の測定）のうち、`Met` としたものは、各 Unit の `perfTest` の記録（`tdd-evidence.md`）による。最終の HEAD では `perfTest` を再実行していない（`perfTest` は `verify` に入っていない）。前の Unit の測定は、その後の Unit の追加で変わりうる。
- [assumption] U6 の `traceability.json` は、ID を 15 件しか持たない（センサーの書き込みが「記録の中に書く」という理由で何も書かなかったため、手で書いた）。U6 固有の NFR の ID（31 件）は、どの `traceability.json` にも行がないため、`Unverified` とした。
- 人の判断待ち: 事業責任者の確認待ちの暫定値（U7 と U8 の `code-summary`）、`MAX_ORDERS` の引き上げ、PGDG の鍵の指紋の公開前の確認、静かな PC での測り直し、暦の門の席の数。

## 全体の状態

| 項目 | 状態 | 証拠 |
|---|---|---|
| ビルド（コンパイル） | 成功 | `./gradlew compileJava compileTestJava compileIntegrationTestJava compileE2eTestJava compilePerfTestJava --offline -q`、終了 0（この段階で実行） |
| 全体の検証 `./gradlew verify` | 成功（直近の記録） | `logs/u8-step41-verify.txt`: 単体 369、統合 840、画面 209、失敗 0、18 分 52 秒。`logs/u8-checkpoint-verify.txt`: `exit_code=0` |
| 入れ物での通し | 成功（直近の記録） | `logs/u8-step41-docker.txt`: 成功 569、失敗 0 |
| 全体の行の通過 | 92.5%（12,347 行 / 13,345 行）、目標 80% 以上 | `jacocoTestReport.xml`。`totalCoverage` が `verify` の中で通った |
| 速さの測定 `perfTest` | 目標に届かない回が残る | 各 Unit の `tdd-evidence.md`。下のマトリクスの `Not Met` の行 |

## テスト種別の一覧

| 種別 | 置き場 | 命令 | この段階の指示書 |
|---|---|---|---|
| 小さなテスト（計算を含む） | `src/test` | `./gradlew test` | `build-instructions.md`、各 Unit の `unit-test-instructions` |
| つないだテスト（本物の PostgreSQL） | `src/integrationTest` | `./gradlew integrationTest` | `integration-test-instructions.md` |
| ブラウザのテスト（Playwright の Chromium と WebKit） | `src/e2eTest` | `./gradlew e2eTest` | `integration-test-instructions.md` |
| 入れ物での通し（上げ下げ、戻し、`pg_restore`） | `docker/test/bouquet-test.sh` | `docker/test/bouquet-test.sh` | `integration-test-instructions.md` |
| 速さの測定 | `src/perfTest` | `./gradlew perfTest -Punit=<u1..u8>` | `performance-test-instructions.md` |
| 安全の確かめ | 各テストの中、ArchUnit、`docker/test` | `./gradlew verify` | `security-test-instructions.md` |

Test Strategy は Standard なので、必須は `integration-test-instructions.md` だけ。NFR に性能と安全の要件があるため、`performance-test-instructions.md` と `security-test-instructions.md` も足した。

## 範囲の期待

- 全体の行: 80% 以上（チームの規則と Testing Contract）。実測 92.5%。
- 計算のパッケージ: パッケージごとに 95% 以上（`calculationCoverage`）。`verify` の中で通った。
- Unit ごとの数値の目標はない。Unit だけの命令では全体の行の目標を確かめられない。全体の `verify` が証拠になる。

## Target Verification Matrix

目標の一覧は、全 Unit の `nfr-requirements`、`nfr-design`、`## Testing Contract` から作った。NFR の 296 件の ID のうち、次の規則でまとめた。

- 同じ Unit、同じ区分で、判定と証拠が同じものは、1 行に ID を並べた（行の Target ID は `G-` で始まる）。区分は、A = NFR1（性能）、B = NFR2（規模）、C = NFR3 から NFR8（安全）、D = NFR9 から NFR15（信頼性と観測）。
- 目標に届かない、または測れていない ID は、1 件 1 行にした（`GAP-` で始まる）。
- Evidence の `traceability` は、その Unit の `code-generation/traceability.json` の行を指す。`tdd-evidence` は、同じ場所の `tdd-evidence.md` を指す。

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
|---|---|---|---|---|---|---|
| BT-01 | Testing Contract（team）: コードの行の 80% 以上 | 全体の行 80% 以上 | 92.5%（12,347 / 13,345 行） | `jacocoTestReport.xml`、`totalCoverage`（`logs/u8-step41-verify.txt`） | build-and-test | Met |
| BT-02 | 各 Unit の `unit-test-instructions`: 計算のパッケージ 95% 以上 | パッケージごとに 95% 以上 | `calculationCoverage` が通った | `logs/u8-step41-verify.txt` | build-and-test | Met |
| BT-03 | Testing Contract: push の前に、手元で全部のテストを通す | `./gradlew verify` が終了 0 | 単体 369、統合 840、画面 209、失敗 0。`exit_code=0` | `logs/u8-step41-verify.txt`、`logs/u8-checkpoint-verify.txt`（再実行していない） | build-and-test | Met |
| BT-04 | 各 Unit の `unit-test-instructions`、`infrastructure-design/cicd-pipeline.md`: 入れ物での通し | 失敗 0 | 成功 569、失敗 0 | `logs/u8-step41-docker.txt`（再実行していない） | build-and-test | Met |
| BT-05 | Testing Contract: CI を動かす（push の後に GitHub でも同じ確認） | CI Pipeline が CI を設定し、動かす | まだ設定されていない | CI Pipeline, later in this plan, sets up CI to run these tests before merge | ci-pipeline | N/A |
| BT-06 | Step 9: ビルド | 全ソースセットのコンパイルが成功 | 終了 0 | この段階で実行（`--offline -q`） | build-and-test | Met |
| BT-07 | NFR（ブラウザの画面）: 画面の振る舞いは本物のブラウザで確かめる | Chromium と WebKit の本物のエンジンで通る | `e2eTest` 209 件が成功（Playwright。DOM の代用ではない） | `logs/u8-step41-verify.txt` | build-and-test | Met |
| BT-08 | Testing Contract: TDD（失敗するテストを先に書く） | 各手順で赤を先に観測 | U6 は手順 7〜13、17〜20、24、25、3 で赤を観測していない（自己申告）。ほかの Unit の赤の記録は、この段階で全件を読み直していない | 各 Unit の `tdd-evidence.md`、`u6-delivery-change/code-generation/memory.md` | build-and-test | Unverified |
| G-U1-A | U1 `nfr-requirements/performance-requirements.md`: NFR1.1 から NFR1.5 | 画面の表示、保存、ログイン、在庫予定の計算の 95% が目標内 | 目標内（U1 の記録） | traceability（`ScalePerformance` ほか）、`tdd-evidence` | build-and-test | Met |
| G-U1-B | U1 `scalability-requirements.md`: NFR2.1、NFR2.2、NFR2.3 | 規模のデータで目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U1-C | U1 `security-requirements.md`: NFR3.1〜3.6、NFR4.1〜4.4、NFR5.1〜5.3、NFR6.1、NFR7.1、NFR7.2、NFR8.1 | 認証、入力、依存、記録の目標を満たす | 満たす（テストが `verify` で成功） | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U1-D | U1 `reliability`、`observability`: NFR9.1〜9.3、NFR10.1〜10.6、NFR11.1、NFR11.2、NFR12.1、NFR12.2、NFR13.1〜13.3、NFR14.1〜14.3、NFR15.1、NFR15.2 | 戻し、観測、記録の目標を満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U2-A | U2: NFR1.6〜1.9 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U2-B | U2: NFR2.4〜2.6 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U2-C | U2: NFR3.7〜3.12、NFR4.5〜4.7、NFR5.4、NFR6.2、NFR7.3〜7.5、NFR8.2、NFR8.3 | 満たす | 満たす | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U2-D | U2: NFR9.4〜9.8、NFR11.3〜11.5、NFR12.3、NFR13.4、NFR14.4、NFR14.5、NFR15.3 | 満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U3-A | U3: NFR1.10〜1.15 | 目標内 | 目標内 | traceability（`StockPlanningPerformance` 4/4）、`tdd-evidence` | build-and-test | Met |
| G-U3-B | U3: NFR2.7〜2.9 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U3-C | U3: NFR3.13〜3.15、NFR4.8、NFR7.6〜7.8、NFR8.4、NFR8.5 | 満たす | 満たす | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U3-D | U3: NFR9.9、NFR13.5、NFR14.6 | 満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U4-A | U4: NFR1.16〜1.21、NFR1.23 | 目標内 | 目標内（`PurchasingPerformance` 4/4） | traceability、`tdd-evidence` | build-and-test | Met |
| G-U4-B | U4: NFR2.10〜2.13 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U4-C | U4: NFR3.16〜3.19、NFR4.9、NFR5.6、NFR6.4、NFR7.9〜7.14、NFR8.6 | 満たす | 満たす | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U4-D | U4: NFR9.10、NFR13.6、NFR14.7 | 満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U5-A | U5: NFR1.28、NFR1.29 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U5-B | U5: NFR2.14〜2.18 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U5-C | U5: NFR3.20〜3.30、NFR4.11、NFR4.12、NFR5.7〜5.10、NFR6.5、NFR7.15〜7.23、NFR8.7 | 満たす | 満たす | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U5-D | U5: NFR9.11、NFR13.7、NFR14.8 | 満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U6-A | U6: NFR1.31〜1.36（U6 固有。追跡に行がない） | 目標内 | ID ごとの結果が追跡に残っていない。U6 の `code-summary` は手順 29、31、33 が目標内と書く | `u6-delivery-change/code-generation/code-summary.md`（`traceability.json` に行なし） | build-and-test | Unverified |
| G-U6-B | U6: NFR2.19〜2.22（追跡に行がない） | 目標内 | 同上 | 同上 | build-and-test | Unverified |
| G-U6-C | U6: NFR3.31〜3.37、NFR4.13、NFR5.11、NFR6.6、NFR7.24〜7.28、NFR7.30、NFR8.8（追跡に行がない） | 満たす | 同上。テスト自体は `verify` に入っている | 同上 | build-and-test | Unverified |
| G-U6-D | U6: NFR9.12、NFR10.24、NFR13.8、NFR14.9（追跡に行がない） | 満たす | 同上 | 同上 | build-and-test | Unverified |
| G-U7-A | U7: NFR1.39、NFR1.41〜1.45 | 目標内 | 目標内（`BundlingPerformance` の範囲 B、C） | traceability、`tdd-evidence` | build-and-test | Met |
| G-U7-B | U7: NFR2.23〜2.27 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U7-C | U7: NFR3.38〜3.43、NFR4.14、NFR5.12、NFR6.7、NFR7.31〜7.34、NFR7.37〜7.39、NFR8.9 | 満たす | 満たす | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U7-D | U7: NFR9.13、NFR10.29、NFR10.34、NFR13.9、NFR14.10 | 満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U8-A | U8: NFR1.47、NFR1.49〜1.51 | 目標内 | 目標内（期限の消去、控えの作成、一覧の読み取り） | traceability、`tdd-evidence` | build-and-test | Met |
| G-U8-B | U8: NFR2.28〜2.30、NFR2.32 | 目標内 | 目標内 | traceability、`tdd-evidence` | build-and-test | Met |
| G-U8-C | U8: NFR3.44〜3.54、NFR4.15〜4.17、NFR5.13、NFR6.8、NFR7.41〜7.51、NFR8.10 | 満たす | 満たす | traceability、`logs/u8-step41-verify.txt` | build-and-test | Met |
| G-U8-D | U8: NFR9.14〜9.22、NFR10.35〜10.43、NFR11.17〜11.19、NFR12.9、NFR14.11〜14.15、NFR15.9、NFR15.10 | 満たす | 満たす | traceability、`logs/u8-step41-docker.txt` | build-and-test | Met |
| G-U3-NA | U3: NFR5.5、NFR6.3（U1 の振る舞いに引き継いだ） | U1 の NFR5.x と NFR6.1 が満たされる | U3 は別の測定を持たない。U1 の `G-U1-C` が元 | U3 `traceability.json`（`N/A`、target は `u1-walking-skeleton`） | build-and-test | N/A |
| GAP-NFR1.22 | U4 の NFR1.22 の「U5 の通しの測定」 | U5 の通しの測定が目標内 | 目標に届かない（U5 の手順 58） | U5 `code-summary.md`（測定の表）、`traceability.json` | build-and-test | Not Met |
| GAP-NFR1.24 | U5 NFR1.24 | 暦の表示の 95% が 3 秒以内 | 95% が 2.96 秒と 5.6 秒（回による）。最初の 50 件が同時に暦を計算する | U5 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.25 | U5 NFR1.25 | 確定の取引の中の平均が 0.1 秒以内 | 通しの負荷で 325 ミリ秒、640 ミリ秒。通常の場合は 97〜121 ミリ秒 | U5 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.26 | U5 NFR1.26 | 断りの案内が目標内 | この負荷では断りが出ず、直接の測定がない | U5 `traceability.json` | build-and-test | Unverified |
| GAP-NFR1.27 | U5 NFR1.27 | 登録とログインの 95% が 2 秒以内 | 登録 3.5〜6.0 秒、ログイン 4.6〜6.4 秒 | U5 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.30 | U5 NFR1.30 | 通しの負荷が目標内 | 一部が届かない（手順 58） | U5 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR4.10 | U5 NFR4.10 | 同時 50 件とヒープの目標 | 同時 50 件の登録の 95% が 3.5〜6.0 秒。ヒープの目標も届かない | U5 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.37 | U6 NFR1.37 | 通しの負荷（得意先 50 人と担当者 10 人）が目標内 | 3 回中 1 回しか通らない。静かな PC で未測定 | U6 `traceability.json` の `gaps`、`code-summary.md` | build-and-test | Not Met |
| GAP-NFR7.29 | U6 NFR7.29 | 暦の門の待ちの確かめの 95% が 2 秒以内 | 待ちの最悪 2.1〜2.4 秒。2 秒を超える回がある | U6 `traceability.json` の `gaps` | build-and-test | Not Met |
| GAP-NFR1.38 | U7 NFR1.38 | 暦の門を埋めた間の結束指示が `lock-timeout` にならない（503 が出ない） | 503 が範囲 B で 6、3、4 件、範囲 C で 3、11、4 件 | U7 `code-summary.md`、`tdd-evidence.md` | build-and-test | Not Met |
| GAP-NFR1.40 | U7 NFR1.40 | 上限の件数の取引の 95% が 1.5 秒以内 | 上限 50 件で、範囲 C の回 2 が 1.46 秒、回 3 が 1.67 秒 | U7 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.46 | U7 NFR1.46 | 得意先 50 人と社内 10 人の通しの負荷が目標内 | 範囲 B の 6 回のうち 1 回は `lock-timeout` 1 件と列の待ち 5.07 秒 | U7 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR7.35 | U7 NFR7.35 | 共通の門で `lock-timeout` 0、列の待ちが 5 秒以内 | 上の 1 回で `lock-timeout` 1 件、列の待ち 5.07 秒 | U7 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR7.36 | U7 NFR7.36 | 接続の予算を崩さない | 暦の門を埋めた間の 503 が残る（NFR1.38 と同じ原因） | U7 `tdd-evidence.md` | build-and-test | Not Met |
| GAP-NFR7.40 | U7 NFR7.40 | 通しの負荷の確かめが通る | 試験が回 2、回 3 で赤（U8 の記録） | U7 `tdd-evidence.md`、U8 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.48 | U8 NFR1.48 | 求めの記録の書き込み 1 回が 95% で 50 ミリ秒以内 | 試験の道具で 55〜70 ミリ秒。製品と同じ書き方の実測は 9.7 ミリ秒以下 | U8 `code-summary.md`、`tdd-evidence.md` | build-and-test | Not Met |
| GAP-NFR1.52 | U8 NFR1.52 | 接続の使用中の最大が 18 本以内 | 3 回のうち回 3 で 19 本（負荷平均 12.9〜21）。回 1、回 2 は 14 本、17 本 | U8 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR2.33 | U8 NFR2.33 | 同上（接続の予算の規模の目標） | 同上 | U8 `code-summary.md` | build-and-test | Not Met |
| GAP-NFR1.53 | U8 NFR1.53 | 5 年分の控えの目標 | 未測定 | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR1.54 | U8 NFR1.54 | 古い控え 40 個の消去の 95% が目標内 | 未測定（一覧の読み取りだけ目標内） | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR2.31 | U8 NFR2.31 | 同上（規模の目標） | 未測定 | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR1.55 | U8 NFR1.55 | 戻す手順の全体の時間が目標内 | 全体は未測定。`pg_restore` の段だけ 5.9〜6.8 秒 | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR1.56 | U8 NFR1.56 | 休止中の画面の遅れが目標内 | 未測定 | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR1.57 | U8 NFR1.57 | 1 日 1 回の処理の全体が目標内 | 全体を 1 つの処理として測っていない（期限の消去の部分は目標内） | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR1.58 | U8 NFR1.58 | 通常の画面の遅れ、C4 S6 S7 S11 の 100 回 | 未測定 | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR1.59 | U8 NFR1.59 | 止めたときの `status` が 5 秒以内 | 未測定（`status` 単体は 0.15 秒以下） | U8 `code-summary.md` | build-and-test | Unverified |
| GAP-NFR13.10 | U8 NFR13.10 | CI の時間の目標 | push の指示がなく未測定。CI は CI Pipeline が設定する | U8 `traceability.json`（`build.gradle.kts`） | build-and-test | Unverified |

### 判定の内訳

| Verdict | 件数（行） | 含む ID の数 |
|---|---|---|
| Met | 34 | 267 件の NFR の ID（`G-` の 28 行）と、`BT-01`、`BT-02`、`BT-03`、`BT-04`、`BT-06`、`BT-07` |
| Not Met | 17 | 17 件の NFR の ID（`GAP-` の行） |
| Unverified | 15 | `GAP-` の 10 行、U6 の `G-U6-*` の 4 行（31 件の ID）、`BT-08` |
| N/A | 3 | `BT-05`（CI Pipeline が持つ）、`G-U3-NA`（2 件の ID。U1 の行が元） |
| 合計 | 69 行 | |

`Pending` の判定は残っていない。

## 準備の評価

| 項目 | 評価 | 理由 |
|---|---|---|
| ビルドの準備 | 準備できている | コンパイルが成功した。`gradle.lockfile` の変更なし |
| テストの準備 | 準備できている | `verify` と入れ物の通しが成功。行の通過 92.5% |
| 性能の準備 | 準備できていない | `Not Met` 17 件と `Unverified` 10 件。測定は負荷平均 4 から 65 の PC で行ったため、静かな PC での測り直しが要る |
| 配置の準備 | 判定の対象外 | 手元の PC だけで動かす。自動の配置はしない（チームの規則）。CI は CI Pipeline がこれから設定する |

## Known limitations

1. **性能の目標が届かない、または未測定**: 上のマトリクスの `GAP-` の行。U5 の暦と登録とログインと確定の取引、U6 の通しの負荷、U7 の結束の上限と暦の門の 503、U8 の接続の最大 19 本と未測定の 9 件。目標は緩めていない。
2. **測定の環境**: 測定は、他のプロジェクトも動く PC（負荷平均 4 から 65）で行った。目標に届かない原因の一部は環境の可能性があるが、記録は静かな PC の再測定を含まないため、満たしたことにはしない。
3. **不安定さ**: 同時書き換えの `Retention` のテストは、不安定になりうる（U8）。e2e の WebKit の Tab 操作は、高負荷で 1 回失敗した。単独の再実行では通る。`u8-checkpoint-verify-1-failed.txt`（終了 1）は、再実行で `exit_code=0` になった。
4. **最終の HEAD で再測定していない性能**: `Met` とした NFR1 と NFR2 の測定は、各 Unit の時点の記録による。`perfTest` は `verify` に入っていない。
5. **U6 の追跡の欠け**: U6 の `traceability.json` は 15 件の ID しか持たない。固有の 31 件の NFR の ID は、追跡の行がなく `Unverified`。
6. **人の判断待ちの暫定値**: 毎日の控えと 1 日 1 回の処理の実行時刻（日本時間の 2:00）、期限の消去の遅れ（最大で約 26 時間）、`ErasureLimits.MAX_ORDERS`（1,000 件）、`docs/operations.md` の暫定の値。事業責任者の確認待ち。PGDG の鍵の指紋は公開前の見直しで確認が要る。
7. **ブラウザの検証**: 画面のテストは本物のブラウザ（Playwright の Chromium と WebKit）で動いた。Node や DOM の代用ではない。
8. **CI**: CI Pipeline が未実施。CI の目標は、そこが持つ。

## Review

`aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/build-and-test/`
