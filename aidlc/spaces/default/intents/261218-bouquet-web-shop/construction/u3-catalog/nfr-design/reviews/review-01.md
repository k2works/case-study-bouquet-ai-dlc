## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD24 | 「押さえる操作は、ひとまとまりがないと誤りにする」は、作り直しのコマンドと合いません。今のコードの `ResetConfiguration` にはひとまとまりの仕組みがなく（`@Transactional` は効きません）、`SampleData` は `replaceStock`、`replaceArrivalPlan`、`placeOrder` を呼びます。そのままでは `bouquet:reset` が失敗します。RD27 の「確かめは外、そのあとひとまとまりを始める」を仕組みの部品を受け取って書くと、作り直しの組み立てはその部品がなく起動できません | 作り直しの組み立てにもひとまとまりの仕組みを入れるかを決め、RD24、RD27、LC12 の `bootstrap` に書いてください。形の番号を最後に書く今の守り（U1 の RD6）が変わらないことも書き、架空のデータを入れる試験で確かめてください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD29 移し替えの順番 | 控えがあれば無条件に元に戻すので、データを失う道があります。(1) 控えを作る途中で PC が止まると、途中までの控えで無事な元のファイルを上書きします。(2) 控えが残ったまま `bouquet:reset` をすると（作り直しは控えを見ません）、次の起動で古いデータが作り直したデータを上書きします。(3) 移し替え後に控えを消せなかった場合も、後の起動で古いデータに戻り、その間の保存が消えます。失敗して戻したあとに控えを消すかも書かれていません | 控えは別の名前に書き切ってから、名前の変更で `*.migrating` にすると決めてください。元に戻すのは形の番号が 6 になっていないときだけにし、戻したあとと成功のあとは控えを消し、消せなければ起動を止めてください。作り直しのコマンドは控えを消す（または止まる）と決め、ほかのプロセスがファイルを開いていないことを確かめてから戻してください | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC7 | 花束の保存を画面が待つ時間は、今の `app.js` の 10 秒のままです。写真の確かめ直しは、席を最大 5 秒待ち、上限の写真の確かめに最大 5 秒、行を押さえるのに最大 3 秒かかります。10 秒を超えると画面は「結果が分からない」を示しますが、保存は後で成り立つことがあります。花束名は重なってよいので、押し直すと同じ花束が 2 件できます | 写真を取り替える花束の保存は、画面が待つ時間を延ばしてください（例：15 秒以上）。または、待つ時間の合計が 10 秒に収まるように席の待ち時間を短くしてください。時間の内訳を設計に書いてください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/reliability-design.md > RD29 手順 2 と 3 | H2 2.2.224 で実行して確かめると、ふつうに開いて読んで閉じるだけでファイルのバイトが変わり、`ACCESS_MODE_DATA=r` で開くと変わりません。このままでは「重なりがあると止まり、ファイルは変えない」と、形の番号 4 以前のファイルを変えないことが満たせません | 形の番号と名前の重なりを調べるつなぎは、`ACCESS_MODE_DATA=r` で開くと書いてください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC10 | 「`bouquet:reset` はファイルを新しく作る」は事実と違います。今の `DatabaseSchema.rebuild` は同じファイルの表を消して作り直します。写真 10 枚を入れて表を消すと、閉じたあともファイルは約 15 MB で、`SHUTDOWN COMPACT` をすると約 12 KB でした。また、詰めるのを受け付けを止める前に行うと、処理中の保存が失敗します | 作り直しでも詰める（またはファイルを消してから作る）と直してください。詰めるのは、Web の受け付けが止まったあと、つなぎを閉じる前と書いてください。強制終了のときは詰まらないことも書いてください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/traceability.json > NFR13.8 の target | 「形の番号 5 のファイルで止まること」は、今の NFR13.8 と RD29（形の番号 5 は移し替える）と逆です。「SC10 作り直しの時間」も SC10 にはありません | 「形の番号 5 は移し替え、4 以前は止まる」に直し、作り直しの時間を測る項目を PD17 に足して指してください | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/nfr-design/scalability-design.md > SC8 測り方 | ピークのワーキングセットは下がらない値です。起動時のピークが待っている間の使用量より高いと、前後のピークの差は増え方より小さく出て、64 MB の超過を見落とします | 確かめの前は現在の値（`WorkingSet64`）、後はピーク（`PeakWorkingSet64`）を読み、差を取ってください。起動時のピークがそれを上回るかも結果に残してください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（nfr-design） | PASS（gaps 0、orphans 0、invalid 0） | 対応の抜けはありません。target の文の誤り（NFR13.8）は検査では見つかりません |
| jshell と H2 2.2.224（メモリー上のファイル） | ふつうの開閉でバイトが変わる。読むだけの指定では変わらない。表を消しても大きさは残り、SHUTDOWN COMPACT で小さくなる | RD29 と SC10 の指摘の根拠です |
| 今のコードの読み合わせ（Inventory、Ordering、各保存先、bootstrap、gateway、app.js） | 押さえる順番は、番号の行、花束、花材、在庫、入荷予定で逆順がない。`X-XSRF-TOKEN` は今の CSRF の仕組みと合う。故障の記録は例外の文を書かないので、名前は残らない | 行き詰まる組み合わせは見つかりません。RD24 の Inventory の直し（押さえたあとに花材を確かめる）は正しいです |

### Summary

押さえる順番、写真のアドレスと CSRF、記録の扱いは今のコードと合っています。直すべき大きな点は、作り直しのコマンドがひとまとまりを持たないこと、移し替えの控えの戻し方でデータを失う道があること、写真の確かめ直しを含む保存が画面の 10 秒を超えうることの 3 件です。
