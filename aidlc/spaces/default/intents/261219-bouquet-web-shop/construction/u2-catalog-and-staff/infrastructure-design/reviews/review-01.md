## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T01:10:26Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/infrastructure-design/cicd-pipeline.md > 版を上げる、戻す > 戻したときに変わること | 「U1 の版は停止中を見分けない」と「停止した担当者のログインは U1 の版でも拒まれる」が同じセルで食い違っている。U1 の `staff_member` には `is_active` 列が既にあり、U1 の F5 が停止中を見分けるので、後者が正しい。前者のまま作ると、戻したあとの確かめの期待値を誤る。 | 「U1 の版は、U1 の列 `is_active` で停止中の担当者を拒む。見分けられないのは、停止の画面、写真、店の連絡先、操作の記録の画面だけ」と書き直す。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/infrastructure-design/infrastructure-specification.md > Deployment > resource sizing と メモリの表 | `app` に 1.5 GB を割り当てるが、Docker Desktop 側の仮想マシンに必要な量（`db` 1 GB と `app` 1.5 GB で合計 2.5 GB 以上。手元の `verify` で Testcontainers を動かすときはさらに増える）を確かめる手順がない。仮想マシンが小さいと、5,000 万画素の写真でメモリ不足になり、原因が分かりにくい。Java の外で JPEG の読み手が使う 300 MB も、色の間引きのない 4:4:4 の最悪の場合は余りがほとんどなくなる。 | `require_docker` に、Docker に割り当てられたメモリが足りないときの警告を足す。入れ物のテストで使う上限の JPEG に、4:4:4 の形も含める。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/infrastructure-design/monitoring-design.md > Metrics & KPIs > 写真の置き場所の大きさ | しきい値 5 GB はあるが、誰がどこで測るかが決まっていない。Alerts にも載っておらず、見守りの表の中で唯一、測り方も知らせる先もない。 | 手順書の数え方に `du` の例を足す。または、起動のときの記録に `photos/` の大きさを残し、5 GB で警告にする。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u2-catalog-and-staff/infrastructure-design/infrastructure-specification.md > Deployment > storage（受け取り中のファイル） | 「`/tmp` を 64 MB に限る」とあるが、現在の `compose.yaml` は `tmpfs: - /tmp` で大きさの指定がない（既定は大きい）。`x-app` を共有するので、`migrate` にも同じ上限が掛かる。直す場所と書き方（`/tmp:size=64m`）が書かれていない。 | 「IaC」の欄に `x-app` の `tmpfs` を `/tmp:size=64m` にすること、`mem_limit` を `1536m` にすること、`./photos:/app/photos` の対応を足すことを明記する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage infrastructure-design | pass: true、gaps・orphans・invalid の項目はすべて空、findings_count 0 | 追跡の表と上流の ID は合っている |

**確かめたこと（指摘にしなかったもの）**

- 表の変更の戻し方は作れる。`DatabaseMigration` が `ignoreMigrationPatterns("*:future")` を持つので、U1 の版は番号 2 を適用済みでも起動できる。
- `.dockerignore` が `*` から許す形なので、`photos/` は入れ物の材料に入らない。
- `docker/test/bouquet-test.sh` はリポジトリの写しの中で動くので、テストはふだんの `photos/` に触らない。
- メモリの収支は 614+300+300+64=1,278 MB で、余り 258 MB と合っている。
- `-XX:MaxRAMPercentage` を 40 にすると、1,536 MB の 40% で約 614 MB となり、U1 の約 610 MB と同じ量になる。

### Summary

U2 の動かす場所、見守り、自動の確認と版の上げ下げは、U1 の設計の上に筋が通っており、指摘は Critical と Major がなく Minor 4 件で、実装者が設計者に質問せずに作れる。主な点は、戻したときの停止中の担当者の扱いの記述の食い違いと、メモリの前提となる Docker 側の量を確かめる手順がないこと。
