# 性能テストの手引き

**Collaborator:** aidlc-quality-agent

NFR に性能の要件（NFR1、NFR2、NFR4、NFR7 の一部）があるため作った。入力の成果物は、`code-generation-plan`、`unit-test-instructions`、`code-summary`。結果は `build-and-test-summary.md` の `## Target Verification Matrix`（`GAP-` の行）に入れた。

## Sources

- 各 Unit の `nfr-requirements/performance-requirements.md`、`scalability-requirements.md`、`nfr-design/performance-design.md`。
- 各 Unit の `code-generation/tdd-evidence.md`（測定の節）と `code-summary.md`。
- `nfr-validation-methods.md` の方法（規模のデータ、95 パーセンタイル、同じ条件での繰り返し）。

## 道具

- `./gradlew perfTest -Punit=<u1..u8>`（`src/perfTest`。Playwright と PostgreSQL の入れ物を使う。`verify` には入っていない）。
- 測定の道具: `ScalePerformance`、`StockPlanningPerformance`、`PurchasingPerformance`、`OrderingPerformance`、`BundlingPerformance`、`BundlingLoadPerformance`、`PrivacyErasurePerformance`、`PrivacyRetentionPerformance`、`PrivacyBackupPerformance`、`PrivacyRestorePerformance`、`PrivacyPlanPerformance`。

## 測り方の決まり

1. 基準の PC は U1 と同じ Mac。他の重い作業（他のプロジェクトの入れ物など）を止める。測る前と後の負荷平均を記録する。基準は 4（コア数 8 の半分）以下。
2. 規模のデータを、測るたびに作る。
3. 各測定は 3 回以上。最悪の回も記録する。1 回でも目標を超えた目標は、満たしたとしない。
4. 目標は、通すために緩めない。目標に届かないときは、定数（上限の件数、席の数など）を直して測り直す。上げる前に事業責任者に確かめる。

## 目標に届かない、または未測定のもの（測り直しの対象）

| 目標 | 状態 | 測り直しの方法 |
|---|---|---|
| NFR1.22、1.24、1.25、1.26、1.27、1.30、4.10（U5） | 目標に届かない（暦、登録、ログイン、確定の取引の通しの負荷） | `./gradlew perfTest -Punit=u5` を静かな PC で 5 回。登録とログインの 503 の枠（パスワードの確かめ）を見直す案と合わせて測る |
| NFR1.37、7.29（U6） | 通しの負荷が 3 回中 1 回しか通らない。暦の門の待ちの最悪が 2.1〜2.4 秒 | `./gradlew perfTest -Punit=u6` を静かな PC で。暦の門の席（6 席）を増やす案と合わせて測る |
| NFR1.38、1.40、1.46、7.35、7.36、7.40（U7） | 暦の門を埋めた間の 503、上限 50 件の取引の 95% が 1.5 秒を超える回、共通の門の列の待ち 5.07 秒 | `./gradlew perfTest -Punit=u7`。上限の件数を 40 件に下げる案を、20、33、40、50 件で各 20 回測る |
| NFR1.48、1.52、2.33（U8） | 求めの記録の書き込みが 55〜70 ミリ秒（目標 50）。接続の使用中の最大が 19 本（目標 18 以内） | `./gradlew perfTest -Punit=u8` を静かな PC で 3 回。接続の予算（書き込み 8、暦 6、掃除 1、担当者の確かめ 2）の組み直しも案 |
| NFR1.53、1.54、1.55、1.56、1.57、1.58、1.59、2.31（U8） | 未測定 | 5 年分の控え、古い控え 40 個の消去、戻す手順の全体（`BOUQUET_TEST_MEASURE=1 docker/test/bouquet-test.sh`）、休止中と通常の画面の遅れ（C4 S6 S7 S11 の 100 回）、1 日 1 回の処理の全体、止めたときの `status` の 5 秒 |
| NFR13.10（U8） | CI の時間は未測定 | CI Pipeline が CI を設定した後に測る |

## 期待する範囲（U1 から U4 と U5 の一部、U7 の一部、U8 の一部は目標内の記録）

- 画面の表示と保存の 95% が 2 秒以内（NFR1 の基準）。
- 暦の 95% が 3 秒以内。確定の取引の中の平均が 0.1 秒以内（U5）。
- 結束の取引の 95% が 1.5 秒以内（U7）。
- 区切りの取引が 95% で 1.5 秒以内（U8。最大 3 秒）。

## 結果の記録

測った値は、各 Unit の `tdd-evidence.md` の測定の節に回ごとに残す。この段階では再実行していない。`perfTest` は、次の段階（静かな PC で測る作業）に回す。

## 容量の見直し（推奨）

- 暦の門の席の数（6）、共通の門の席の数（8）、パスワードの確かめの枠は、得意先 50 人と担当者 10 人の通しの負荷で、足りない回がある。席の数を変える前に、接続の予算（合計 18 本）を組み直す。
- 控えの大きさは、測ったデータで約 3 MB。実際の店では数倍になりうる（設計の目安は 150 MB 以内）。

## Assumptions & Open Questions

- [assumption] 基準の PC は U1 と同じ Mac。静かな PC を用意できるかは、人の判断。
