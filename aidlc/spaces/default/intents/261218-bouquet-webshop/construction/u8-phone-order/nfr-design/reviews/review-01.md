## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/reliability-design.md > 届け日を選べない花束（NFR8.69） | 「範囲が空の花束」と「範囲の外の日付」を同じ断りの形にしない、と決めているが、見分ける材料が決まっていない。既存の `DeliveryWindow.check` は、範囲が空のとき、どの日にも `TOO_EARLY` と最短の日だけを返す（最長の日は返さない）。S-12 は範囲を先に読まないので、画面が受け取る断りは、ただ早すぎる場合と見分けがつかない。「範囲の最短と最長が取れるときは日付を示し」とあるが、最長は断りに添わない。機能設計のレビュー R-03 の指摘が、設計に取り込まれないまま残っている。共有の `DeliveryWindow` や `FieldError` を変えると U4 の確かめにも及ぶ | 見分け方を 1 つ決めて書く。例 1：画面が、返った最短の日と「今日から 90 日後」（操作の初めに求めた今日）を比べ、最短が後ろなら範囲が空とみなす。例 2：登録の入口だけが、断りに範囲が空であることを示す印を添える（U4 の `FieldError` は変えない）。あわせて、範囲が空の花束と、範囲の外の日付の花束で、画面の文が違うことを確かめるテストを書く | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/reliability-design.md > 戻って送り直したとき（NFR8.68、渡し方） と security-design.md > 個人情報（アドレス） | 注意書きを、S-11 のアドレスに付けた「結果の種類」の印で渡し、「S-11 を開き直したときには出さない（一度きり）」と決めているが、アドレスの印では一度きりにできない。再読み込み、履歴からの再表示、ブックマークで、同じ印がまた付いたアドレスが開き、注意書きがまた出る。逆に、スタッフが任意の注文のアドレスに印を手で付ければ、新しく作った注文にも「先に登録済み」と出る。既存の作り（`LoginNotice` の `notice` 値）は、決まった値だけを文章に変える仕組みで、一度きりの仕組みはなく、セッションに一度だけ持たせる作り（flash）もコード上にない。個人情報を含まない点（種類だけ）は実装できるが、「一度きり」と、それを確かめるテストの形が実装できない。`notice` という名前は `LoginNotice.PARAMETER` と同じ名前になり、共通の `notice` 表示の部品とも重なる | 次のどちらかに決める。(a) 一度きりをやめ、「印が付いたアドレスを開くたびに出る」と書き換え、再読み込みで再び出ることを受け入れる（テストの期待値もそれに合わせる）。(b) 一度きりを残すなら、セッションか表に持たせる別の作りを足し、新しい表は足さない前提（V8 なし）と合うかを書く。どちらでも、印の名前（`LoginNotice` の `notice` と分ける）、受け付ける値（決まった 1 つだけ）、知らない値は無視することを書き、S-11 のテストに、印がないアドレスで注意書きが出ないことを足す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/security-design.md > 確定用の番号の取り違え（6 つの組み合わせ） | 6 つの表は、既存の動き（`OrderPlacement.place` は、同じ番号の受注の探索を発行先の確かめ `issuedTo` より先に行う。`OrderReads.isOwn` は `channel==WEB` かつ操作者が CUSTOMER のときだけ本人とみなす。`issuedTo` は操作者の種類と番号の一致、24 時間以内を確かめる）と、書かれている 6 行のどれも食い違わない。ただし、NFR 要件のレビュー N-2 が求めた 3 つの組み合わせのうち、「スタッフに発行した番号を、得意先が WEB の確定で使う（受注がまだない）」が表にない。また「`isOwn` を電話の受注を受注スタッフにだけ返す形にする」と読める書き方で、`isOwn` は `ownOrder`（得意先の自分の注文の読み取り）にも使われているので、共有の判定を直すのか、確定の 2 回目だけの判定を足すのかが決まっていない | 表に 7 行目（スタッフ発行の番号を得意先が WEB の確定で使う。同じに断る）を足し、7 つを自動テストにする。`isOwn` は変えずに、確定の 2 回目だけの判定（受注スタッフ、かつ受付方法が電話）を足す形に書き、`ownOrder` の動きが変わらないことを確かめるテストを U4 の側で守る | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/security-design.md > 許可（許可の表に足す行） と inception/domain-design/components.md > 許可の表 | 「足す行は 3 行」とあるが、既存の許可の表のテスト（`PermissionTableTest`、U1 の印）は、画面用の入口の操作 1 つを 1 行として持ち、入口を足して表に足さなければ失敗する作りである。現状は `OrderingScreen.issueSubmissionKey` が得意先だけの行で、これを受注スタッフにも広げるのか、受注スタッフ用の入口を別に足すのかが書かれていない。広げれば U4 の行を変えるので、「U4 のテストを変えずに通す」と食い違いうる。「電話注文の画面で、販売中の花束を選ぶ」も、Catalog の「販売中の花束を読む」は誰でも使える入口のままで、受注スタッフだけにする行は、S-12 のアドレスの行（画面のアドレスの表）に当たるのか、操作の行なのかが決まっていない。components.md の許可の表は、受注スタッフの行に「選べる届け日を読む、確定用の番号を発行する、代行登録する」とあり、「花束を選ぶ」はなく、「選べる届け日を読む」が逆に残る。この差を components.md へ反映する対象として残すことが書かれていない | 3 行を、入口の名前（新しい操作の名前か、広げる既存の操作か）と、表のどの区分（操作かアドレスか）で書く。番号の発行は、別の入口にするのが U4 の行を変えない。components.md との差（届け日を読むを足さない、花束を選ぶを足す）を、確定した設計を `docs/` と components.md に反映するときの項目として 1 行残す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/security-design.md > 入力（注文した人） | 欄の理由の名前に `REQUIRED`、`TOO_LENGTH` を使っているが、共有の契約（`FieldReason`、contract-summary.md の C0）にある名前は `EMPTY`、`TOO_LONG` で、`REQUIRED`、`TOO_LENGTH` はない。このまま実装する人は、新しい理由を足すか、名前を読み替えるかで迷い、テストの期待値もずれる（機能設計の BR38.2 は `REQUIRED、TOO_LONG` と混ざっている） | 契約の名前（`EMPTY`、`TOO_LONG`）に直す。あわせて、注文した人の氏名・電話番号の誤りを、U4 の `OrderInputCheck` の誤りと 1 つの結果にまとめて返す（複数の誤りをすべて返す。BR38.2）作りを、どこで合わせるかを 1 行書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/reliability-design.md > 共有する処理を変えたときの守り | U4 の WEB の確定のテストを「変えずに通す」ことを完了の条件にしたのはよいが、どのテストを、どう動かすかが決まっていない。NFR 要件のレビュー N-3 が求めた、`-Punit=u4` を動かす確かめ方がない。共有の変更は、`OrderPlacement` の探索後の判定と、`EventLog.orderReplayed`（今は注文番号だけで受付方法が付かない）にも及ぶので、U4 の記録のテスト（`OrderLogTest`）も対象になる。許可の表のテストは U1 の印で、U4 の印に入らない | 完了の条件に「`-Punit=u4` と `-Punit=u1` を、既存のテストを書き換えずに動かし、合格する」を書く。書き換えが要るとわかったときは、理由を残してオーナーの確認を得る、と書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/traceability.json > upstream_ids と coverage | NFR10.29、NFR10.30、NFR10.31、NFR11.22、NFR11.23、NFR11.24 が、`upstream_ids` にも `coverage` にもない。本文には対応する作りがある（observability-design.md の登録の記録、logical-components.md の確かめと計測）が、対応表では見えず、抜けと見分けがつかない | 6 つを coverage に足し、それぞれの対応先（observability-design.md > 登録の記録、logical-components.md > 確かめと計測）を書く | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/nfr-design/observability-design.md > 登録の記録（ログの保存期間） | NFR 要件のレビュー N-5 は、ログが「誰が登録したか」を調べる唯一の手段なので、決めるまで電話注文を本番に出さない、という持ち主と時期の 1 行を求めた。設計は、引き継ぎの一覧に載せるだけで、本番に出す前に決める条件にしていない。今は開発者のパソコンと CI だけなので、すぐの支障はない | 「ログの保存期間と取り出し方を決めるまで、電話注文を本番に出さない」を 1 行書き、持ち主をオーナーとして Infrastructure Design の引き継ぎに載せる | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検証ツール | この段の定義に挙がっていないため、実行していない | 代わりに、NFR 要件（NFR1.40〜NFR11.24）と設計の対応、NFR 要件のレビュー N-1〜N-6 と機能設計のレビュー R-01〜R-07 の取り込み、既存コードとの突き合わせを手で行った |
| 条件との対応（traceability.json と本文） | 一部合格 | NFR1〜NFR9 は本文に対応がある。NFR10.29〜NFR10.31 と NFR11.22〜NFR11.24 は、本文にはあるが traceability.json にない（Minor） |
| 番取り違えの表と既存コード | 合格（1 行不足） | `OrderPlacement.place` の順（探索、入力、`issuedTo`）、`OrderReads.isOwn`（WEB かつ得意先だけ）、`issuedTo`（操作者の種類と番号、24 時間）と、書かれた 6 行は合う。スタッフ発行の番号を得意先が使う行が不足（Minor） |
| 結果の種類を付けたアドレス | 個人情報は含まない。一度きりは実装できない | 種類だけで氏名・電話番号・確定用の番号は入らない。再読み込みで再び出る（Major） |
| V8 なしの前提 | 矛盾なし | `order_submission` に STAFF の種類、V6 の `customer_order_submission_key_key`（重なりなし）、`order_submission_issued_at_index` がすでにある。受付方法「電話」で会員の番号が空を許す表の決まりもある。新しい表も索引も要らない |
| 速さの作り（NFR1.40〜NFR1.43） | 測れる | 測る状態（受注 9,000 件、販売中の花束 100 件）と、操作ごとの 100 回、95 番目の値が決まっている。再送は探索 1 回、断りは書き込みなしで、問い合わせが増えない。`onSaleBouquets` は 1 回の読み込みである |
| 共通の処理を変えるときの U4 の守り | 条件はあるが、動かし方が不足 | Minor を参照 |

### Summary

NFR1 から NFR9 の各条件に対応する作りがあり、V8 なしの前提、既存コード（`isOwn`、`issuedTo`、重なりなしの決まり）、U4 の同じ形の作りとも矛盾せず、速さは測れる形に決まっている。Critical はないが、Major が 2 件ある（範囲が空の花束を見分ける材料が決まっていないこと、アドレスの印では実現できない「一度きり」の注意書き）。Major は 2 件までなので READY とするが、Code Generation の前に、この 2 件と、許可の 3 行の置き場所（Minor）を決めておくことを勧める。
