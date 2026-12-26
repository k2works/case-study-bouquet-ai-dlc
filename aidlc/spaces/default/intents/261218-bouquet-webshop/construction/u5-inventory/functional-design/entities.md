# 情報の形（Entities）- U5 在庫と入荷予定の入力

U5 で新しく持つ情報です。単品（Item）は U3 が持ち、U5 は単品の番号だけで指します。使える最後の日は、保存せず、表示と判断のたびに、単品の今の品質維持日数から求めます（C3、ADR-005）。

```yaml
entities:
  - name: ItemStock
    description: 単品 1 つの、最後に数えた在庫の記録。保存の単位であり、版の番号の持ち主
    attributes:
      - { name: itemId, type: 単品の番号, required: true, unique: true, references: Item, constraints: 単品 1 つにつき、記録は 1 つまで }
      - { name: countedOn, type: 日付, required: true, constraints: 今日まで。保存は必ず数えた日を伴うので、記録があれば空ではない }
      - { name: version, type: 整数, required: true, default: 1, min: 1, constraints: 保存のたびに 1 増える。初めて保存するときは、記録がないことを版 0 と数える }
      - { name: updatedAt, type: 日時, required: true, constraints: 最後に保存した日時（日本時間） }
      - { name: updatedByStaffId, type: スタッフの番号, required: true, references: StaffMember }
      - { name: updatedByName, type: 文字列, required: true, constraints: 保存したときのスタッフの氏名の写し。あとで氏名が変わっても変えない }
    constraints:
      - 数えた日は、保存した日より後にならない
      - 入荷日ごとの在庫（StockLot）は 50 行まで
    relationships:
      - { to: StockLot, cardinality: "1 : 0..50", direction: 持つ }
  - name: StockLot
    description: 数えた日の朝に、入荷日ごとに残っていた数量
    attributes:
      - { name: itemId, type: 単品の番号, required: true, references: ItemStock }
      - { name: arrivedOn, type: 日付, required: true, constraints: 数えた日より前。同じ単品の中で重ならない }
      - { name: quantity, type: 整数, required: true, min: 0, constraints: 0 以上 }
    constraints:
      - 保存のたびに、その単品の行をすべて置き換える
      - 使える最後の日（入荷日 + 品質維持日数）が数えた日より前の行は、受け付けない
  - name: ExpectedArrival
    description: これから届く予定の、入荷する日と数量
    attributes:
      - { name: arrivalId, type: 番号, required: true, unique: true }
      - { name: itemId, type: 単品の番号, required: true, references: ItemStock }
      - { name: arrivesOn, type: 日付, required: true, constraints: 新しく入れる、または日付を変えるときは、今日以降 }
      - { name: quantity, type: 整数, required: true, min: 1, constraints: 1 以上 }
    constraints:
      - 同じ単品で 50 件まで
      - 同じ単品の同じ日に、複数の件を持てる（まとめない）
    relationships:
      - { to: ItemStock, cardinality: "0..50 : 1", direction: 持たれる }
```

## 見る形（保存しない）

| 形 | 持つもの | 使う所 |
| :--- | :--- | :--- |
| 在庫の入力の形（StockForm） | 単品、数えた日、入荷日ごとの在庫の行（入荷日、数量、使える最後の日）、入荷予定の件（番号、入荷する日、数量、直せるか）、更新した日時とスタッフの氏名、版の番号、今日の在庫が未入力か | S-06 |
| 保存の入力の形（StockInput） | 単品、版の番号、数えた日、在庫の行、入荷予定の件（番号があれば修正、なければ追加）、削除する件の番号（画面で「削除する」を選んだ件だけ）。入力にない件は、削除ではなく、そのまま残す。数えた日より前で画面に出していない件は、入力に現れず、変わらない | S-06 の保存 |
| 単品の選択の行（StockItemRow） | 単品の番号、名前、数えた日、今日は未入力か | S-06 の左の一覧 |
| 在庫と入荷予定（C6） | 数えた日、入荷日ごとの在庫、入荷予定（数えた日以降）。U6 が読む | U6 |

## 補足

- 在庫を一度も入れていない単品は、記録を持たない。画面は版 0、数えた日なし、行なしで出す。
- 数えた日より前の入荷予定は、消さずに残す（Q2）。S-06 に出さず、C6 も返さない。数えた日を前の日に直して保存すると、また計算に入る。
- 使える最後の日は、在庫の行の画面の表示と、受け付けの判断にだけ使い、保存しない。単品の品質維持日数を直すと、次に開いたときの表示が変わる（AC1.2.2）。

## Sources

- `inception/domain-design/components.md`（Inventory）、`inception/contract-design/contract-summary.md`（C6）
- `requirements.md` の FR8、`stories.md` の US4.1〜US4.3、AC1.2.2
- `functional-design-questions.md`（Q1〜Q3）
