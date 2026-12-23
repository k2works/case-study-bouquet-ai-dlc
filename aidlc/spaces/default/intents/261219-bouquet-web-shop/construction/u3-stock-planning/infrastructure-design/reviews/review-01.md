## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23T02:40:00Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/infrastructure-design/infrastructure-specification.md > 表の変更（番号 3）、cicd-pipeline.md > 版を上げる、戻す | 「表は戻さない」ので、戻した後の DB には U2 の版が知らない表の変更番号 3 が適用済みのまま残る。「U2 の版は列と索引を見ないで動く」とあるが、U2 の版が起動時に表の変更の履歴を照合して、知らない番号があると止まる作りかどうかが書かれていない。止まる作りなら、戻した後に U2 が動かず、設計の前提が崩れる。また廃棄・修正で増えた増減の行の種類が、U2 の版の読み取りや制約で受け付けられるかも書かれていない | 戻し方の節に、U2 の版が番号 3 の適用済み履歴の下で起動できる理由を書く。履歴の照合の設定が要るなら、その設定を U2 側の扱いとして明記する。U2 の版が知らない増減の種類を読んでも壊れないことを書く。入れ物の段のテスト（上げ、戻し、再び上げる）の確認項目に、戻した直後の起動と、廃棄で作った行を含む在庫予定の表示を明示する | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/infrastructure-design/infrastructure-specification.md > Infrastructure Services（接続の組、文の時間切れ） | 並べる数の上限 4 と文の時間切れ 1.5 秒が、どこで設定され、どう強制されるかが書かれていない。「組の半分」は U1 の組の大きさが 8 であることを前提にするが、その値がこの文書にない。文の時間切れは今日の作業の読み込みだけにかかる、とあるが、共有の組から取る接続に対して、読み込みごとに設定して戻すのか、別の組なのかが決まっていない。実装者が推測することになる | U1 の組の大きさの値を引いて 4 が半分になることを示す。上限 4 は設定の値かコード内の定数かを決める。文の時間切れが今日の作業の読み込みにだけ及び、ほかの画面の接続を汚さない方法（取引の中だけの設定など）を 1 行で書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/infrastructure-design/traceability.json > upstream_ids | NFR 設計の traceability にある NFR1.1、NFR1.9、NFR10.11、NFR11.6、NFR11.7、NFR12.4、NFR15.4 が、この段の対応表にない。うち NFR10.11（断った理由を数える）は monitoring-design の `stock.rejected`、NFR11.6、NFR11.7、NFR12.4、NFR15.4 は cicd-pipeline の端から端の段（axe、幅 768 と 1,280、時計の固定）が実際に受けている | 上の 7 件を OK（対応先を明記）または N/A（理由つき）で追加する | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/infrastructure-design/traceability.json > NFR7.6、NFR7.7、NFR8.4、NFR8.5 の N/A | 「コードだけで満たす」という同じ理由で N/A にしているが、NFR8.5（種類ごとの失敗の分離）は monitoring-design の警報（今日の作業の 1 つの種類が読めない）と SLO 99%、NFR7.7 の同時 50 回は cicd-pipeline のつないだテストで確かめている。実際には対応先がある | 対応先が実在するものは N/A でなく OK にして、その段を示す。N/A のままにするなら、固有の理由を書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/infrastructure-design/cicd-pipeline.md > 段ごとに足す確かめ（単位テスト） | 失敗にする条件は計算の部分の 95% だけで、チームの決まり（全体の行の 80% 以上、NFR13.5）が U3 のこの表にも「U1、U2 のまま」とも書かれていない。95% を測る範囲（`stockplanning/calculation`）の指定もない | 全体 80% の確かめが引き続き働くことを 1 行で書き、95% の測る範囲を `stockplanning/calculation` と明記する | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u3-stock-planning/infrastructure-design/infrastructure-specification.md > Infrastructure Services（PostgreSQL 18） | 送信の印の一意の索引は「空でないものだけ」とあるが、「空」が NULL か空文字かが決まっていない。空文字が入ると一意の制約が U2 の版の書き込みと衝突し得る | 「空」を NULL と定め、部分索引の条件（`submission_key IS NOT NULL`）を明記する | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段の定義に検証ツールの指定なし） | 該当なし | 手で突き合わせた。送信の印の列と一意の索引、読みの索引、並べる数 4、文の時間切れ 1.5 秒、計算 95% は、仕様、見守り、自動の確認のどれかに落ちている |

### Summary

NFR 設計の主要な項目は、表の変更 番号 3、接続と時間切れ、見守り、自動の確認の段に落ちており、実装の骨格は足りている。残る主な懸念は 2 つで、戻した後に U2 の版が番号 3 の適用済み履歴の下で動く根拠、および並べる数と時間切れの設定場所である。どちらも設計文書に 1 から数行足せば解消でき、対応表の欠落と合わせて READY とする。
