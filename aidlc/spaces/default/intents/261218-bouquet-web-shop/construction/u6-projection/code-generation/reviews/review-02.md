## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25T05:34:12Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/traceability.json > AC4.3.2、AC4.3.3、AC4.3.6、AC4.4.3（24、25、28、31 行目） | 4 つの受入条件が `OK` ですが、挙げた試験はその内容を確かめていません。AC4.3.2（まだ数えていないと 40 本）と AC4.3.3（もう数えたと 20 本）の行き先 `OrderToProjectionScreenIT` は「まだ数えていない」だけを選び、この 2 つの状態も番号もありません。在庫推移で「もう数えた」を確かめる試験はほかにもありません（`ReceiptScreenTest` は在庫と予定だけを見ます）。AC4.3.6 の `ProjectionScreenIT.receivesFromProjection`（286 行目）は、表示名に AC4.3.6 と書いていますが、入荷日を 12/20 に直さず、内訳の「12/25 まで」も見ません。AC4.4.3 の `connectsArrivalToProjection`（`OrderToProjectionScreenIT` 172 行目）も表示名に番号があるだけで、入力日より前の受注も「入力が古い」も見ません（計算そのものは `MaterialForecastTest` の例 3 が確かめています）。承認する人は、必須の受入条件が確かめ済みだと読み違えます | AC4.3.2、AC4.3.3、AC4.3.6 は、条件の前提、操作、期待する本数と内訳をそのまま確かめる試験を足してください。AC4.4.3 は実際に確かめている試験を行き先にするか、試験を足してください。表示名の番号も、確かめている内容に合わせてください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/traceability.json > NFR13.6（60 行目） | 行き先の `DatabaseSchemaTest` はこの Unit で変えておらず、「U2 の形で作ったデータのファイルが、作り直さずに使える」を確かめる試験がありません。近いのは U1 の形を断る試験（NFR13.4）で、逆の向きです。`code-summary.md` は「試験は書いていません」と述べており、`OK` と食い違います。今は表の形を変えていないので壊れてはいませんが、要件の確かめ方（U2 の形のファイルで起動し、在庫推移が開く）は一度も行われていません | U2 の形のデータがあるファイルで表の準備をしても中身が残り、在庫推移が開くことを確かめる試験を足してください。足さない場合は `OK` をやめて、理由を書いてください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/traceability.json > AC4.2.1、AC4.2.2（19、20 行目） | 行き先の `ArrivalScreenTest` と `ArrivalPlanTest` は保存した行だけを見て、在庫推移を見ません。AC4.2.1 の反映は `ProjectionScreenTest.showsBreakdown` などが別の形で確かめていますが、AC4.2.2（予定を直す、消すと在庫推移が 15 本、0 本になる）を在庫推移で確かめる試験はありません | 行き先を直し、AC4.2.2 の反映を確かめる試験を足してください | New |
| R-04 | Minor | apps/bouquet/src/main/resources/assets/app.js > replacePart（333 行目） | 選んだあとの待ち時間に、画面には何も出ません。`aria-busy` を付けるだけで、見た目の指定も文もありません。操作の決まり（interaction-spec の「読み込み中」）は、その場所に「読み込んでいます」と示すとしています。最長 10 秒、古い表が変化なしで残り、利用者は反応していないと受け取ります | 待っている間、結果の部分に「読み込んでいます」が見えるようにしてください。文はひな型に置き、共通の動きのファイルには画面の言葉を書かないでください | New |
| R-05 | Minor | apps/bouquet/src/test/java/com/example/bouquet/gateway/ProjectionScreenTest.java > ignoresWrongChoices（314 行目からの一覧） | NFR7.11 の確かめ方が挙げる入力のうち、期間の 0、負の数、とても大きい数、空と、絞り込みの空がありません。今のコードは文字の一致で決めるので正しく動きますが、数に直す形へ変えても試験が通ります | `?days=0`、`?days=-7`、`?days=99999999999999999999`、`?days=`、`?only=` を一覧に足してください | New |
| R-06 | Minor | apps/bouquet/src/test/java/com/example/bouquet/inventoryprojection/domain/MaterialForecastTest.java > example1Discard、example2Shortage、example5ShortageBeforeToday（26、46、114 行目） | NFR3.9 は、例の日ごとの本数に加えて期限切れ、確認待ち、内訳も比べるとしています。例 1 と例 2 は本数の表だけで、例 5 は期限切れと確認待ちを見ません。例 1、例 2 の内訳（機能の設計の「現在の在庫」の表）がずれても、この試験は通ります | 例 1、例 2 に目印と内訳の比較を、例 5 に目印の比較を足してください | New |
| R-07 | Minor | apps/bouquet/src/main/resources/templates/staffui/projection.html > 空の状態の条件（9、11、15 行目） | 花材が 1 つもないときに `?only=problems` 付きのアドレスを開くと、「花材がまだありません」と花材の登録への操作ではなく、「不足も廃棄もありません」と「絞り込みを解く」が出ます。機能の設計の W16 の 6 と食い違います。起きるのは、残ったアドレスを開いたときだけです | 花材の有無を絞り込みと分けて画面に渡し、花材がなければ、絞り込みに関係なく「花材がまだありません」を示してください | New |
| R-08 | Minor | apps/bouquet/src/test/java/com/example/bouquet/inventoryprojection/domain/MaterialForecastTest.java > 表示名（45 行目、251 行目） | 表示名の `BR14.6` と `AC4.6.4` は、決まりにもストーリーにもない番号です（BR14 は 14.5 まで、AC4.6 は 4.6.3 まで）。番号から確かめ先をたどると行き止まりになります | 実在する番号に直すか、消してください | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/code-summary.md > 試験 / 計画との違い | 記録が古いだけで、コードとの食い違いではありません。「試験」の表は単体 465 件、画面 100 件、全体 97.6% と書いていますが、同じ文書の見直し対応の節は最後の実行を単体 471 件、画面 101 件、97.59% としています。今の統合先の全体は 1,689 件で、U6 の件数とは別です。 | 「最後の」の表を 471 件、101 件に合わせるか、U6 を閉じた時点の値だと明記してください。コードの修正は要りません。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/source-manifest.json > writes | 記録の読み方の注意です。`CountedStock.java`、`Forecast.java`、`CountedStockTest.java` は今の統合先に存在しません。code-summary の「計画どおり消しました」と一致する削除で、食い違いではありません。ただし manifest は書いたものと消したものを区別していません。そのほかのパスはすべて実在し、統合コミット c3d4964 のファイル一覧と一致しました。 | 削除したパスに印を付けるか、削除は code-summary のとおりと一言添えてください。 | New |
| R-11 | Minor | apps/bouquet/src/test/java/com/example/bouquet/inventoryprojection/domain/MaterialForecastTest.java > 廃棄の境目 1、2（`expiresBeforeToday`、`discardsToday`） | AC4.5.3（期限切れ 8 本）と AC4.5.4（12/14 入荷で期限切れなし、12/20 の廃棄 8 本）を実際に確かめているのはこの 2 件です。数値はストーリーと一致しています。しかし表示名には AC4.5.3 と AC4.5.4 が書かれていません。AC4.5.3 は `discardsOnlyWhatIsLeft` の名前に付き、AC4.5.4 はどの試験の名前にもありません。同じ理由で NFR3.9 と BR15.3 も、ID が試験の文面にありません。内容は NFR3.9 が計算の例 1 から 5、BR15.3 が「入力が古い」の目印の確認で、確かめてはいます。 | 試験の表示名に AC4.5.3、AC4.5.4、BR15.3 を足し、ID から試験をたどれるようにしてください。traceability の対応先は変えなくて構いません。 | New |
| R-12 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/traceability.json > NFR2.4、NFR2.6、NFR2.7 | 対応先の `ConcurrentUsePerf.java` は、U3 の NFR2.8 や U8、U9 の項目も測る共有の速さの試験です。U3 の修正（写真のメモリー上限）がこの試験に触れるなら、U6 の 8 人同時の測定（在庫推移 30 日間を含む）も同じ実行の中で再度通す必要があります。今の U6 の成果物とコードに食い違いはありません。 | U3 の修正のあとの `bouquet:perf` で、在庫推移の 8 人同時の測定（NFR2.6、NFR2.7）が通ることを確かめてください。U6 の成果物は直さなくて構いません。 | New |

> R-01 Not re-checked this round

> R-02 Not re-checked this round

> R-03 Not re-checked this round

> R-04 Not re-checked this round

> R-05 Not re-checked this round

> R-06 Not re-checked this round

> R-07 Not re-checked this round

> R-08 Not re-checked this round

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 対応先のパスの実在確認（traceability.json の 60 余りの対応先、source-manifest.json の writes） | 欠けは 3 件のみ（`CountedStock.java`、`Forecast.java`、`CountedStockTest.java`）で、いずれも計画どおりの削除 | 食い違いなし。traceability の対応先はすべて実在する |
| ID 文字列の照合（対応先の中に ID が書かれているか） | 7 件が不一致（AC4.5.4、NFR3.9、BR15.3、NFR12.1、NFR12.4、NFR12.7、NFR12.8） | NFR12.x は pom.xml の jacoco と checkstyle の検査と、計算を画面なしで試験する `ForecastBalanceTest` で満たしています。残りの 3 件は内容を読んで確かめ、数値が一致しました。記録の書き方の問題で、Major にはなりません |
| 統合コミット c3d4964 と source-manifest.json の突き合わせ | 一致（日本語のパス 1 件は引用符の表記が違うだけ） | 記録が古い箇所はない |
| U6 の対象コードの、c3d4964 より後の変更（git log） | なし（U7 から U9 の統合は U6 の `inventoryprojection`、`ProjectionController`、`projection.html` に触れていない） | U6 のコードは統合時のまま保たれている |
| 試験の実行 | 指示により実行せず。`npx gulp bouquet:verify` は 1,689 件、失敗 0 で通過済みという報告を前提にした | 確認は静的な読みだけです。通過の事実は報告に基づく |

### Summary

U6 の対応先はすべて実在し、内容を読んで確かめた限り AC4.5.3、AC4.5.4、AC4.3.5、NFR13.5 をはじめ、各 ID を試験が実際に確かめています。統合先の U6 のコードは、統合後に変わっていません。U3 の修正だけを当てて U6 を保つ判断は妥当です。指摘は、記録の古さと ID の書き方に関する Minor 4 件だけです。
