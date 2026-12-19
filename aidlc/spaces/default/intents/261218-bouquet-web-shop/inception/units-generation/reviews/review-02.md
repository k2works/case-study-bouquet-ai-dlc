## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T01:38:05Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/units-generation/traceability.json > coverage | 20 件のストーリーの target に U1 が 1 つもない。unit-of-work-story-map.md では、US1.1、US1.2、US2.1 から US2.4、US3.1、US4.1、US4.4、US5.1、US5.2 の 11 件に U1 が載っており、「9 つの単位は、すべて 1 件以上のストーリーを持つ」と書いてある。US4.2、US4.3 は story-map では U2 と U6 の両方なのに、json は U2 だけである。json を読む後続の確認では、U1 の細い流れの受入条件は、どの単位にも結び付かないものとして扱われる。 | json の target を story-map の割り当てに合わせる。1 つの story に 2 つの単位を持てない形式なら、U1 の分を別の項目（例：primary と partial）で足す。そのうえで、story-map の「漏れの確かめ」と json が同じ集計になるようにする。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/units-generation/unit-of-work-story-map.md > 対応表 US2.1 の行 | US2.1（AC2.1.1 の写真の表示）の単位が U1 と U4 で、U3 がない。unit-of-work.md は、C1 での写真の表示と「写真はありません」の表示を U3 に置き、同じ文書の「画面と操作の持ち主」も C1 の仕上げに U3（写真）を挙げている。dependency でも U4 が U3 を必要とする理由に AC2.1.1 の写真を挙げているが、U4 の「作るもの」に写真はない。写真の表示は U3 と U4 のどちらが作るのか読み取れない。 | US2.1 の行に U3 を足して「写真の表示は U3」と書くか、写真の表示を U4 に移し、unit-of-work の U3 と U4 の「作るもの」を直す。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/units-generation/unit-of-work.md > U2 の決まり「在庫の保存は入れ替えとする」と unit-of-work-story-map.md > US4.1 の行 | 在庫の入れ替え保存（R-05、AC4.1.6）の持ち主が食い違う。story-map は「U1 は在庫の保存と入れ替え」とし、unit-of-work.md は U2 の決まりに置いている。U1 の S4 は「現在の在庫」の枠の保存までを作るので、入れ替えを U1 で作らないと、U1 の在庫の保存は足し合わせか上書きのどちらかになる。 | 入れ替えの保存を U1 の「決まり」に移すか、story-map の US4.1 の行を U2 に合わせる。どちらにしても、U1 の S4 の保存がどう振る舞うかを 1 つに決めて書く。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/units-generation/unit-of-work.md > 「単位をまたぐ非機能要件」NFR7、NFR8 の行と U1 の「決まり」 | NFR7（受け取る側の検査）と NFR8（個人情報を記録とアドレスに出さない）の主な持ち主を U4 としているが、得意先の入力と受注の保存を最初に作るのは U1 である。U1 の「決まり」にも「含めないもの」にも NFR8 は出てこない。U4 より前に、個人情報の出力と、検査のない受け取り口が先に作られる。 | U1 の「決まり」に、個人情報を記録とアドレスに出さないことを入れる。または U1 の「含めないもの」に、U4 までは架空のデータだけを使うことを明記する。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/units-generation/unit-of-work.md > 全単位の「作るもの」 | mockups.md の「画面の幅による違い」にある 768 ピクセルから 1,279 ピクセルの 2 列の並びと、1,280 ピクセル以上の 3 列の並びが、どの単位の「作るもの」にもない。U4 は 375 ピクセルだけ、U6 は 30 日間の表の横の動きだけを挙げている。スタッフ用の S4、S5、S6 の左右の枠を縦に並べる並びも同じである。 | 幅ごとの並びを、画面を最初に作る単位（C1 から C4 は U1、S4 から S6 も U1）の「作るもの」に入れるか、「すべての単位に共通の決まり」に足す。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/inception/units-generation/unit-of-work.md > U1 | U1 は大きさ L で、ログイン、管理用のコマンド、9 つの画面、7 つの部品、部品の境目の検査、検査の 1 コマンド、作り直しの手順を持つ。team.md は「一度に確認できる大きさに分ける」とあり、文書自身も U1 が大きくなりやすいと書いている。U1 の中での区切りや、承認の見る順がない。 | U1 の中に、確かめる段階（例：ログインと入り口、登録、注文、受注と在庫推移）を 2 から 4 つ書き、段階ごとに確かめられるようにする。 | Resolved (reviewer) |

> R-01 Reviewer note: traceability.json の coverage が story-map と一致した。U1 は 11 件（US1.1、US1.2、US2.1 から US2.4、US3.1、US4.1、US4.4、US5.1、US5.2）に載り、US4.2、US4.3 は U2 と U6 の 2 行になっている。

> R-02 Reviewer note: story-map の US2.1 に U3 が加わり、「写真と『写真はありません』の表示は U3」と書かれた。unit-of-work.md の U3 と一致し、U4 の「作るもの」に写真はない。

> R-03 Reviewer note: 入れ替えの保存は U1 の「決まり」に置かれ、U2 は「U1 で作った入れ替えのまま変えない」と書く。story-map の US4.1 とも合っている。

> R-04 Reviewer note: U1 の「決まり」に NFR7 の検査範囲と NFR8（個人情報を記録とアドレスに出さない）が入った。U4 は足した入力でも守ると書く。

> R-05 Reviewer note: U1 の「決まり」と「すべての単位に共通の決まり」に、画面の幅ごとの並びを最初に作る単位が作る、と書かれた。S7 は U8、あとから足す部分は足す単位が作る。

> R-06 Reviewer note: U1 に 4 つの確かめる段階が加わった。段階の順は部品の依存と矛盾しない（ログイン、登録と在庫、注文、受注と在庫推移）。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（指定なし） | 該当なし | 文書の突き合わせで確かめた。ストーリー 20 件は json の upstream_ids と story-map で同じ集合で、json の 33 行は story-map の対応表と一致する。 |

### Summary

前回の指摘 6 件はすべて解消した。修正によって新しい食い違いや隠れた依存はできていない。U1 の 4 段階も依存と矛盾せず、後続の確認で読み違えるところもない。
