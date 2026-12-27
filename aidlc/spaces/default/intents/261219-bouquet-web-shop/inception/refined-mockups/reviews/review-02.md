## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-19T05:49:33Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > C1 ログインと登録（仮のパスワードで入ったとき）、S1、画面の一覧 | 仮のパスワードで入った直後に「新しいパスワードを決めてください」の画面だけを開く、と 1 文で書かれているだけで、画面 ID も図も入力項目も検証文言もない。US2.4（AC2.4.1）、US2.3（AC2.3.5。最初の管理者）、FR2.5、FR2.7（12〜64 文字）の Must がこの画面を通る。得意先向けと社内向けの両方に要るのに、画面の一覧、物語との対応表、使いやすさの確認表のいずれにも載っていない。 | 「パスワードを決める」画面を画面の一覧に足し、入力項目（新しいパスワード、確認、表示する）、12〜64 文字の誤り文、成功後の行き先、仮のパスワードが 24 時間切れだったときの文を書く。物語との対応表（US2.3、US2.4）と使いやすさの確認表にも行を足す。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > S8 基本情報（仕入先、店の連絡先、手元の在庫の各タブ） | 単品と商品の編集は図があるが、仕入先、店の連絡先、手元の在庫は「名称、連絡先」「電話番号、受付時間」のように項目名を 1 行並べただけである。仕入先の登録（US1.1）と手元の在庫（US1.5）は、チームが決めた最初の端から端まで通す版（team-practices.md）に入る候補である。AC1.1.3（名称が空）、AC1.4.3（使用中の単品がある仕入先は停止できない）、AC1.5.2（明日以降の入荷日は不可）、AC1.5.3（期限切れの入荷日）に対応する画面の文言と状態が示されていない。 | 3 つのタブについて、入力項目、必須の印、範囲、上の AC に対応する誤り文と、仕入先の停止が断られるときに単品名を示す文を、単品の編集と同じ程度に書く。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/interaction-spec.md > 部品ごとの決まり | 作業の定義では、部品ごとの決まりは component-spec-template.md の形式（入力項目、ARIA の役割、フォーカスの移し方、幅ごとの動き）で書くことになっている。この文書は「役目、分類、状態、使いやすさ」の簡略な形で、届け日の暦、在庫予定の一覧、可否の表示、結束と出荷、発注本数だけを扱う。確かめの小窓、入力の誤りのまとめ、ページ分けなど共通の部品は、ARIA の役割が一覧にない。部分的には使いやすさの確認表に書かれている。 | 共通の部品（確かめの小窓、入力の誤りのまとめ、ページ分け、在庫予定の表）についても、役割とフォーカスの移し方を雛形の欄に沿って足す。または、省いた欄と理由を冒頭に 1 行書く。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md（全体）、interaction-spec.md > 画面ごとの状態 | 権限のない画面を開いたときの共通の表示がない。US2.2（AC2.2.1：得意先が社内の画面を直接開くと拒まれる）、US9.1（AC9.1.3：得意先が操作の記録を開くと拒まれる）、US2.3（AC2.3.4）の文言は S10 の 1 行しかない。未ログインで開いたとき、別の入口の画面を開いたときの行き先も書かれていない。 | 権限なし、未ログイン、存在しない画面の 3 つについて、共通の文言と行き先を 1 か所に決める。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > S1、interaction-spec.md > 内容の新しさ、accessibility-checklist.md > A11 | 社内の担当者の 8 時間切れのとき、画面に何を示し、入力がどうなるかが書かれていない。得意先向け（C1）の切れた後の文と入力の保持だけがある。A11 の「切れる前の知らせ」は補足とされており、受け入れ条件に結び付いていない。 | S1 に「ログインが切れたとき」の文言と、記録や変更の入力を残すかどうかを決めて書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > S3、S6（US3.1 AC3.1.3、US9.2） | 日数に 91 以上を入れたときの文言が S3 にない（「最長 90日」の表示だけ）。個人情報の保存期間が過ぎた受注を S6 で見たときの表示が、「C4、S6 に示す」と対応表にあるのに、S6 の図にはない。 | S3 の日数の誤り文と、S6 の期間が過ぎた受注の表示を 1 行ずつ足す。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/accessibility-checklist.md > A6、mockups.md > 画面の一覧（注）、interaction-spec.md > 幅ごとの並べ方 | A6 は幅 320 ピクセル相当で読めることを求めるが、幅の表と NFR12 の下限は 360 ピクセルで、食い違う。また、S3-3 をタブレットに広げた理由が「S5 や S7 から開く」とあるが、図では S3-3 は S3-1（PC）から開く。 | 下限を 360 と 320 のどちらかにそろえる。S3-3 を広げる理由を直すか、PC のままにする。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > S8 商品を直す、「決めていないこと」 | 商品の写真は US1.3 の入力項目だが、選べる形式、読み込みの失敗、大きさの上限が「機能の設計」まで先送りで、画面に誤りの状態がない。 | 写真の失敗時の表示（形式違い、大きすぎる）を、数値は仮でよいので 1 行足す。 | Resolved (reviewer) |
| R-09 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > S1-2 新しいパスワードを決める（社内） | 仮のパスワードが 24 時間切れだったときの扱いは C1 にだけ書かれ、社内向け（S1、S1-2）では明記がない。管理者が仮のパスワードを出し直す導線も、画面上では S10 の [仮のパスワード] ボタンだけである。 | S1 に C1 と同じ扱い（ほかの失敗と同じ文）である旨を 1 行足す。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/inception/refined-mockups/mockups.md > C1-2 | 「仮のパスワードと同じとき」の文言は（補足）扱いで、受け入れ条件に結び付いていない。 | 採用するなら FR2.5 などに根拠を結び付ける。採用しないなら削る。 | New |

> R-01 Reviewer note: C1-2 と S1-2 が画面の一覧、画面の構成、図、誤りの文、物語との対応表（US2.3、US2.4）に加わり、使いやすさの確認表にも行がある。

> R-02 Reviewer note: 仕入先、店の連絡先、手元の在庫に図と誤りの文が加わった。AC1.1.3、AC1.4.3（単品名を示す停止の断り）、AC1.5.2、AC1.5.3 に対応している。

> R-03 Reviewer note: interaction-spec.md の共通部品の表に ARIA の役割、キー操作、読み上げ、位置の動きが加わった。

> R-04 Reviewer note: 「使えない画面を開いたとき」の表で、未ログイン、権限なし、存在しない画面の文言と行き先が 1 か所に決まった。

> R-05 Reviewer note: S1 に 8 時間切れの文言と、入力を残さない扱いが書かれた。

> R-06 Reviewer note: S3 に日数の誤り文が、S6 に個人情報の期間切れの表示が加わった。

> R-07 Reviewer note: A6 は拡大時の基準で、機器の下限（360）とは別と明記された。S3-3 の機器の理由も直った。

> R-08 Reviewer note: 商品の写真の形式違い、大きさ超過、送信失敗の文言が加わった。

### Summary

前回の 8 件はすべて直っており、開発者が画面の文言と状態を迷わず実装できる水準に達している。残るのは軽微な補足 2 件だけで、承認を妨げない。
