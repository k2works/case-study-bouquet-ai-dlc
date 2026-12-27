## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-26 (依頼文に `Date for this review:` の行がなかったため、セッションの日付を使用)
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/nfr-requirements/observability-requirements.md > NFR10.40 (2)、NFR15.9。reliability-requirements.md > NFR7.51、末尾の「設計者の仮置き」(5)(6)。security-requirements.md > NFR4.17。tech-stack-decisions.md > TD-10 の選ばなかったもの（求めの記録を 1 つの追記のファイルにする） | 調整役が推奨どおり進めると決めた 4 件（遅れ約 26 時間、保存場所が読めない故障時の番号の重なり、控えの 30 日残りと暗号化なし、求めの記録の 1 求め 1 ファイル）が、成果物では「事業責任者に確認」「確認の問い 1〜4」のまま未決として書かれている。決めた値と決めた者が残っていない。また「確認の問い 1〜4」の番号は、NFR 成果物にも functional-design にも定義がなく（functional-design は「未決の問い」の表で番号なし）、どれが問い 1 から 4 かをたどれない。さらに performance-requirements.md の冒頭は「質問は立てない」と書き、他のファイルと食い違う | 4 件を 1 か所（例: tech-stack-decisions.md か reliability の末尾）に表で並べ、問いの番号、決めた内容（推奨どおり）、残る限り、見直す契機（例: 公開前、事業責任者の異議）を書く。各 NFR の「事業責任者に確認」は、その表への参照に直す。「質問は立てない」の文は、4 件の確認の問いがあることに合わせて直す | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/nfr-requirements/performance-requirements.md > NFR1.52。reliability-requirements.md > NFR7.48 (4)。scalability-requirements.md > NFR2.30、NFR2.33 | 接続の予算（20 本のうち最悪 17 本。U7 の NFR 7.36）を崩さない根拠が、成り立っていない。(a) 期限の消去を「U5 の掃除の 1 本の中、追加 0 本」とするが、U5 の掃除は確定、ログイン、保存のたびに動く別の短い取引（U5 の tech-stack-decisions）で、U8 の 1 日 1 回の処理の段ではない。U2 の写真の掃除（PhotoMaintenance）も自前の時計で動き、U8 の 6 つの段（BR50.1）に写真の掃除はない。「直列にすれば 2 本以上にならない」は、U2 と U5 の既存の動きを変えるという前提で、どこにも置かれていない。(b) 1 日 1 回の処理の勧告ロックは、処理の間（最大 60 分）持つ直接の接続が要るが、接続の数に入っていない。`bouquet_backup` の上限 3 は、一時点の読み取りと `pg_dump` の 2 本にロックの接続を足すとちょうど 3 で、余裕がない。(c) S9 の `requestErasure`（最大 5 秒の取引。同時に最大 10 件。NFR2.33）が、どの枠の接続かが書かれていない | 期限の消去の取引と、ロックの接続、求めの取引が使う接続を、17 本の内訳のどこに数えるかを書く。U5 の掃除と U2 の写真の掃除を段にする（または排他にする）なら、U5 と U2 の側の変更として明記する。そうしない場合は、期限の消去に 1 本を足して 18 本とし、残りが 2 本になることと、足りないときの退き道を書く。ロックの接続を持つ使い手（`bouquet_app` か `bouquet_backup`）を決め、接続の上限の数え直しを NFR2.30 に書く。求めの取引は、残り 3 本の側と数え、社内 10 人の同時を含めて、接続待ちの 95% が 0.5 秒以内を確かめる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/nfr-requirements/observability-requirements.md > NFR10.40 (2)（遅れは最長で約 26 時間） | 26 時間の出どころが数えられない。期限の日の翌日の 0:00 に対象になり、同じ日の 2:00 に消すなら、通常の遅れは約 2 時間。26 時間は、期限の日の 0:00 から数えた場合か、1 日抜けた場合にしか合わない。PC が止まった日や休止を挟むと、次の起動まで延び、上限がない（functional-design の BR45.2 の note には「PC が止まっていれば次の起動まで」とある）。この数字のまま事業責任者に確かめると、判断の材料が曖昧になる | 数え始めの時点（期限の日の翌日の 0:00）、通常の遅れ（約 2 時間）、1 日抜けたときの遅れ（約 26 時間）、止まった日と休止で延びること、を分けて書く。警告の閾値（36 時間）との関係も合わせる | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/nfr-requirements/reliability-requirements.md > NFR7.45（Docker Desktop の共有ディレクトリ。名前付きの保存領域に替える） | 書き出しが PC まで届かないときの代わりを「名前付きの保存領域」とすると、`ledger/` が「PC のディレクトリ」に残るという NFR9.21 と tech-stack-decisions.md の置き場所の理由が成り立たなくなる（名前付きの領域は Docker の仮想環境の中で、`down -v` や Docker Desktop の初期化で控えと一緒に失われ得る）。書き出し 0.05 秒（NFR1.48）も、共有ディレクトリでは測っていない | 代わりの案を採るときは、NFR9.21 の文面と、消えたときの検知（BR49.3 (4) の断り）を直すことを書く。または、書き出しが届かないことを測って確かめるのを Code Generation の最初の測定の項目に置き、その結果で NFR1.48 の 0.05 秒も見直すと書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u8-privacy-and-backup/nfr-requirements/performance-requirements.md > 戻す手順の所要時間の見積もり、NFR1.55 | 高い側の見積もり約 33 分が、自ら置いた目標の 30 分を超える。要件の 1 時間（NFR9）には収まり、直す順（`pg_restore -j`、圧縮、戻す前の写し）も書かれているので、受け入れられる。ただし、高い側が目標を超える見積もりのまま「目標」と書くのは、測る前から外れが分かっている | 目標の 30 分を、測ってから確定する値（仮）と書くか、`pg_restore -j 2` を最初から既定の案とする。測る 3 回の結果を、各段の見積もりと比べる表に残す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の被覆の確認（手で照合） | 上流 NFR1 から NFR15 のすべてが target を持つ。rules.md の BR45.1 から BR52.4 の 30 個すべてが rule_links に出る。`rules_without_nfr` は空 | 要件 ID の網羅は取れている |
| NFR の連番の確認（U7 の最後の番号との照合） | NFR1.47〜1.59、NFR2.28〜2.33、NFR3.44〜3.54、NFR4.15〜4.17、NFR5.13、NFR6.8、NFR7.41〜7.51、NFR8.10、NFR9.14〜9.22、NFR10.35〜10.43、NFR11.17〜11.19、NFR12.9、NFR13.10、NFR14.11〜14.15、NFR15.9〜15.10。U7 の最後の番号の続きで、欠けも重複もない | 通し番号に問題なし |
| 見積もりの計算の確認 | T(n)=F+n×c の表（250、500、1,000 件）と、戻す手順の合計（約 6 分から約 33 分）は、表の値の合計と合う。仮の 1,000 件が高い側で 1.5 秒を超えることを、成果物自身が認め、250、500、1,000 から測って選ぶ形にしている | 暫定値の根拠は式で追え、外れたときの直す先（区切りの件数、`pg_restore -j`、圧縮）も書かれている |
| 検証の命令（コードのテスト） | 実行していない（この段階はコードがなく、成果物は文書だけ） | 該当なし |

### Summary

測れる目標（95%、秒、分、件数）、暫定値の根拠、未測定の明示、要件 ID の網羅は U7 の水準を満たし、U1 から U7 の目標と矛盾する箇所は見つからなかったので、判定は READY とする（Critical なし、Major 2 件）。ただし、接続の予算の前提（U5 と U2 の掃除を「枠」と数える根拠、ロックの接続）は成り立っておらず、4 件の確認の問いが「決めた」形で書かれていないので、この 2 件の Major は NFR Design に入る前に直すこと。
