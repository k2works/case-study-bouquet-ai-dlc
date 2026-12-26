# Construction の抜けの確認

**判定: 条件付き**。コードと試験の抜けはありません。人が確かめる項目が残っているため、自動の確認だけでは合格にできません。

作る段階（Construction）の成果物が、Unit ごとに作られて試され、品質の門がそれを守っているかを確かめました。確かめた日は 2026-12-25、対象は統合先 `claude/windows-aidlc-run`（`c9b8f7e` のコードと、`cbb5628` までの記録）です。

## 確かめたこと

| 確かめたこと | 結果 | もとにしたもの |
| :--- | :--- | :--- |
| 9 つの Unit がすべて作られ、試されている | 合っている。U1〜U9 の Code Generation はすべて承認済みで、Unit ごとの `verify -Dgroups=uN` は 9 回とも通った | 各 Unit の `code-generation/code-summary.md`、`build-and-test/test-results.md` |
| Code Generation の対応表に未解決の指摘がない | 合っている。各 Unit の traceability は pass で、レビューの指摘は直してある | 各 Unit の `code-generation/traceability.json`、`reviews/` |
| Unit をまたぐ FR、NFR、AC の確認 | **不合格（fail）**。170 件のうち 169 件が covered。uncovered は NFR9 で、U4 の NFR9.16 と U5 の NFR9.20 が人の確かめ待ち | `build-and-test/cross-unit-traceability.md` |
| Target Verification Matrix | Met 274、Not Met 0、Unverified 13、全 287 件（2026-12-25 の戻し 1 のあとの再実行。戻し 1 の前は NFR2.9 が Not Met だった。TC-CI は N/A で、この段階で CI を作った） | `build-and-test/build-and-test-summary.md` |
| CI の品質の門が、Build and Test の記録したコマンドを守っている | 合っている。GitHub Actions は PC と同じ `npx gulp bouquet:verify` を動かし、基準は下げていない | `construction/ci-pipeline/ci-config.md`、`quality-gates.md` |

## 残っているもの

| 項目 | 中身 | 持ち主 |
| :--- | :--- | :--- |
| 人の確かめ 13 件 | アクセシビリティの確認の表 9 件（NFR9.2、9.4、9.7、9.12、9.16、9.20、9.21、9.24、9.26）、スクリーンリーダーでの読み上げ 3 件（NFR9.5、9.8、9.11）、PC での最小の流れ 1 件 | 依頼者。手順は `build-and-test/test-results.md` |
| CI を GitHub で動かすこと | 定義は作ったが、push していないので動いていない | 依頼者（push の時期と宛先を決める） |
| 対応表の書き漏れ 2 件 | U1、U6、U7 の NFR11 の観測の細目 15 件と、AC4.1.1、4.1.2、4.1.4、4.1.6 の試験のファイル名。試験はあり、通っている | 記録だけの直し。コードの変更はない |

## 次に進めるかどうか

mvp の計画では、この段階が最後で、運用（Operation）の段階はありません。上の「残っているもの」は、どれもコードを変えずに片づけられます。人の確かめを終えずに最終承認するかどうかは、依頼者が決めます。

## 戻し 1 の記録（2026-12-25）

Build and Test の `bouquet:perf` で NFR2.9（写真 1 枚のメモリー 64 MB 以下）が 64.8 MB になり、プログレッシブの JPEG の画素数の上限を 1,200 万から 1,000 万画素に下げました（U3 の修正 1）。再実行で `bouquet:verify`（1,443 + 246 件、失敗 0）と `bouquet:perf`（24 件通過）が通り、NFR2.9 は 56.8 MB で Met（余裕 7.2 MB。見込みの 10 MB 以上には届かず、依頼者が受け入れた）。CI の定義（`ci-config.md`、`quality-gates.md`）は、この修正で変わらないため、そのまま残しました。
