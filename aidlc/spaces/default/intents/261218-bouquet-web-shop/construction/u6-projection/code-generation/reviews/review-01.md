## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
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

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `mvn -B -ntp -f apps/bouquet/pom.xml test -Dgroups=u6 -Djacoco.skip=true "-Djacoco.argLine="` | Tests run: 65, Failures: 0, Errors: 0, Skipped: 0、BUILD SUCCESS | `u6` の印が付いた単体と受け付けの試験はすべて通ります。画面の試験（`*IT`）、速さの測定、カバレッジの下限は、この実行には含まれません |

### Summary

計算（例 1 から例 3）、アドレスの値の扱い、読み取りのまとまりと読み取り役の隠し方、部分の入れ替えには、動きの誤りになる重大な欠陥は見つかりませんでした。主な問題は、対応表が `OK` とする受入条件と要件の一部（AC4.3.2、AC4.3.3、AC4.3.6、AC4.4.3、NFR13.6）を、挙げた試験が実際には確かめていないことで、承認の前に人が承知しておく必要があります。
