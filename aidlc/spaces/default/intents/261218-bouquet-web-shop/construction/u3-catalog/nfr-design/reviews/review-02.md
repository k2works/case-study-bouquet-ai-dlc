## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD24 | 「押さえる操作は、ひとまとまりがないと誤りにする」は、作り直しのコマンドと合いません。今のコードの `ResetConfiguration` にはひとまとまりの仕組みがなく（`@Transactional` は効きません）、`SampleData` は `replaceStock`、`replaceArrivalPlan`、`placeOrder` を呼びます。そのままでは `bouquet:reset` が失敗します。RD27 の「確かめは外、そのあとひとまとまりを始める」を仕組みの部品を受け取って書くと、作り直しの組み立てはその部品がなく起動できません | 作り直しの組み立てにもひとまとまりの仕組みを入れるかを決め、RD24、RD27、LC12 の `bootstrap` に書いてください。形の番号を最後に書く今の守り（U1 の RD6）が変わらないことも書き、架空のデータを入れる試験で確かめてください | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD29 移し替えの順番 | 控えがあれば無条件に元に戻すので、データを失う道があります。(1) 控えを作る途中で PC が止まると、途中までの控えで無事な元のファイルを上書きします。(2) 控えが残ったまま `bouquet:reset` をすると（作り直しは控えを見ません）、次の起動で古いデータが作り直したデータを上書きします。(3) 移し替え後に控えを消せなかった場合も、後の起動で古いデータに戻り、その間の保存が消えます。失敗して戻したあとに控えを消すかも書かれていません | 控えは別の名前に書き切ってから、名前の変更で `*.migrating` にすると決めてください。元に戻すのは形の番号が 6 になっていないときだけにし、戻したあとと成功のあとは控えを消し、消せなければ起動を止めてください。作り直しのコマンドは控えを消す（または止まる）と決め、ほかのプロセスがファイルを開いていないことを確かめてから戻してください | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC7 | 花束の保存を画面が待つ時間は、今の `app.js` の 10 秒のままです。写真の確かめ直しは、席を最大 5 秒待ち、上限の写真の確かめに最大 5 秒、行を押さえるのに最大 3 秒かかります。10 秒を超えると画面は「結果が分からない」を示しますが、保存は後で成り立つことがあります。花束名は重なってよいので、押し直すと同じ花束が 2 件できます | 写真を取り替える花束の保存は、画面が待つ時間を延ばしてください（例：15 秒以上）。または、待つ時間の合計が 10 秒に収まるように席の待ち時間を短くしてください。時間の内訳を設計に書いてください | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD29 手順 2 と 3 | H2 2.2.224 で実行して確かめると、ふつうに開いて読んで閉じるだけでファイルのバイトが変わり、`ACCESS_MODE_DATA=r` で開くと変わりません。このままでは「重なりがあると止まり、ファイルは変えない」と、形の番号 4 以前のファイルを変えないことが満たせません | 形の番号と名前の重なりを調べるつなぎは、`ACCESS_MODE_DATA=r` で開くと書いてください | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC10 | 「`bouquet:reset` はファイルを新しく作る」は事実と違います。今の `DatabaseSchema.rebuild` は同じファイルの表を消して作り直します。写真 10 枚を入れて表を消すと、閉じたあともファイルは約 15 MB で、`SHUTDOWN COMPACT` をすると約 12 KB でした。また、詰めるのを受け付けを止める前に行うと、処理中の保存が失敗します | 作り直しでも詰める（またはファイルを消してから作る）と直してください。詰めるのは、Web の受け付けが止まったあと、つなぎを閉じる前と書いてください。強制終了のときは詰まらないことも書いてください | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/traceability.json > NFR13.8 の target | 「形の番号 5 のファイルで止まること」は、今の NFR13.8 と RD29（形の番号 5 は移し替える）と逆です。「SC10 作り直しの時間」も SC10 にはありません | 「形の番号 5 は移し替え、4 以前は止まる」に直し、作り直しの時間を測る項目を PD17 に足して指してください | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC8 測り方 | ピークのワーキングセットは下がらない値です。起動時のピークが待っている間の使用量より高いと、前後のピークの差は増え方より小さく出て、64 MB の超過を見落とします | 確かめの前は現在の値（`WorkingSet64`）、後はピーク（`PeakWorkingSet64`）を読み、差を取ってください。起動時のピークがそれを上回るかも結果に残してください | Resolved (reviewer) |
| R-08 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD27「押し直しで花束が 2 件できないようにする」 | 印を確かめる順番が決まっておらず、写真のある保存の押し直しで働きません。(1) 1 回目が成り立つと預かった写真は捨てられる（SC9）ので、押し直しは中身なしの取り替えになり、BR20.5 の「写真が必要」の誤りになります。写真の確かめや席の `busy` が印より先でも同じです。(2) 1 回目が処理中のうちの押し直しは、印の重なりの制約に当たります。`duplicateName` のような読み替えがなく、故障になります。(3) 写真を取り替える花束の変更の押し直しは、`invalidInput` が `conflict` より先（BR19.5）なので、「`conflict` になる」という説明のとおりになりません | `registerBouquet` は、写真と欄の確かめより先に印を調べ、あれば `saved` を返すと書いてください。印の制約に当たった場合も、同じく今の花束を `saved` で返すと書いてください。変更の押し直しで預かりがない場合の答え（版の番号を先に比べて `conflict` にするなど）を決めてください。それぞれ写真ありで試験してください | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD23「待つ時間」 | 「合わせて 2 秒」を作る方法がありません。`LOCK_TIMEOUT` は 1 回の待ちごとで、`lockBouquet` と `lockMaterials` には待ち時間の引数がありません。また、行の待ちで返す `busy` は、記録の理由（OD7、NFR11.16 は席の待ちだけ）が決まっていません | 残り時間を各行の `FOR UPDATE WAIT` に渡す方法と、その受け渡し（引数か、ひとまとまりの設定か）を書いてください。行の待ちの `busy` の記録の理由も OD7 に足してください | New |
| R-10 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD29 の作り直しのコマンド | 控えと書きかけを「始める前に」消すとあり、「作り直しますか？」に答える前に消すようにも読めます。移し替えが途中で壊れたときは、控えが唯一の元のデータです | 「はい」の答えのあとに消すと書いてください | New |
| R-11 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC8 測り方の手順 5 | 起動時のピークが高かったと分かるのは確かめのあとなので、そこから「確かめるあいだ 10 ミリ秒ごとに読む」ことはできません | 毎回、確かめのあいだも今のワーキングセットを読むと書いてください | New |

> R-01 Reviewer note: 作り直しの組み立てにひとまとまりの仕組みを入れる形（RD24、Q8）が決まりました

> R-02 Reviewer note: 控えは書き切ってから名前を変え、形の番号が 6 でないときだけ戻します。作り直しは控えを消します

> R-03 Reviewer note: サーバーの待ちの内訳が 9 秒になり、送り直しの印が足されました。印の扱いの欠けは、下の新しい指摘です

> R-04 Reviewer note: 調べるときは `ACCESS_MODE_DATA=r` で開きます

> R-05 Reviewer note: 作り直しでも詰め、詰めるのは受け付けが止まったあとになりました

> R-06 Reviewer note: NFR13.8 の target が RD29 と合っています

> R-07 Reviewer note: 前は今の値、後はピークを読む形になりました

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（nfr-design） | PASS（gaps 0、orphans 0、invalid 0） | 対応の抜けはありません |
| 機能の設計と受け渡しの読み合わせ（BR20.5、BR19.5、CT3 の追加） | 保存できたら預かりを捨てる。預かりがない取り替えは `required`。`invalidInput` は `conflict` より先 | 新しい Major の根拠です |

### Summary

1 回目の 7 件は直っています。残る大きな点は、送り直しの印を調べる順番と、制約に当たったときの扱いの 1 件で、基準により READY です。Code Generation の前に直すことを勧めます。
