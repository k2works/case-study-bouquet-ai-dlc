## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-27
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/code-generation/code-summary.md > 「事業責任者への確認の状況」「決めたこと」 / docs/operations.md の「日本時間の 2:00」（行 7、529、623） | 暫定値の扱いが不ぞろい。`MAX_ORDERS` 1,000 件は「事業責任者の確認」と書いてあるが、毎日 2:00 の実行、期限の消去の遅れ（通常約 2 時間、1 日抜けると約 26 時間）、控えを暗号化しないことは、確認待ちと書いていない。2:00 は docs/operations.md に確定事項として書かれ、26 時間は nfr-design/observability-design.md 行 108 にしか出ない。暗号化は「公開前の見直し」としてのみ書かれ、「控えを消した後も消す前の控えに個人情報が最長 30 日残る」ことの承認は求められていない。 | code-summary.md の「事業責任者への確認の状況」に、暫定値の一覧（2:00、約 26 時間の遅れ、1,000 件の上限、控えの暗号化なし・30 日の残り、警告の閾値）を足し、各項目を「最終確認待ち」と明記する。docs/operations.md の 2:00 の記述にも暫定の旨を添える。 | New |
| R-02 | Major | src/integrationTest/java/bouquet/privacy/RetentionTest.java > doesNotDeadlockWithOtherWriters（行 172 前後）、tdd-evidence.md | 「同時に書き換える」試験は、実際の別スレッドが乱数で受注を書き換え続けるため非決定的。製品（Retention.runChunk）が行き詰まり（40P01）か押さえの時間切れでやり直せる回数（ATTEMPTS）を使い切ると赤になる。試験は書く側の 40P01 を黙って許し、System.out に出すだけ。tdd-evidence.md と code-summary.md のどちらにも、この試験の不安定さ、再実行の回数、赤が出た記録がない（verify の緑 1 回だけが根拠）。負荷が基準を超えた PC で測った他の GAP と同じ型の弱さを、開示していない。 | 試験を複数回繰り返した結果（回数と赤の有無）を tdd-evidence.md に書く。不安定さが残るなら、そのことを開示するか、書き換えを決まった順で割り込ませる決定的な形にする。やり直しの上限に達する場合の振る舞い（失敗して次の日に回すこと）も試験で示す。 | New |
| R-03 | Minor | src/main/java/bouquet/ordering/OrderStore.java > anonymizeOfCustomer（得意先全受注の UPDATE） と anonymizeExpired | 期限の消去は注文番号の昇順で行を押さえる（`ORDER BY order_number FOR UPDATE`）が、得意先の消去の `UPDATE ... WHERE customer_id` は行の押さえる順を決めていない。2 つが同じ受注で重なると行き詰まり（40P01）になりうる。lock_timeout とやり直しで止まらず終わるが、得意先の消去側のやり直しは引き継がれているか確かめられなかった。 | 注文番号の昇順で押さえる形（`FOR UPDATE` つきの選び出し）にそろえるか、重なったときの結果を設計文書に書く。 | New |
| R-04 | Minor | src/main/java/bouquet/ordering/OrderStore.java > anonymizeExpired（`status <> 'shipped' AND delivery_date <= :cutoff`） | 出荷前（accepted、bundled）の受注も、届け日が期限以前なら期限の消去の対象になる。出荷済み以外は届け日で数える設計と読めるが、出荷前のまま期限を過ぎた受注を消してよいことは、functional-spec の規則と照らして確かめられなかった。 | BR の該当箇所（functional-spec.md 行 208 付近）と一致するか確かめ、出荷前の受注を消してよい根拠を書くか、対象から除く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/code-generation/tdd-evidence.md > 「手順ごとの赤→緑のメモ」手順 23（残り）、26（残り） | 表に「製品を壊す確かめはまだ足していない（要追加）」「未実施（要追加）」が残っている。後の「製品を壊す確かめ（手順 42）」で埋めた分もあるが、表の側の注記が更新されず、「赤を観察できなかったテストは 0 件」の一行と読み合わせると食い違って見える。製品の後に書いた試験の開示そのものは明記されており、誠実。 | 表の「要追加」を、手順 42 の結果に合わせて更新するか、取り消す。 | New |
| R-06 | Minor | src/test/java/bouquet/ArchitectureTest.java 行 95 付近 > catalog への依存 | `privacy` から `catalog` への依存を許す変更は、写真の不足の警告（RestoreRedo）のためと説明されており妥当。ただし許す範囲が層全体で、`catalog` の何を使うか（`PhotoDirectory` だけか）を縛っていない。`privacy` は `staffweb`、`cli` からしか使えないので、広がりは限定される。 | 使うのが写真の件数の読み取りだけなら、その呼び出しに限った規則を足すか、理由を ArchitectureTest のコメントに書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| PGDG 鍵の指紋の照合（Dockerfile 行 12〜20 の `B97B0AFCAA1A47F044F244A07FCC7D46ACCC4CF8`） | postgresql.org/download/linux/ubuntu/ の取得結果に同じ指紋（B97B0AFCAA1A47F044F244A07FCC7D46ACCC4CF8、鍵 ACCC4CF8）が現れた | 一致。Dockerfile が鍵を取得後に指紋を照合してから dearmor し、curl と gnupg を消す流れも妥当。code-summary.md の「公開前の見直しで確認が要る」は、今回の照合で満たされた |
| traceability.json の GAP | 12 個の NFR 項目が GAP（NFR1.48、1.52〜1.59、2.31、2.33、13.10）。note に各項目の理由が書かれ、目標は緩めていない | 手順 36〜40 の `[ ]` 5 件と一致し、code-summary.md、tdd-evidence.md の記述とも整合する。GAP を隠していない |
| 単体 369 / 統合 840 / e2e 209、docker 569/0（logs/u8-step41-verify.txt、u8-step41-docker.txt） | ログは自分では再実行していない（負荷と所要時間のため）。成果物の記述と、tdd-evidence の経過は整合している | 実行の主張は成果物の記述どおりに受け取る。再実行はしていない旨を、ここに記す |

### Summary

消去の手順（記録を先に書く、得意先を休止してから出荷前を確かめる、1 つの取引で消す、止まった求めの続き）、バックアップと戻し（`--force-rollback`、取り込みの再開、消し直し）、GAP の扱い、PGDG の指紋は、いずれも成果物に沿っていて、設計どおり実装されていると判断した。Major は 2 件（暫定値の確認待ちの記載がそろっていないこと、Retention の同時書き換え試験の不安定さが開示されていないこと）で、READY の範囲（2 件以下）に収まる。ただし、この 2 件はゲートの前に直すことを勧める。
