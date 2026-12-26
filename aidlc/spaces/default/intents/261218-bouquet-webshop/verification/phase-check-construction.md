# 構築（Construction）から運用（Operation）への境目の点検

**結果：条件付きで通過（CONDITIONAL PASS）**。U1〜U9 は構築と確かめが終わり、品質の関門は CI が守っています。ただし、横断の対応の未達 3 件と、確かめられていない 4 件が残っています。いずれも、オーナーの手での確かめが済んでから判定を直す項目で、持ち主と手順を下に記録します（`ci-pipeline-questions.md` の Q4）。確かめた日：2026-12-26。

## 確かめたこと

| 確かめ | 結果 | 記録 |
| :--- | :--- | :--- |
| すべての Unit の構築と、Unit の最終承認 | U1〜U9 すべて完了。各 Unit で「すべて確かめる」が成功し、オーナーが承認 | `.aidlc-construction-checkpoints/` |
| 横断の対応（FR・NFR・AC） | 未達 3 件（下の表）。どの Unit も作っていない引き継ぎ（handed-off）は 0 件 | `construction/build-and-test/cross-unit-traceability.md` |
| Build and Test の目標（301 件） | Met 296、Not Met 0、Unverified 4、N/A 1。承認済み（確かめられていない 4 件は後で確かめると明記） | `construction/build-and-test/build-and-test-summary.md` |
| CI が Build and Test の確かめを守ること | 守っている。`verifyAll` が、ビルド、lint、全テスト、カバレッジ 80% 以上、警告 0、複雑度 10 以下を実行する | `construction/ci-pipeline/quality-gates.md` |
| 負荷（20 人） | 全体の 95 番目 396 ms、誤り 0 件（手元の PC） | `construction/build-and-test/test-results.md` |

## 残っている項目（未達と未確認）

| 項目 | 状態 | 持ち主 | 直し方 |
| :--- | :--- | :--- | :--- |
| AC5.3.1 | 横断の対応の未達。U7 の手動の確かめ（7 件）の記録が未 | オーナー | 手順書の「確かめの記録」の欄に書く。済み次第、判定を直す |
| FR10.4 | 未達。AC5.3.1 が作られていないため | オーナー | AC5.3.1 の解消で解消する |
| NFR8 | 未達。検査が NFR8.56 の対象を読み違えた（`ProjectionAddressTest.java` は存在する）。10 秒の測定が未了 | オーナー | NFR8.56 の測定を行い、検査の読み違いを `cross-unit-traceability.md` に記録済み |
| NFR8.56 | Unverified。データベースを止めたとき、S-07 が 10 秒以内に専用の文章を出すことの測定が未了（仕入担当のパスワードが `.env.local` にしかないため） | オーナー | `build-and-test-summary.md` の手順 |
| NFR6.22 | Unverified。オーナーの実機の確かめ（AC5.3.1）が未 | オーナー | 同上 |
| NFR3.2 | Unverified。Chrome、Safari、Edge では動かしていない（Chromium のみ） | オーナー | 同上 |
| 読み上げソフト（T-SR） | Unverified。axe と role の自動検査のみ | オーナー | 同上 |

## 運用（Operation）への影響

今の計画に、デプロイ、環境の構築、運用の監視は含まれません（`aidlc-state.md` の Stages to Skip）。そのため、上の残りの項目が、先に進めないものを止めることはありません。push と `main` への取り込み（Pull Request、CI の最初の実行）は、オーナーの評価が終わってから、オーナーと決めます。

## この点検の範囲

機械で確かめたのは、横断の対応の検査（`sensor-traceability`）と、Build and Test の結果です。内容の正しさは、各段階の点検役とオーナーの承認によります。
