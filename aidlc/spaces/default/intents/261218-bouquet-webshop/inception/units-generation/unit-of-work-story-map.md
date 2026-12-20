# ストーリーとユニットの対応（Story Map）

ストーリーは `stories.md`、ユニットは `unit-of-work.md` によります。1 つのストーリーを複数のユニットで作るときは、どの受入条件をどのユニットで満たすかを「分担」に書きます。

## 対応表

| Story | Unit ID | Directory | 分担 |
| :--- | :--- | :--- | :--- |
| US1.1 | U1; U3 | u1-walking-skeleton; u3-catalog | U1：AC1.1.1。U3：AC1.1.2〜AC1.1.5 |
| US1.2 | U3; U4; U5 | u3-catalog; u4-ordering; u5-inventory | U3：修正の画面と AC1.2.3。U4：AC1.2.1（届け日の計算と受付済みの注文）。U5：AC1.2.2（在庫の使える最後の日） |
| US1.3 | U1; U3 | u1-walking-skeleton; u3-catalog | U1：AC1.3.1。U3：AC1.3.2〜AC1.3.4 |
| US1.4 | U3 | u3-catalog | すべて |
| US2.1 | U1; U3 | u1-walking-skeleton; u3-catalog | U1：AC2.1.1 のうち販売中の花束の表示、AC2.1.2。U3：AC2.1.1 のうち販売停止を出さないこと、AC2.1.3 |
| US2.2 | U1; U2 | u1-walking-skeleton; u2-accounts | U1：AC2.2.1、AC2.2.6。U2：AC2.2.2〜AC2.2.5 |
| US2.3 | U1; U2 | u1-walking-skeleton; u2-accounts | U1：AC2.3.1。U2：AC2.3.2〜AC2.3.7 |
| US2.4 | U1; U4 | u1-walking-skeleton; u4-ordering | U1：届け日と届け先を入れて確認へ進むこと、AC2.4.6。U4：AC2.4.1〜AC2.4.5、AC2.4.7 |
| US2.5 | U1; U4 | u1-walking-skeleton; u4-ordering | U1：AC2.5.1。U4：AC2.5.2〜AC2.5.6 |
| US3.1 | U1; U4 | u1-walking-skeleton; u4-ordering | U1：AC3.1.1。U4：AC3.1.2〜AC3.1.5 |
| US3.2 | U4 | u4-ordering | すべて |
| US3.3 | U4 | u4-ordering | すべて |
| US3.4 | U7; U8 | u7-operations-tools; u8-phone-order | U7：AC3.4.7（電話の受注をテスト用のデータで用意する）。U8：AC3.4.1〜AC3.4.6 |
| US4.1 | U5; U6 | u5-inventory; u6-stock-projection | U5：AC4.1.1〜AC4.1.5、AC4.1.6 のうち保存。U6：AC4.1.6 のうち在庫推移 |
| US4.2 | U5; U6 | u5-inventory; u6-stock-projection | U5：AC4.2.1、AC4.2.2、AC4.2.4 のうち修正と削除、AC4.2.5。U6：AC4.2.3、AC4.2.4 のうち在庫推移、AC4.2.6 |
| US4.3 | U5 | u5-inventory | すべて |
| US4.4 | U6 | u6-stock-projection | すべて |
| US4.5 | U6 | u6-stock-projection | すべて |
| US4.6 | U6 | u6-stock-projection | すべて |
| US4.7 | U6 | u6-stock-projection | すべて |
| US4.8 | U9 | u9-stock-chart | すべて |
| US5.1 | U1; U2 | u1-walking-skeleton; u2-accounts | U1：AC5.1.1。U2：AC5.1.2〜AC5.1.6 |
| US5.2 | U1; U2; U3; U4; U5; U6; U8 | u1-walking-skeleton; u2-accounts; u3-catalog; u4-ordering; u5-inventory; u6-stock-projection; u8-phone-order | U1：入口で断る仕組み、AC5.2.4 のうちほかの得意先の注文（S-02c）。U2：AC5.2.1、AC5.2.4 のうち得意先がスタッフ向けの画面を開けないこと。U4：AC5.2.4 のうちほかの得意先の注文（S-02c の仕上げ）。U3〜U6、U8：自分の機能の、AC5.2.3 の表の行と、AC5.2.2 のメニューの項目 |
| US5.3 | U7 | u7-operations-tools | すべて |
| US5.4 | U7 | u7-operations-tools | すべて |

Reached through: `unit-of-work.md` の「画面とユニットの対応」にある画面、または U7 のコマンド

## 複数のユニットにまたがるストーリー

- **U1 と、その後のユニット**（US1.1、US1.3、US2.1〜US2.5、US3.1、US5.1）：U1 で必要最小限を通し、後のユニットで残りの受入条件を満たします。U1 が終わっても、これらのストーリーは完了にしません。
- **US1.2**：修正の画面は U3 が作ります。その結果が届け日と在庫に正しく反映されることは、それぞれを作る U4 と U5 が、テスト用のデータで確かめます。修正の画面から通した確認は、U3〜U5 がそろった後の Build and Test で行います。
- **US1.4 と US2.5**：販売停止の花束の確定を断ることは、AC1.4.1 のために U3 が先に入れます。U4 は、それを使って AC2.5.3 を仕上げます。
- **US5.2**：入口で断る仕組みは U1 が、役割に応じた画面の動きは U2 が作り、機能を作るユニットが、自分の行のテストを足します。すべての行がそろうのは、U6（Should も作るなら U8）が終わったときです。

## ユニットの中の順番

| ユニット | 順番 |
| :--- | :--- |
| U1 | US5.1 → US1.1 → US1.3 → US2.1 → US2.2 → US2.3 → US2.4 → US2.5 → US3.1 → US5.2 |
| U2 | US5.2 → US5.1 → US2.2 → US2.3 |
| U3 | US1.1 → US1.2 → US1.3 → US1.4 → US2.1 → US5.2 |
| U4 | US2.4 → US1.2 → US2.5 → US3.1 → US3.2 → US3.3 → US5.2 |
| U5 | US4.1 → US4.2 → US4.3 → US1.2 → US5.2 |
| U6 | US4.4 → US4.5 → US4.6 → US4.7 → US4.1 → US4.2 → US5.2 |
| U7 | US5.3 → US5.4 → US3.4 |
| U8 | US3.4 → US5.2 |
| U9 | US4.8 |

## 対応の確認

25 個のストーリーすべてに、1 つ以上のユニットがあります。9 つのユニットすべてに、1 つ以上のストーリーがあります。
