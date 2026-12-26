# Build and Test の計画 - フレール・メモワール WEB ショップ（U1〜U9）

U1〜U9 の構築がすべて終わりました。ここでは、全体を 1 回まとめて確かめます。コードは、手順 4 の負荷テスト 1 つのほかは変えません。push、Pull Request、マージは行いません。

## この計画で承認をいただくこと

| 項目 | 内容 |
| :--- | :--- |
| 新しいファイル（`aidlc/` の記録） | `build-instructions.md`、`build-and-test-summary.md`、`test-results.md`、`cross-unit-traceability.md`、`integration-test-instructions.md`（すべて `construction/build-and-test/`）。Standard の水準なので、性能と安全の手順書は別には作らず、負荷は手順 4 で扱う |
| 新しいファイル（コード） | `apps/bouquet/src/e2eTest/java/com/bouquet/LoadTest.java` の 1 つ。20 人が同時に使う負荷テスト（下の手順 4）。新しいライブラリは足さない。`build.gradle.kts` は変えない（`@Tag("speed")` を付け、今ある `measureSpeed` の仕組みで動かす。CI には含めない） |
| 今あるコードの直し | なし（手順 4 で、負荷テストが落ちたときは、その場で止めて、原因と直し方の候補を、影響の見積もりとあわせてお知らせします） |
| データベースの形、認証、本番、ライブラリ | 変えない |
| 手元でのコミット | 負荷テストと `docs/operation/bouquet/` の追記だけを、手元の今のブランチにコミットする。push、PR、マージはしない |

## 手順

- [x] Step 1: 品質の目標の一覧を作る。U1〜U9 の `nfr-requirements/`、`nfr-design/`、Testing Contract から、測れる目標（速さ、カバレッジ、警告 0、複雑度 10、アクセシビリティ、安全の確かめ、20 人の負荷）を、目標の番号、出どころ、期待値、確かめる方法、持ち主の段階で表にする
- [x] Step 2: `build-instructions.md` と `integration-test-instructions.md` を書く（準備、ビルド、検査、うまくいかないときの対処。U 間の境目の確かめ：注文から在庫・出庫予定・在庫推移・グラフまで、電話注文と WEB の注文の共有、U7 の消去の対象）
- [x] Step 3: `build-and-test-summary.md` の目標の表（Target Verification Matrix）を、実際の値は「Pending」で書く
- [x] Step 4 (Red→Green): 20 人の負荷テスト（`LoadTest`）。受注 9,000 件（1 日 100 件 × 90 日）、単品 200 件、花束 100 件の状態で、20 人が同時に、U4 の注文（確定まで）、U5 の在庫の表示と保存、U6/U9 の在庫推移（グラフ入り）、U8 の電話注文の登録、受注一覧を、30 回温めた後に 60 秒以上、くり返す。全体と画面ごとに 95 番目の値を出し、2 秒以内であること、誤りの割合を記録する。結果は `test-results.md` に書く。テストは先に書き、判定の式（95 番目 ≦ 2 秒）が合っていることを、わざと遅い処理で確かめてから、本物の画面を測る
- [x] Step 5: 「すべて確かめる」を、何もない状態から 1 回動かす（約 15 分）。ビルド、検査、全テスト、カバレッジ 80% 以上、警告 0、複雑度 10 以下を確かめ、結果を `test-results.md` に書く。手順 4 の負荷テストも続けて動かす
- [x] Step 6: 目標の表の、実際の値、証拠、判定（Met／Not Met／Unverified）を埋める。ブラウザーで確かめた項目は、実際のブラウザー（Chromium）で動かしたと書く
- [x] Step 7: 横断の対応（`cross-unit-traceability.md`）を、`aidlc engine sensor-traceability --stage build-and-test` の出力から書く。対応できていない項目があれば、そのまま挙げる
- [x] Step 8: 手順書（`docs/operation/bouquet/`）に、負荷テストの動かし方と測った値を短く足す
- [ ] Step 9: 結果をまとめて、承認の質問（承認／変更を依頼）をお送りする

## 判定のしかた

- 目標の値は変えません。届かないときは、そのまま「Not Met」と書き、原因と、影響の見積もりをつけた直し方の候補をお知らせして、直す前に判断をいただきます。
- 負荷テストは、手元の PC で、データベースだけ Docker で動かして測ります。本番の環境ではないので、結果は「この PC での値」と書きます。

## Sources

- `construction/u1-walking-skeleton/` 〜 `construction/u9-stock-chart/` の `nfr-requirements/`、`nfr-design/`、`code-generation/`
- `inception/units-generation/unit-of-work.md`（負荷テストを Build and Test で行うという決め）
