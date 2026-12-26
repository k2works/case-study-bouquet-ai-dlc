## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/rules.md > BR38.5 logic | 「受注があり、電話の受注なら最初の注文番号を返す」と書いてあるが、返してよい操作者の種類が書かれていない。この処理は U4 の「同じ番号の受注を探す処理」（BR18.2、WEB と共有）に入るので、そのまま実装すると、得意先が電話の受注の番号で WEB の確定を送ったときにも、電話の受注の注文番号を返しうる。今の実装（`OrderReads.isOwn`）は、受付方法が WEB の受注だけを本人とみなすので断るが、その断りが U8 の決まりとテストに書かれていない。functional-spec.md の変更の表には「受注スタッフに」とあるが、rules.md にはない（AC5.2.4 の「ほかの人の情報を見せない」に関わる） | BR38.5 に「電話の受注の最初の注文番号を返すのは、操作者が受注スタッフのときだけ。得意先が電話の受注の番号を WEB の確定で使ったときは、発行していない番号と同じに断る（INVALID_INPUT、submissionKey に FORMAT）」と足し、この断りを自動テストの対象にする | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/functional-spec.md > WF55 と rules.md > BR38.5 | 受注スタッフが登録したあと、ブラウザーの「戻る」で S-12 に戻り、入力を書き換えて（次の電話の注文のつもりで）もう一度登録すると、同じ確定用の番号なので、内容を見ずに最初の注文番号を返し、S-11 には前の注文が出る。新しい注文は作られず、画面は成功のように見える。WEB の得意先より、電話を続けて受ける受注スタッフの方が起こしやすい。S-11 で読み合わせるので気づける余地はあるが、`created=いいえ` を画面に出すと決まっていない | 登録が `created=いいえ` で返ったときは、S-11 に「この注文は、すでに登録されています。内容を確かめてください。」のような一文を出すと決める。または、S-11 を開いた後に S-12 を開き直したとき（戻る）は新しい番号を発行する、と決める。どちらかを WF55 に書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/rules.md > BR38.3 logic（「選べる届け日がない花束は、登録を断り、その旨を示す」） | 届け日の範囲が空の花束（BR17.5）は、既存の `DeliveryWindow.check` が、どの日にも TOO_EARLY と最短の日（`detail`）だけを返す。S-12 は S-02a と違って範囲を先に読まないので、最長の日がなく、「範囲が空」と「ただ早すぎる」を画面が見分けられない。「その旨を示す」を、どの情報から決めるかが書かれていない | 画面が、最短の日と今日から 90 日後（C0 の今日）を比べて、範囲が空かどうかを決める、または範囲が空のときの断りに最長の日も添える、のどちらかを BR38.3 に書く。範囲が空の花束で登録したときの文面は、S-02a の「この花束は、今は注文できません。」に合わせる | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/rules.md > BR38.1 logic（許可の表の行） | `inception/domain-design/components.md` の許可の表は、受注スタッフの行に「選べる届け日を読む、確定用の番号を発行する、代行登録する」を挙げている。U8 は Q2 で「選べる届け日を読む」を S-12 で使わないと決めたので、BR38.1 が足す行は、確定用の番号の発行と登録の 2 つだけである。この差が書かれておらず、C4 の「選べる届け日の範囲を読む」は得意先だけのまま（U4 の決まり 23.3）なので、実装する人がどちらに合わせるか迷う | BR38.1 に、「選べる届け日を読む」は受注スタッフに足さない（Q2）と 1 行書く。components.md の許可の表の食い違いは、反映の対象として残す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/rules.md > BR38.2 logic | 注文した人の氏名・電話番号の検査が、U4 の確かめる順番（BR18.3）のどこに入るかと、前後の空白の扱いが書かれていない。入る場所は 3（入力）で、届け先などの誤りと一緒にすべて返す、とは読めるが、1 つの検査として届け日の範囲以外とまとめて動くのかが明記されていない。受注の表は、空白だけの値を断る（`customer_order_orderer_name_filled`）ので、前後の空白を除いて写すかどうかで、保存の可否が変わりうる | BR38.2 に「BR18.3 の 3（入力）の中で、BR17.2 の欄と同じときに検査する」「前後の空白を除いて検査し、除いた値を写す」を足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/rules.md > BR38.6 と BR38.5 | 電話注文の受注は、登録した受注スタッフの番号を持たない（会員の番号は空、確定用の番号の発行の記録は 24 時間で消える）。取り消しは取り消したスタッフを記録するが、登録は、ログ以外に誰が登録したかが残らない。ログに残す内容（操作の名前、注文番号、スタッフの番号。氏名・電話番号は除く）も決まっていない（WEB の確定は、得意先の番号と注文番号を残す） | 登録のログに、操作の名前、スタッフの番号、注文番号を残し、注文した人の氏名・電話番号は入れない、と BR38.6 に 1 行足す。登録者を受注に持たないことは、決めた点として書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u8-phone-order/functional-design/functional-spec.md > 「画面（S-12）」と inception/units-generation/unit-of-work.md > U8 の「受け持つもの」 | unit-of-work.md は、S-03 の「電話」の印を U8 の受け持ちにしているが、U8 の機能設計は「U4 で作り済み」としている。既存の実装（`templates/staff/orders.html` の `phone-mark`）を見ると、設計のとおり作り済みで、U8 の作る量は設計のほうが正しい。ただし、上流の記述と食い違ったままになる | functional-spec.md に「unit-of-work.md の U8 の印は、U4 で作り済みのため U8 では作らない」と書く。上流の文書の直しは、次の Unit の分け直しの機会に回す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 機能設計の段の検証ツール | なし（この段の定義に挙がっていない） | 実行していない。代わりに、設計を既存の実装と突き合わせた：V3 の表の決まり（`customer_order_customer_by_channel`、`orderer_name`・`orderer_phone` の長さと空白の検査）、V6 の重なりなし（`customer_order_submission_key_key`）、`OrderPlacement`（確かめる順番と本人の確かめ）、`OrderWrites.place`（重なったときの最初の注文番号）、`OrderSubmissionStore`（発行の記録と 24 時間の掃除）、`DeliveryWindow`（最短・最長の日を `detail` に返す）。設計どおり実装できることを確かめた |

**確かめたこと**

- AC3.4.1〜AC3.4.6 は、BR38.2〜BR38.7 に 1 対 1 で対応している（traceability.json と rules.md が一致）。AC3.4.7 は U7 の受け持ちで、U7 の機能設計（WF52、BR35 の orderer/both）と分担が合う。AC5.2.1〜AC5.2.4 は BR38.1 に対応し、S-12 のアドレスと、S-03 のボタンの範囲に限られている
- 確かめる順番（操作者と役割、同じ番号の受注、入力、番号の期限、花束、販売停止、届け日の範囲、保存）は、U4 の決まり 18.3 と同じで、断りの理由は C4 の `refuses`（LOGIN、ROLE、INVALID_INPUT、NOT_FOUND、BOUQUET_STOPPED）と、U2 の決まり 12.2、12.4 の応答に合う。C4 の直し（`submissionKey` の追加と補足 1 項目）は、rules.md、functional-spec.md の契約の表と一致する
- BR38.5 の二重の登録の防止は、V6 の一意の決まり、`OrderWrites.place` の「重なったら最初の注文番号」、24 時間の期限、断られたときに番号を使い切らない決まり（18.4）と矛盾しない。同時の 2 件も、一意の決まりで 1 件になる。ほかのスタッフが発行した番号は、記録がある間は `issuedTo` が断り、受注ができた後は電話の受注に限って受注スタッフに返す。受注スタッフなら誰でも返してよい、という判断に、得意先と他の役割への漏れはない（得意先は `isOwn` が WEB の受注だけを本人とみなすので電話の受注を読めず、仕入スタッフ、フローリスト、ログインなしは入口の役割の確かめで先に断る）。電話の受注は会員の番号を持たず、受注スタッフはすべての受注を一覧で読めるので、受注スタッフに最初の注文番号を返しても、新しい情報は渡らない。ただし、1 件目の指摘のとおり、この区別を決まりに書く必要がある
- U8 の外への変更の求め（Ordering の 3 点、Catalog は変更なし、画面）に過不足はない。Catalog は、`販売中の花束を読む` が誰でも使える入口なので変更は要らず、S-12 の入口が役割を確かめる、という整理は、AC5.2.3 を満たす。U7 は、U8 が作る受注を消去の対象にすることを、テストで確かめるだけで、U7 に求める変更はない。U4 への求めは、`OrderingScreen` に電話注文を登録する入口と、受注スタッフへの確定用の番号の発行を足すこと、共有の登録の処理に、注文した人の氏名・電話番号を入力から取る分岐を足すこと、本人の確かめの分岐を足すこと、の 3 つで、機能設計の表と一致する

### Summary

AC3.4.1〜AC3.4.6 と AC5.2.1〜AC5.2.4 は、決まりに過不足なく対応し、確かめる順番、断りの理由、既存の表の決まり、U4 の二重の確定の防止（BR18.2）とも食い違いがない。Critical と Major はなく、Minor が 7 件ある（得意先が電話の受注の番号を使ったときの断りの明記、`created=いいえ` のときの画面、範囲が空の花束の見分け方、許可の表の差、入力の検査の位置、登録の記録、上流の食い違いの注記）。実装を始める前に直すことを勧めるが、開発者が設計だけで作れる状態なので、READY とする。
