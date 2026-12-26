## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C1、C2、C0 commonReasons（NOT_LOGGED_IN、FORBIDDEN） | `unit-of-work-dependency.md` の受け渡しの表には「役割に応じたメニューと画面の動き、ログインの期限（U2 から U3〜U6、U8）」とありますが、契約があるのは期限（C2）だけです。メニューの出し分けに要る役割と種類は、C1 では `internal` の呼び出しだけが返すので、画面は受け取れません。S-13 と S-10 の行き先、期限切れの文章も決められません。(a) 得意先がスタッフ向けの画面を開くと S-10、役割が足りないスタッフは S-13 と `interaction-spec.md` にありますが、どちらも `FORBIDDEN` になり、画面は区別できません。(b)「時間がたったため、もう一度ログインしてください。」は期限切れのときだけの文章ですが、`NOT_LOGGED_IN` は未ログインと期限切れをまとめています。(c) 各ユニットが自分のメニュー項目と必要な役割をどう足すかが、契約にありません。U3、U4、U5 を同時に作ると、共通のメニューを同時に書き換えます。 | 画面が使う入口として、操作者の種類・役割を読む呼び出しを足します。`FORBIDDEN` を「得意先が使えない」と「役割が足りない」に分けるか、同じことを `detail` で表します。期限切れは未ログインと別の理由にします。メニュー項目と必要な役割を各ユニットが足す形も、契約に 1 つ書きます。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C0 result.refused、commonReasons.INVALID_INPUT | `refused` は理由 1 つ、項目 1 つの形ですが、本文には「誤りは項目ごとにすべて返す」とあります。`interaction-spec.md` は「n か所を直してください」と、項目ごとの理由を出します。同じ項目にも別の文章があります（例：S-09 のメールアドレスは「形が違う」と「登録済み」、S-06 の日付も複数）。C0 は全ユニットが使う形なので、この食い違いは入力の検査をするすべてのユニットに影響します。 | `refused` を項目ごとの誤りの一覧にします。各行に項目と理由（空、形、範囲、重複など）と `detail` を持たせます。そのうえで、複数の誤りを一度に返し、件数を数えられると明記します。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C8「会員の個人情報を消す」output と「残っていないことを確かめる」input | 会員を消すと、メールアドレスなどの個人情報が消えます。そのため、手順者は後から `customerId` を引けません。ところが「会員の個人情報を消す」は `erasedOrders`（件数）しか返しません。「残っていないことを確かめる」は注文番号の一覧と `customerId` を要求します。AC5.4.1 の「画面にもデータベースにも残らない」を確かめる手順（US5.4 の「消えたことの確かめ方」）が、契約の項目だけでは完結しません。 | 会員の消去の output に、`customerId` と消した受注の注文番号の一覧を足します。あるいは、確かめる入力を、消去の結果をそのまま受け取る形に変えます。 | New |
| R-04 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C3「注文する花束の内容を読む」と C4「選べる届け日の範囲を読む」 | `decisions.md` の ADR-005 と `components.md` の許可の表は、「発注した場合の入荷日」を Catalog が返し、Ordering の届け日の計算（FR4.3）に使うと決めています。日数の足し算を 1 か所に置く理由は、起点が 1 日ずれる食い違いを防ぐことです。契約は、C3 が `maxLeadTimeDays` を返し、C4 が「今日 + `maxLeadTimeDays` + 1 日」を求める形です。本文にも「ただし、届け日の範囲は C4 が…求めます」とあります。日数の計算が Ordering にもでき、ADR と表に合いません。 | 次のどちらかにします。(a) C3 が最短の届け日の元になる日付を返し、C4 はそれに 1 日足すだけにします。(b) ADR-005 と許可の表を、`maxLeadTimeDays` の形に直し、直した理由を記録します。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C4「確定用の番号を発行する」、確定の補足 | 「発行していない番号は `INVALID_INPUT`」を守るには、発行した番号を、注文が作られる前から保存しておく必要があります。`components.md` の Order は `submissionKey` を持ちますが、発行しただけで使っていない番号の置き場がありません。番号の有効期限も書かれていません。 | 発行した番号を保存するのか、署名などで確かめるのかを、機能設計に任せると書きます。そのうえで、保存するなら置き場を `components.md` に足します。断った後に同じ番号で再び確定できるかも、1 行で書きます。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/domain-design/components.md > 許可の表（画面から使う入口）と contract-summary.md の C2、C4 | 契約が足した画面の入口のうち、許可の表にない行があります。確定用の番号の発行（得意先、電話注文では受注スタッフ）、自分の注文を読む（得意先）、期限を読む（ログイン中の本人）です。表にない操作は断る決まりなので、このまま作ると、その入口は断られます。 | 許可の表に、この 4 行を足します。契約の側にも、誰が使えるかを一言書きます。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C7 days.balance | `balance = 前日の balance + inbound − outbound − waste` が成り立つのは、前日の `balance` が分かるときだけです。数えた日が今日より前だと、表示する最初の日の「前日の balance」は、契約の項目にありません。使う側（U6 のテスト、U9）は、最初の日の式を確かめられません。 | 最初の日の前日の在庫予定数（`openingBalance`）を、output に足します。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C8 erasedFields、keptFields | 受注の `customerId`、`bouquetId`、`submissionKey`、取り消しの記録（`cancelledAt`、`cancelledByStaffId`、`cancelledByName`）は、消す項目にも残す項目にも書かれていません。`target` は `recipient` と `ordererAndRecipient` の 2 つだけで、電話注文の注文した人の情報だけを消せません（NFR7 の対象に合わせて確かめが要ります）。 | 受注の全項目を、消す・残すのどちらかに分けて書きます。注文した人だけを消す指定が要るかどうかを、オーナーに確かめます。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/units-generation/unit-of-work.md > U8 の受け持つもの（S-03 の「電話」の印）と contract-summary.md の C4 | U8 は、U4 が作る受注一覧（S-03）に「電話」の印を足します。ところが、一覧の各行が受付方法（`channel`）を持つという約束は、どの契約にもありません。同じユニットの中の呼び出しは契約に含めない決まりですが、U8 は別のユニットです。 | 受注一覧の行に `channel` を含める約束を、C4 に 1 行足します。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（このステージの定義に検証ツールの指定がないため、実行していません） | 該当なし | 契約の YAML は目で読み、`unit-of-work-dependency.md` の依存、`components.md` の許可の表、`interaction-spec.md`、`requirements.md`、`stories.md` と突き合わせました。 |

### Summary

DAG の矢印と受け渡しの表のうち、U2 から他のユニットへの「メニューと画面の動き」だけが契約にありません。ほかには、複数の誤りを返せない C0、消去の確かめが完結しない C8、ADR-005 とずれた届け日の計算が、承認の前に直したい点です。C4 の二重の確定と C5〜C7 の在庫推移の計算は、契約の項目だけで受入条件の数値（FR9）を満たせます。
