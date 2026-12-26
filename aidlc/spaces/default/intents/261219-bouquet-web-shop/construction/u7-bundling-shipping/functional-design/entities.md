# U7 が扱う情報

前提とした文書: `unit-of-work.md`（U7）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K3、K5、K7、K8、K10）、`requirements.md`（FR4.4、FR4.5、FR8、FR16.1、FR16.2、FR17.1）、`functional-design-questions.md`（Q1 から Q6 の回答は、すべて A）、U5 の `entities.md`、`rules.md`、`functional-spec.md`、U6 の `entities.md`。

U7 が新しく持つ保存する情報は、ない（Q4 の A）。受注（Order）は U5 の表のまま使い、状態（status）、出荷済みにした日（shippedOn）、出荷できずにした日（couldNotShipOn）、版（version）の値を変える。入荷分（StockLot）の残りの本数を減らし、在庫の増減（StockChange）に結束の行（kind が bundled）を足し、使用予定（PlannedUse）を外す。この 3 つは Unit ① が作った表で、形は変えない。したがって、移行（表の追加）はない。

保存しない見え方が 5 つある。結束指示（BundlingInstruction）、結束指示の中の 1 つの商品（BundlingLine）、受注ごとの入荷分の割り当て（LotAllocation）、出荷の画面の 1 行（ShipmentRow）、出荷できずの月ごとの件数（CouldNotShipCount）である。S2 に出す知らせと件数（TodoNotice、TodayCount）は、K10 の形のまま、この単位が読み込みの処理を足す。

**持ち主**: Order は Ordering、StockLot、StockChange、PlannedUse は StockPlanning が持つ。割り当ての計算は StockPlanning（calculation）、結束指示と出荷の画面の組み立ては Ordering が行う。得意先向けの画面（CustomerWeb）は、この単位の情報を読まない（受注の今の状態を、履歴で読むだけ）。

**仮の値**: 1 回の件数の上限（測るまで 100、測定で下げる。画面の表示の区切りも 100）、月ごとの件数の範囲、同じ入荷日の入荷分の順は、`rules.md` の「未決の問い」に残している。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。

```yaml
entities:
  - name: Order
    owner: Ordering
    description: U5 が作った受注。U7 は、結束で受付済みから結束済みへ、出荷で結束済みから出荷済みへ、出荷できずで受付済みから出荷できずへ、状態を変える。ほかの項目（商品、価格、写した構成、届け日、出荷日、個人情報の 5 つ）は変えない
    attributes:
      - { name: status, type: enum(accepted | bundled | shipped | could-not-ship | cancelled), required: true, constraints: "U7 が作る移りは、accepted から bundled（出荷日の当日）、accepted から could-not-ship（出荷日の当日以降）、bundled から shipped（いつでも）の 3 つだけ" }
      - { name: shippedOn, type: date, required: false, constraints: 出荷済みにした日（日本時間）。status が shipped のときだけ値がある。個人情報を消す期限の数え始め（FR17.1） }
      - { name: couldNotShipOn, type: date, required: false, constraints: 出荷できずにした日（日本時間）。status が could-not-ship のときだけ値がある。月ごとの件数の月の元になる }
      - { name: version, type: integer, required: true, min: 1, constraints: 結束、出荷、出荷できずのどれでも 1 進める }
    constraints:
      - 結束できるのは、status が accepted で、shipDate が今日（日本時間）の受注だけ（AC7.2.4）
      - 出荷済みにできるのは、status が bundled の受注だけ（AC7.3.3）
      - 出荷できずにできるのは、status が accepted で、shipDate が今日以前の受注だけ（AC7.4.2）
      - 結束、出荷、出荷できずで、届け日、出荷日、商品、価格、写した構成（OrderMaterial）、個人情報の 5 つは変わらない
      - 結束した日と担当者は、受注には持たない（Q4 の A）。在庫の増減の記録と操作の記録で読む
      - 状態を戻す移りはない（Q5 の A）

  - name: StockLot
    owner: StockPlanning
    description: Unit ① の入荷分。U7 は、結束で、使った分だけ remainingQuantity を減らす
    attributes:
      - { name: remainingQuantity, type: integer, required: true, min: 0, constraints: 結束で減る。0 未満にならない }
    constraints:
      - 結束で使える入荷分は、remainingQuantity が 1 以上で、expiryDate が今日以降のものだけ（期限を過ぎて廃棄が記録されていない分は使えない。FR4.9）
      - 割り当ては、arrivalDate の古い順（同じ日は lotId の順）（FR4.4）
      - 結束は、receivedQuantity、arrivalDate、expiryDate、origin を変えない

  - name: StockChange
    owner: StockPlanning
    description: Unit ① の在庫の増減の記録。U7 は、結束で使った入荷分ごとに、kind が bundled の行を 1 件ずつ足す
    attributes:
      - { name: kind, type: "enum(received | initial | bundled | disposed | damaged | miscounted)", required: true, constraints: U7 が作るのは bundled だけ }
      - { name: quantity, type: integer, required: true, constraints: 結束では負（使った本数） }
      - { name: quantityBefore, type: integer, required: true }
      - { name: quantityAfter, type: integer, required: true, constraints: quantityBefore + quantity。0 以上 }
      - { name: businessDate, type: date, required: true, constraints: 結束した日（今日。日本時間） }
      - { name: orderNumber, type: text, required: false, references: Order, constraints: kind が bundled のとき必ず入る }
      - { name: staffId, type: text, required: false, references: Staff, constraints: 結束した担当者 }
    constraints:
      - 行は足すだけで、更新も削除もしない
      - 結束 1 件の本数の合計（単品ごと）は、受注の写した構成の本数と同じ
      - 廃棄率の計算（FR13）は、bundled を入荷本数にも廃棄本数にも含めない

  - name: PlannedUse
    owner: StockPlanning
    description: Unit ① の使用予定。U7 は、結束と出荷できずで、その受注の分を外す
    attributes:
      - { name: orderNumber, type: text, required: true, references: Order }
    constraints:
      - 結束、出荷できずと同じ取引で、受注の使用予定を全部外す
      - 受付済みでない受注は持たない（結束済み、出荷済み、出荷できず、取り消し）

  - name: BundlingInstruction
    owner: Ordering
    description: 保存しない。S7 の「結束する」の 1 回の表示。出荷日（初めは今日）を選ぶたびに、組み立て直す。確定の判断には使わない（確定は、取引の中で、確かめと割り当てをやり直す）
    attributes:
      - { name: shipDate, type: date, required: true }
      - { name: isToday, type: boolean, required: true, constraints: 今日なら結束済みのボタンと、使う入荷分を出す }
      - { name: lines, type: "list of BundlingLine", required: true, constraints: 商品ごと。受付済みの受注がなければ空（「この日に出荷する受注はありません。」） }
      - { name: overdueAccepted, type: "list of { orderNumber, shipDate }", required: false, constraints: 過ぎた日を選んだときの、受付済みの受注。出荷できずにする、S6 へのリンクの元 }

  - name: BundlingLine
    owner: Ordering
    description: 保存しない。結束指示の中の 1 つの商品。作る数と、使う単品ごとの本数、足りる受注と足りない受注の別
    attributes:
      - { name: productCode, type: text, required: true, constraints: 受注の写した商品の番号。名前は受注の写しを使う }
      - { name: orderCount, type: integer, required: true, min: 1, constraints: 作る数。受付済みの受注の数 }
      - { name: itemTotals, type: "list of { itemCode, quantity }", required: true, constraints: 単品ごとの合計の本数 }
      - { name: allocations, type: "list of { itemCode, lots: [{ arrivalDate, quantity }] }", required: false, constraints: 今日のときだけ。割り当てた入荷分。出荷日が今日の受付済みの全受注を、商品をまたいで注文番号の順に 1 本の流れで割り当てた結果のうち、この商品の受注の分を集めたもの（結束の確定のときの割り当てと同じ範囲） }
      - { name: bundleableOrders, type: "list of { orderNumber, version }", required: false, constraints: 今日のときだけ。足りる受注。まとめて結束するボタンの対象で、ボタンに件数を書く }
      - { name: shortOrders, type: "list of { orderNumber, shortages: [{ itemCode, quantity }] }", required: false, constraints: 今日のときだけ。足りない受注と、足りない単品と本数（その受注の番号の時点の残りに対する本数。「先の受注の分を含めて足りません」と示す）。出荷できずにする、在庫数を直す（S3-3）の元 }

  - name: LotAllocation
    owner: StockPlanning
    description: 保存しない。1 つの受注の入荷分の割り当て、または不足。同じ入力から、いつも同じ結果になる
    attributes:
      - { name: orderNumber, type: text, required: true }
      - { name: feasible, type: boolean, required: true }
      - { name: parts, type: "list of { itemCode, lotId, arrivalDate, quantity }", required: false, constraints: feasible のときだけ。単品ごとに入荷日の古い順 }
      - { name: shortages, type: "list of { itemCode, quantity }", required: false, constraints: feasible でないときだけ。足りない単品と本数 }
    constraints:
      - 足りない受注は、何も使わない。後の受注の割り当てに影響しない
      - parts の本数の合計は、受注の写した構成の本数と同じ

  - name: ShipmentRow
    owner: Ordering
    description: 保存しない。S7 の「出荷する」の 1 行。結束済みの受注 1 件の、届け先の表示
    attributes:
      - { name: orderNumber, type: text, required: true }
      - { name: productName, type: text, required: true, constraints: 受注の写し }
      - { name: recipientName, type: text, required: false, constraints: 個人情報。消した後は「個人情報は消去済みです」と示す }
      - { name: recipientAddress, type: text, required: false, constraints: 個人情報 }
      - { name: recipientPhone, type: text, required: false, constraints: 個人情報 }
      - { name: message, type: text, required: false, constraints: 個人情報。なければ「メッセージなし」 }
      - { name: version, type: integer, required: true, constraints: 出荷済みにする操作が送り返す }
    constraints:
      - 動作の記録、要求の記録、操作の記録に、個人情報の 4 つを出さない

  - name: CouldNotShipCount
    owner: Ordering
    description: 保存しない。出荷できずにした日の月ごとの件数。0 件の月も返す
    attributes:
      - { name: month, type: text, required: true, constraints: 日本時間の年月 }
      - { name: count, type: integer, required: true, min: 0 }
```

## 見方

| 情報 | 持ち主 | 保存 | U7 の役割 |
|---|---|---|---|
| Order（受注） | Ordering | する（U5 の表） | 状態、出荷済みにした日、出荷できずにした日、版を変える |
| StockLot（入荷分） | StockPlanning | する（Unit ① の表） | 結束で残りを減らす |
| StockChange（在庫の増減） | StockPlanning | する（Unit ① の表） | 結束の行（bundled）を足す |
| PlannedUse（使用予定） | StockPlanning | する（Unit ① の表） | 結束と出荷できずで外す |
| OrderMaterial（材料の写し） | Ordering | する（U5 の表） | 読むだけ。作る数と単品ごとの本数、割り当ての元 |
| BundlingInstruction、BundlingLine、LotAllocation、ShipmentRow、CouldNotShipCount | Ordering、StockPlanning | しない | S7 の表示、S2 の知らせ |

## 情報の関係

```mermaid
erDiagram
    Order ||--|{ OrderMaterial : "構成の写し（読むだけ）"
    Order ||--o{ PlannedUse : "受付済みの間だけ使用予定を持つ"
    Order ||--o{ StockChange : "結束で在庫の増減の記録を残す"
    StockLot ||--o{ StockChange : "入荷分ごとに増減を残す"
    Staff ||--o{ StockChange : "結束する"
```
<!-- Text fallback: 受注は材料の写しを持ち（読むだけ）、受付済みの間だけ使用予定を持つ。結束すると、受注に紐づく在庫の増減の記録が入荷分ごとに 1 件ずつ残り、担当者が結束する。新しく保存する表はない。 -->
