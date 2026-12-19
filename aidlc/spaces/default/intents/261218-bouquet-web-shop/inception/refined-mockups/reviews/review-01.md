## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-19T00:56:59Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/refined-mockups/mockups.md > S3 在庫推移（並び順の状態と見本の表） | 並び順は「同じまとまりの中は花材名の順」と書かれているが、見本は廃棄のある花材を「バラ（赤）、チューリップ」の順に並べている。五十音順でも文字コード順でも「チューリップ」が先になる。「花材名の順」がどの並べ方かも書かれていない。 | 見本の並びを規則に合わせて直すか、並べ方（五十音順など）を 1 つに決めて書く。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/refined-mockups/mockups.md > C2 注文の入力（誤りの文）、および mockups.html > C2 の誤りがあるとき | 文書と見本で誤りの文が違う。メールアドレスの形の誤りは、文書が「メールアドレスの形を確かめてください（例：…）」、見本の欄の下が「「@」を 1 つ入れてください（例：…）」。電話番号が空のときは、文書が例を付けず、見本は例を付けている。文書を正とする決まりのため、見本の文を見て実装すると食い違う。 | 見本の文を文書に合わせるか、文書の文を決め直して両方をそろえる。空の電話番号に例を付けるかも決める。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/refined-mockups/mockups.md > S4 の図（入荷予定の枠の「12/23 20 本」の行） | 図では保存前の 12/23 の行に「入荷した」が押せる形で並ぶが、interaction-spec.md（入荷の窓）と mockups.html は、保存していない行では押せなくして「保存すると押せます」と示す。同じ文書の組の中で、図が操作の決まりと逆になっている。 | 図の 12/23 の行を、押せない状態と理由の文が分かる形に直す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/refined-mockups/mockups.md > S5 花材の登録、S6 花束の登録（状態の表） | AC1.1.3 と AC1.2.3 が求める「名前が空」の誤りの文がない（C2 は「（欄の名前）を入力してください」と決めている）。花材名と花束名の長さの上限も、要件にも画面にもない。在庫の入荷日を同じ日で 2 行入れたとき、一度も入力のない花材の空の 1 行をそのまま保存したとき（行をすべて除いた「0 本」との違い）の扱いも書かれていない。 | S5、S6 に、名前が空のときの文を足す。名前の長さの上限は、決めるか「上限なし」と書く。S4 には、同じ入荷日の行と空の行を保存したときの扱いを足す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/refined-mockups/interaction-spec.md > 共通の動き（28 分操作がない）、確認の窓 | 終わる 2 分前の知らせは、決まりとしては承認の対象に挙がっているが、確認の窓の表にも S1 の状態にも mockups.html にもない。窓で開くなら、見出し、ボタン、Esc、2 分たったときの動き、操作の場所の置き方が決まっていない。design-system-mapping.md は窓の使う画面を S2、S4、S5、S6 に限っているが、この知らせは全スタッフ画面に出る。 | 確認の窓の表に知らせの窓を足し、見出し、ボタン、Esc や放置したときの動きを書く。窓の使う画面を直す。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/refined-mockups/mockups.md > S7 電話注文の登録 | 支払いの案内を「お支払い方法は、電話でご案内ください」とするが、FR6.1 は入力項目と届け日の範囲を WEB と同じにするとだけ書いていて、この文は要件にも「Assumptions & Open Questions」にもない。また design-system-mapping.md の言葉の決まりは「登録・更新・削除」を使い分けないとするが、画面名の「花材の登録」「電話注文の登録」と「A-0014 を登録しました」が使っている。 | S7 の支払いの文を「Assumptions & Open Questions」に足して承認を取るか、WEB と同じ文にする。言葉の決まりと画面の文のどちらかを直して、そろえる。 | New |

### Summary

在庫推移の見本（カスミソウ、バラ（赤）、チューリップ、ユリ（白）、ガーベラ）は、要件の「計算の手順」で計算し直した。本数、不足、廃棄、期限切れ、入荷の確認待ち、未入力の表示はすべて一致し、S2 の受注の必要な花材とも出庫予定が合う。US1.1 から US7.1 の受入条件はそれぞれ画面と状態に対応し、要件にない動き（写真の説明の必須、在庫が未入力のときの先の入力、終わる 2 分前の知らせなど）は承認の対象として挙げられている。残るのは、見本と文書の細かな食い違いと、名前が空のときなど一部の誤りの文が足りない点で、どれも実装に着手するのを止めるものではないため、READY とする。
