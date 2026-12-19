# ストーリーと作る単位の対応

[ストーリー](../user-stories/stories.md)（stories）20 件を、[作る単位](unit-of-work.md)に割り当てます。もとにしたのは、部品の一覧（components）、判断の記録（decisions）、要件（requirements）です。

## 対応表

U1 が載っている行では、U1 が細い流れの分だけを作り、ほかの単位がすべての受入条件を満たすところまで作ります。機械で読む対応表（traceability.json）には、この表の組み合わせを 1 つずつ行にして載せます。

| Story | Unit ID | Directory | 受け持つ範囲 |
| :--- | :--- | :--- | :--- |
| US1.1 | U1; U3 | u1-walking-skeleton; u3-catalog | U1 は新しい花材の登録。U3 は検査、変更、削除、同時の変更 |
| US1.2 | U1; U3 | u1-walking-skeleton; u3-catalog | U1 は写真のない花束の登録。U3 は写真と検査 |
| US1.3 | U3 | u3-catalog | すべて |
| US2.1 | U1; U3; U4 | u1-walking-skeleton; u3-catalog; u4-web-order | U1 は「出す」の花束の一覧と、幅に合わせた並び。U3 は写真と「写真はありません」の表示。U4 は残りの表示 |
| US2.2 | U1; U4 | u1-walking-skeleton; u4-web-order | U1 は入力欄、必須の検査、届け日の範囲。U4 は残りの検査と誤りの示し方 |
| US2.3 | U1; U4 | u1-walking-skeleton; u4-web-order | U1 は内容の確認。U4 は戻って直す操作 |
| US2.4 | U1; U4 | u1-walking-skeleton; u4-web-order | U1 は確定、受注番号、送り直し。U4 は変わっていたときと、失敗したときの表示 |
| US3.1 | U1; U5 | u1-walking-skeleton; u5-order-desk | U1 は今日以降の一覧。U5 は過去への切り替えと、50 件ずつの表示 |
| US3.2 | U5 | u5-order-desk | すべて |
| US3.3 | U5 | u5-order-desk | すべて |
| US4.1 | U1; U2 | u1-walking-skeleton; u2-inventory | U1 は在庫の保存と入れ替え。U2 は検査の誤りの示し方と、同時の変更 |
| US4.2 | U2; U6 | u2-inventory; u6-projection | U2 は入力と保存。U6 は在庫推移への反映 |
| US4.3 | U2; U6 | u2-inventory; u6-projection | U2 は「入荷した」の操作。U6 は見込みと「入荷の確認待ち」の表示 |
| US4.4 | U1; U6 | u1-walking-skeleton; u6-projection | U1 は 7 日間の見込みと不足。U6 は入荷予定、持ち越し、並べ替え、30 日間 |
| US4.5 | U6 | u6-projection | すべて |
| US4.6 | U6 | u6-projection | すべて |
| US5.1 | U1; U7 | u1-walking-skeleton; u7-staff-access | U1 はログイン、ログアウト、入り口の確かめ。U7 は 5 回の誤りと 30 分の決まり |
| US5.2 | U1; U7 | u1-walking-skeleton; u7-staff-access | U1 はスタッフの登録。U7 は重なりの確かめ、再設定、停止 |
| US6.1 | U8 | u8-phone-order | すべて |
| US7.1 | U9 | u9-order-cancel | すべて |

どの単位も画面かコマンドを持つため、ストーリーにたどり着く場所がない行はありません。

## 画面と操作の持ち主

| 画面・操作 | 最初に作る単位 | 仕上げる単位 |
| :--- | :--- | :--- |
| C1 商品一覧 | U1 | U3（写真）、U4（残り） |
| C2 注文の入力 | U1 | U4 |
| C3 内容の確認 | U1 | U4 |
| C4 注文の完了 | U1 | U4 |
| S1 ログイン | U1 | U7 |
| S2 受注一覧 | U1 | U5、U8（電話のボタンと目印）、U9（取り消し） |
| S3 在庫推移 | U1 | U6 |
| S4 在庫と入荷予定の入力、入荷の窓 | U1 | U2 |
| S5 花材の登録 | U1 | U3 |
| S6 花束の登録 | U1 | U3 |
| S7 電話注文の登録 | U8 | U8 |
| 消す前の確認の窓 | U3 | U3 |
| 受注を取り消す前の確認の窓 | U9 | U9 |
| 保存していない入力の確認 | U2（S4） | U3（S5、S6）、U8（S7） |
| 同時の変更の知らせ | U2（S4） | U3（S5、S6） |
| 自動ログアウトの 2 分前の知らせ | U7 | U7 |
| 管理用のコマンド | U1（登録） | U7（再設定、停止） |

## 単位の中で作る順

| 単位 | 順 |
| :--- | :--- |
| U1 | US5.2、US5.1、US1.1、US1.2、US4.1、US2.1、US2.2、US2.3、US2.4、US3.1、US4.4 |
| U2 | US4.1、US4.2、US4.3 |
| U3 | US1.1、US1.2、US2.1（写真の表示）、US1.3 |
| U4 | US2.1、US2.2、US2.3、US2.4 |
| U5 | US3.1、US3.2、US3.3 |
| U6 | US4.4、US4.2、US4.5、US4.3、US4.6 |
| U7 | US5.2、US5.1 |
| U8 | US6.1 |
| U9 | US7.1 |

## 漏れの確かめ

- 20 件のストーリーは、すべて 1 つ以上の単位に割り当てた
- 9 つの単位は、すべて 1 件以上のストーリーを持つ
- 画面の設計にある 11 画面と、窓、知らせ、管理用のコマンドには、すべて作る単位がある
- どの単位でも作らないと決めたストーリーはない
