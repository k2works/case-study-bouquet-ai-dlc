## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20T05:34:03Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-design/security-design.md > SD13 アドレスの値の扱い（花材の行と本文の箇条書き） | 花材（`material`）の表では「今の一覧にある花材の番号」とあるが、本文は「計算の答えの一覧から同じものを探す」としている。PD9 によれば計算の答えには全花材の内訳が入っているため、絞り込みで一覧から外れた花材の番号を探しても見つかってしまう。NFR7.11 は「絞り込みで外れた番号」には内訳を示さないことを求めている。 | 探す先を、絞り込みのあとに表に残る花材の一覧と明記する。外れた番号の試験（NFR7.11）を SD13 の試験にも書く。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-design/reliability-design.md > RD19 うまくいかないとき（ログインが切れていた） | 「ログインの画面へ移る」としているが、見分け方が書かれていない。GET の取得はログインの画面（200）へ転送されるだけなので、`response.redirected` などで見分けないと、ログインの画面の `main` を答えとして結果の部分に入れてしまう。今の `app.js` の `askForScreen` は POST 用で、転送先へ移る処理は `keepsInput` の中にしかない。 | 転送された答えは、結果の部分に入れずにその場所へ移る、と書く。10 秒の待ち、故障の画面、ログイン切れの 3 つを見分ける条件を RD19 に足し、ログイン切れの試験を NFR12.6 の自動の試験に入れる。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-design/reliability-design.md > RD17 の手順の疑似コード | 「今日」が、実際の今日と、ループの 1 日の両方の意味で使われている。「今日になったら…内訳の『現在の在庫』として書き留める」と、手順 1 の「今日より前なら期限切れ」は実際の今日、手順 2 の「入荷予定は今日以降だけ」も実際の今日である。ループの日と区別がつかないと、手順 1 の期限切れと廃棄予定の境目を取り違えるおそれがある。1 つの関数にまとめると、team.md の循環的複雑度 10 以下も超えやすい。 | ループの日を `day`、実際の今日を `today` と書き分ける。手順ごとの小さな関数に分ける方針を書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/nfr-design/logical-components.md > LC9 と LC11 | 「読み取り役は `inventoryprojection` の外から使わない」と決めているが、守らせる方法（パッケージ内だけの可視性、または部品の境目の試験）がない。SD15 の境目の試験は Ordering の型だけを対象にしている。また、絞り込みを LC9 は `application` の窓口、RD17 は `domain` に置いていて、置き場所が食い違っている。 | 読み取り役をパッケージ内だけの可視性にするか、境目の試験に入れる。絞り込みを `domain` が決め、窓口は受け取りだけを行うと書き揃える。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design（書き込みなし） | pass: true。gaps、orphans、invalid はすべて空 | 上流 ID の対応に漏れはない |
| 今のコードの確認（`InventoryProjection`、`Inventory`、`Ordering.getDemand`、`EntryFilter` の CSP、`checkstyle.xml`、`ScreenScriptsTest`、`DatabasePremiseTest`） | PD9 の 4 つの読み取り（`listMaterials`、`listStocks`、`listArrivalPlans`、`getDemand`）は既存の操作でそろう。CSP は `connect-src 'self'` で、取得を許す。`th:utext` の検査（checkstyle）と `innerHTML` の検査（`ScreenScriptsTest`）は実在する。U1 の SERIALIZABLE の途中保存の試験も実在する | SD14、PD9、RD18 の前提は、今のコードと食い違わない |

### Summary

Critical と Major の指摘はありません。読み取りを 4 回に固定してひとまとまりに入れ、計算を `domain` に分け、アドレスの値を決めた値だけで受ける設計は、上流の要件、CT6、CT8 と今のコードに合っています。指摘は、実装前に書き足したい Minor の 4 件（花材の絞り込み先、ログイン切れの見分け方、手順の「今日」の書き分け、読み取り役の境目）です。
