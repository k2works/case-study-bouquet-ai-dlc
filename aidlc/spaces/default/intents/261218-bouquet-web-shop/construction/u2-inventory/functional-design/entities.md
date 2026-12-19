# データの設計：U2 在庫と入荷予定

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U2 で足すデータを決めます。もとにしたのは、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT7、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）と、[質問の回答](functional-design-questions.md)です。値の決まりの詳しい動きは [rules.md](rules.md) にあります。

使う技術には依りません。下の一覧が正本です。Material は [U1 のデータの設計](../../u1-walking-skeleton/functional-design/entities.md)のまま変えません。Stock と Lot は項目を変えず、U2 で値の動きが増えるので、その分も含めてここに書きます。

## Entities

```yaml
entities:
  - name: Stock
    term: 現在の在庫
    owned_by: Inventory
    description: 1 つの花材の、入荷日ごとの残りの本数。記録がないことは「在庫が未入力」を表す
    attributes:
      - {name: materialId, type: Id, required: true, unique: true, references: Material}
      - {name: lots, type: Lot の並び, required: true, min_items: 0, note: 行が 1 つもなければ 0 本}
      - {name: countedAt, type: 日時（日本時間）, required: true, note: 在庫を入力した日時。「入荷した」では変えない}
      - {name: changedAt, type: 日時（日本時間）, required: true, note: 最後に変えた日時。在庫の保存と、在庫に足した「入荷した」で変わる}
      - {name: version, type: 整数, required: true, default: 1, min: 1, note: changedAt と同じときに 1 増える}
    constraints:
      - lots に、同じ入荷日は 1 回だけ入る
      - changedAt は、countedAt と同じか、それより後

  - name: Lot
    term: 入荷分
    owned_by: Inventory
    description: 現在の在庫の中の値
    attributes:
      - {name: arrivedOn, type: 日付, required: true, constraints: 保存したか移した日まで}
      - {name: quantity, type: 整数, required: true, min: 0}

  - name: ArrivalPlan
    term: 入荷予定
    owned_by: Inventory
    description: 1 つの花材の、これから入荷する予定と、届いたかを確かめていない予定。一度も保存していない花材には記録がない
    attributes:
      - {name: materialId, type: Id, required: true, unique: true, references: Material}
      - {name: arrivals, type: PlannedArrival の並び, required: true, min_items: 0}
      - {name: changedAt, type: 日時（日本時間）, required: true, note: 最後に変えた日時。入荷予定の保存と「入荷した」で変わる}
      - {name: version, type: 整数, required: true, default: 1, min: 1, note: changedAt と同じときに 1 増える。記録がないときは 0 として扱う}
    constraints:
      - arrivals に、同じ日の行が 2 つ以上あってよい。見分けるのは arrivalId だけ

  - name: PlannedArrival
    term: 入荷予定の行
    owned_by: Inventory
    description: 入荷予定の中の 1 行。1 回の入荷を表す
    attributes:
      - {name: arrivalId, type: Id, required: true, unique: true, note: 部品が決め、日や本数を直しても変えない。消えた行の番号は使い直さない}
      - {name: expectedOn, type: 日付, required: true, constraints: 新しく入れるときと直すときは今日から。過ぎた行は残る}
      - {name: quantity, type: 整数, required: true, min: 0}

relationships:
  - {from: Stock, to: Material, cardinality: 0 か 1 対 1, direction: Stock が Material を指す}
  - {from: ArrivalPlan, to: Material, cardinality: 0 か 1 対 1, direction: ArrivalPlan が Material を指す}
  - {from: Stock, to: Lot, cardinality: 1 対 0 以上, direction: Stock が Lot を持つ}
  - {from: ArrivalPlan, to: PlannedArrival, cardinality: 1 対 0 以上, direction: ArrivalPlan が PlannedArrival を持つ}
```

## まとめ

| データ | U2 でできること |
| :--- | :--- |
| Stock（現在の在庫） | 入れ替える（U1 のまま）、「入荷した」で足す |
| ArrivalPlan（入荷予定） | 行を足す、直す、除く、「入荷した」で 1 行を消す、読む |

- 「入荷の確認待ち」は保存しません。行の日が今日より前かどうかで、読むたびに決めます（BR10.5）
- 「入荷した」の履歴は残しません。予定の行は消え、在庫の本数だけが残ります（要件の範囲外）
- だれが直したかは記録しません（要約）

### 部品の一覧との違い

| 違い | 理由 |
| :--- | :--- |
| ArrivalPlan に `changedAt` を足した | ほかの人が先に直した日時を示すため（NFR4、要約） |

データの形が変わるので、保存したデータは架空のデータから作り直します。古いデータを移す仕組みは作りません（NFR13）。
