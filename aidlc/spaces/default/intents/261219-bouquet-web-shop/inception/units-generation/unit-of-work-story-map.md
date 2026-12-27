# 物語と作業単位の対応

前提とした文書: `stories.md`（US と AC の番号）、`unit-of-work.md`（作業単位）、`mockups.md`（画面の番号）、`requirements.md`、`components.md`。

## 対応の一覧

| 物語 | Unit ID | Directory | 分け方 |
|---|---|---|---|
| US1.1 | U1 | u1-walking-skeleton | |
| US1.2 | U1 | u1-walking-skeleton | |
| US1.3 | U1; U2; U5 | u1-walking-skeleton; u2-catalog-and-staff; u5-customer-ordering | U1 は登録と変更、U2 は写真、U5 は注文画面への表示と、注文したときの構成と価格を残すこと |
| US1.4 | U2; U4; U5 | u2-catalog-and-staff; u4-purchasing; u5-customer-ordering | U2 は停止と削除、U4 は停止中の単品の発注（AC1.4.4）、U5 は注文画面から消えること |
| US1.5 | U3 | u3-stock-planning | |
| US1.6 | U2; U5 | u2-catalog-and-staff; u5-customer-ordering | U2 は登録、U5 は得意先向けの表示と、未登録の知らせ |
| US2.1 | U5 | u5-customer-ordering | |
| US2.2 | U1; U5 | u1-walking-skeleton; u5-customer-ordering | U1 は社内、U5 は得意先 |
| US2.3 | U1; U2 | u1-walking-skeleton; u2-catalog-and-staff | U1 は最初の管理者（AC2.3.5）、U2 は登録と停止 |
| US2.4 | U2; U5 | u2-catalog-and-staff; u5-customer-ordering | U2 は社内の担当者の分、U5 は得意先の分 |
| US3.1 | U3 | u3-stock-planning | |
| US3.2 | U1; U3 | u1-walking-skeleton; u3-stock-planning | U1 は計算と表、U3 は廃棄の記録への案内 |
| US3.3 | U3 | u3-stock-planning | |
| US3.4 | U3; U4; U7 | u3-stock-planning; u4-purchasing; u7-bundling-shipping | U3 は枠、不足、期限。U4 は未入荷と入荷予定。U7 は出荷の記録がない受注と、今日の件数 |
| US4.1 | U4 | u4-purchasing | |
| US4.2 | U4 | u4-purchasing | |
| US4.3 | U4 | u4-purchasing | |
| US4.4 | U4 | u4-purchasing | |
| US4.5 | U4 | u4-purchasing | |
| US4.6 | U3 | u3-stock-planning | |
| US4.7 | U4 | u4-purchasing | |
| US5.1 | U5 | u5-customer-ordering | |
| US5.2 | U5 | u5-customer-ordering | |
| US5.3 | U5 | u5-customer-ordering | |
| US5.4 | U5 | u5-customer-ordering | |
| US6.1 | U5; U6 | u5-customer-ordering; u6-delivery-change | U5 は検索と表示（AC6.1.1）、U6 は変更の可否 |
| US6.2 | U6 | u6-delivery-change | |
| US6.3 | U6 | u6-delivery-change | |
| US7.1 | U7 | u7-bundling-shipping | |
| US7.2 | U7 | u7-bundling-shipping | |
| US7.3 | U7 | u7-bundling-shipping | |
| US7.4 | U7 | u7-bundling-shipping | |
| US8.1 | U3 | u3-stock-planning | |
| US8.2 | U3 | u3-stock-planning | |
| US9.1 | U1; U2 | u1-walking-skeleton; u2-catalog-and-staff | U1 は記録を残すこと、U2 は見る画面 |
| US9.2 | U8 | u8-privacy-and-backup | |

どの物語も、画面か命令を持つ単位が受け持つ。取り決めや部品だけの単位はない。

## ほかの単位がそろってから通しで確かめる受け入れ条件

次の条件は、受け持つ単位が確認用のデータで作って確かめる。本物の操作で始まる通しの確かめは、右の単位が自分のテストに加える。通しで確かめる単位は、作る単位に必ず頼っているため、終わった単位を直しに戻る必要はない。

| 条件 | 内容 | 作る単位 | 通しで確かめる単位 |
|---|---|---|---|
| AC1.4.1 | 停止した商品の、受付済みの受注を最後まで届けられる | U5（注文画面から消える） | U6（届け日の変更）、U7（結束と出荷） |
| AC1.4.2 | 停止の小窓の件数 | U2 | U4（発注）、U5（受注） |
| AC1.4.6 | 使われたものは削除できない | U2 | U4（発注に使った単品）、U5（受注に使った商品） |
| AC3.2.2 | 取り消しと出荷できずの受注が、使用予定から外れる | U1 | U6（取り消し）、U7（出荷できず） |
| AC3.3.4 | 発注を記録すると、不足が消える | U3 | U4 |
| AC3.4.3 | 得意先の注文で生じた不足が、今日の作業に加わる | U3 | U5 |
| AC5.3.2 | 出荷済みが、得意先の履歴に出る | U5 | U7 |
| AC8.2.1 | 入荷と廃棄の本数から、廃棄率を出す | U3 | U4（発注した花の入荷） |
| AC9.1.3 | 得意先は、操作の記録を開けない | U2 | U5 |

## 単位ごとの、中での順番

前のものが後のものの前提になる順に並べた。単位どうしの順番ではない。

| 単位 | 中での順番 |
|---|---|
| U1 | US2.3（最初の管理者）→ US2.2（社内）→ US9.1（記録を残す）→ US1.1 → US1.2 → US1.3（登録）→ US3.2 |
| U2 | US1.4 → US1.3（写真）→ US1.6 → US2.3 → US2.4（社内）→ US9.1（見る画面） |
| U3 | US1.5 → US3.1 → US3.3 → US3.4（不足と期限）→ US8.1 → US3.2（廃棄への案内）→ US4.6 → US8.2 |
| U4 | US4.1 → US1.4（停止中の単品）→ US4.2 → US4.3 → US4.4 → US3.4（未入荷と入荷予定）→ US4.5 → US4.7 |
| U5 | US2.1 → US2.2（得意先）→ US2.4（得意先）→ US1.6（表示と知らせ）→ US5.1 → US1.4（注文画面）→ US5.2 → US1.3（構成と価格を残す）→ US5.3 → US6.1（検索と表示）→ US5.4 |
| U6 | US6.1（可否）→ US6.2 → US6.3 |
| U7 | US7.1 → US7.2 → US7.3 → US7.4 → US3.4（件数と、記録がない受注） |
| U8 | US9.2（保存期間 → 得意先の求め → 控えから戻した後） |

## 物語になっていない要件の受け持ち

`stories.md` で物語にしなかった要件を、次の単位が受け持つ。どう満たすかは、後の設計の段階で決める。

| 要件 | 受け持つ単位 |
|---|---|
| NFR1、NFR2 性能と規模 | U1 が測る方法の土台を作る。U3（在庫予定の一覧）、U5（同時に使う得意先 50 人）、U6（届け日の可否）が、自分の画面を測る |
| NFR3、NFR4、NFR7、NFR8 安全と正しさ | 操作を作るすべての単位 |
| NFR5 ログインの切れ方 | U1（社内）、U5（得意先） |
| NFR6、NFR10、NFR14 つながる範囲、見守り、導入 | U1 |
| NFR9 控え | U8。起動し直しても記録が残ることは U1 |
| NFR11、NFR12 使いやすさ、機器 | 画面を作るすべての単位 |
| NFR13 テスト | すべての単位。自動の確認の土台は U1 |
| NFR15 言葉と時刻 | すべての単位。日本時間と円の扱いの土台は U1 |

## 抜けの確認

- 36 個の物語すべてに、1 つ以上の単位がある。
- 8 つの単位すべてに、1 つ以上の物語がある。
- いくつもの単位にまたがる物語は 10 個（US1.3、US1.4、US1.6、US2.2、US2.3、US2.4、US3.2、US3.4、US6.1、US9.1）である。分け方は上の一覧に書いた。
- `mockups.md` の 21 個の画面は、すべて `unit-of-work.md` の「画面と単位の対応」にある。
