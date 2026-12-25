# U6 が扱う情報

前提とした文書: `unit-of-work.md`（U6）、`unit-of-work-story-map.md`、`components.md`（情報の持ち主）、`contract-summary.md`（K2、K3、K5、K7、K8）、`requirements.md`（FR7、FR15、FR16.2、FR17.1）、`functional-design-questions.md`（Q1 から Q4 の回答は、すべて A）、U5 の `entities.md`、`rules.md`、`functional-spec.md`（特に BR 33.3、BR 35.2 と引き継ぎの表）。

U6 が新しく持つ保存する情報は 1 つだけである。届け日の変更の履歴（OrderDeliveryChange）。受注（Order）は U5 の表のまま使い、届け日（deliveryDate）、出荷日（shipDate）、状態（status）、版（version）の値を変える。使用予定（PlannedUse）は Unit ① の形のまま、K7 の `reserveUses`（置き換え）と K5 の `removePlannedUses`（取り消し）を通して変える。表は 1 つ増える（番号 6 の変更。名前は Code Generation で決める）。

保存しない見え方が 2 つある。届け日の変更の可否（DeliveryChangeCheck）と、近い日の案内の 1 つ（NearDate）である。

**持ち主**: OrderDeliveryChange は Ordering が持つ。可否と近い日の組み立ても Ordering が行い、判定の計算は StockPlanning（K7）が行う。得意先向けの画面（CustomerWeb）は、この単位の情報を読まない。

**仮の値**: 近い日の数（3）、履歴の並び、変更の履歴の保存期間は、`rules.md` の「未決の問い」に残している。

## 機械が読む一覧

型の書き方は `contract-summary.md` と同じである。

```yaml
entities:
  - name: OrderDeliveryChange
    owner: Ordering
    description: 受注の届け日を変えた 1 回分の履歴。変更を確定した取引の中で 1 行足す。個人情報（届け先、贈り主、メッセージ、氏名）を持たない。受注の個人情報を消した後も残る（Q1 の A）
    attributes:
      - { name: orderNumber, type: text, required: true, references: Order }
      - { name: changeNo, type: integer, required: true, min: 1, constraints: 受注ごとの 1 から始まる変更の通し番号。(orderNumber, changeNo) は重ならない。受注の行を押さえた取引の中で、今の最大 + 1 を付ける }
      - { name: previousDeliveryDate, type: date, required: true, constraints: 変更の前の届け日 }
      - { name: newDeliveryDate, type: date, required: true, constraints: 変更の後の届け日。previousDeliveryDate と違う }
      - { name: staffId, type: text, required: true, references: Staff, constraints: 操作した担当者。氏名は持たず、表示のときに K2 の getDisplayNames で付ける }
      - { name: changedAt, type: datetime, required: true, constraints: 変更を確定した日時。日本時間で示す }
    constraints:
      - 変更の確定と同じ取引で 1 行足す。変更だけ、履歴だけが残ることはない（AC6.2.5）
      - 行は足すだけで、更新も削除もしない。2 回変えたら 2 行が残る（AC6.2.4）
      - 受注の個人情報を消す操作（U8）の対象にしない。消さない
      - 受注番号に索引を持つ（受注の画面で新しい順に読む）
    relationships:
      - { to: Order, cardinality: 多 対 1, direction: OrderDeliveryChange が Order を指す }

  - name: Order
    owner: Ordering
    description: U5 が作った受注。U6 は、受付済みの間だけ届け日と出荷日を変え、取り消しで状態を変える。ほかの項目（商品、価格、写した構成、個人情報の 5 つ）は変えない
    attributes:
      - { name: deliveryDate, type: date, required: true, constraints: U6 の変更で変わる。変更の後は、今日 + 2 日から今日 + 90 日（変更を確定した日の日本時間）の中 }
      - { name: shipDate, type: date, required: true, constraints: deliveryDate の前日。deliveryDate と同じ更新で変える }
      - { name: status, type: enum(accepted | bundled | shipped | could-not-ship | cancelled), required: true, constraints: U6 は accepted から cancelled への移りだけを作る }
      - { name: version, type: integer, required: true, min: 1, constraints: 届け日の変更でも、取り消しでも 1 進める }
    constraints:
      - 届け日の変更ができるのは、状態が accepted のときだけ（FR7.2、AC6.2.3）
      - 取り消しができるのは、状態が accepted のときだけ（AC6.3.3）。結束済みは取り消せない
      - 変更で、状態、価格、商品、写した構成（OrderMaterial）は変わらない
      - 取り消すと、その受注の使用予定は同じ取引で全部なくなる（AC3.2.2）

  - name: PlannedUse
    owner: StockPlanning
    description: Unit ① の使用予定。U6 は、変更で出荷日を移し（K7 の reserveUses が今の分を外して置き換える）、取り消しで外す（K5 の removePlannedUses）
    attributes:
      - { name: shipDate, type: date, required: true, constraints: 変更の確定で、新しい出荷日になる。受注の shipDate と同じ }
    constraints:
      - 変更の前後で、受注の単品ごとの本数の合計は変わらない（写した構成の本数）
      - 受付済みでない受注は持たない

  - name: DeliveryChangeCheck
    owner: Ordering
    description: 保存しない。S6 の「届け日の変更の可否」の 1 回の結果。調べるたびに計算し直し、確定の判断には使わない（確定は必ず判定をやり直す）
    attributes:
      - { name: orderNumber, type: text, required: true }
      - { name: currentDeliveryDate, type: date, required: true }
      - { name: requestedDeliveryDate, type: date, required: true }
      - { name: requestedShipDate, type: date, required: true, constraints: requestedDeliveryDate の前日 }
      - { name: outcome, type: "enum(changeable | not-changeable | out-of-range | same-date | not-accepted)", required: true, constraints: changeable は「変更できます」。not-accepted は、結束済み、出荷済み、取り消し、出荷できずのとき }
      - { name: blockers, type: "list of { itemCode, date, quantity, earliestArrival }", required: false, constraints: not-changeable のときだけ。社内には単品、日付、本数を示す }
      - { name: nearDates, type: "list of NearDate", required: false, constraints: not-changeable のときだけ。0 から 3 件 }
      - { name: orderVersion, type: integer, required: true, constraints: 調べたときの受注の版。確定の画面が送り返す }

  - name: NearDate
    owner: Ordering
    description: 保存しない。変更できる近い日 1 つ
    attributes:
      - { name: deliveryDate, type: date, required: true }
      - { name: shipDate, type: date, required: true, constraints: deliveryDate の前日 }
```

## 見方

| 情報 | 持ち主 | 保存 | U6 の役割 |
|---|---|---|---|
| OrderDeliveryChange（変更の履歴） | Ordering | する（U6 の表 1 つ） | 変更の確定で 1 行足す。S6 の受注の画面で新しい順に見せる |
| Order（受注） | Ordering | する（U5 の表） | 届け日、出荷日、状態、版を変える |
| PlannedUse（使用予定） | StockPlanning | する（Unit ① の表） | 変更で出荷日を移す。取り消しで外す |
| OrderMaterial（材料の写し） | Ordering | する（U5 の表） | 読むだけ。可否と変更の単品と本数はこれから決める |
| DeliveryChangeCheck、NearDate | Ordering | しない | 可否の表示 |

## 情報の関係

```mermaid
erDiagram
    Order ||--o{ OrderDeliveryChange : "届け日を変えた履歴を持つ"
    Order ||--|{ OrderMaterial : "構成の写し（読むだけ）"
    Order ||--o{ PlannedUse : "受付済みの間だけ使用予定を持つ"
    Staff ||--o{ OrderDeliveryChange : "操作する"
```
<!-- Text fallback: 受注は、届け日を変えた履歴を 0 件以上持つ。受注は材料の写しを 1 件以上持ち、U6 は読むだけ。受付済みの間だけ使用予定を持つ。担当者は変更の履歴を作る。 -->
