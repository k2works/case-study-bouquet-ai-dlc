# データの設計：U6 在庫推移

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U6 で使うデータを決めます。もとにしたのは、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT2、CT6、CT7、CT8、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）と、[質問の回答](functional-design-questions.md)です。値の決まりの詳しい動きは [rules.md](rules.md) にあります。

使う技術には依りません。下の一覧が正本です。U6 は、**保存するデータを足しません**。ここにあるのはすべて、開くたびに計算して返す値です（ADR-005、U1 の BR7.3）。保存されている Material、Stock、Lot、ArrivalPlan、PlannedArrival と受注は、[U1](../../u1-walking-skeleton/functional-design/entities.md) と [U2](../../u2-inventory/functional-design/entities.md) のデータの設計のまま変えず、読むだけです。

## Entities

```yaml
entities:
  - name: ProjectionResult
    term: 在庫推移
    owned_by: InventoryProjection
    description: 1 回の表示のために計算した結果。保存しない
    attributes:
      - {name: materials, type: MaterialProjection の並び, required: true, min_items: 0, note: 並び順は BR16.1、絞り込みは BR16.2}
      - {name: unenteredWithDemand, type: 整数, required: true, min: 0, note: 在庫が未入力で、期間の中に出庫予定がある花材の数。絞り込んでいてもいなくても同じ値}

  - name: MaterialProjection
    term: 花材の在庫推移
    owned_by: InventoryProjection
    description: 1 つの花材の、今日からの見込みと内訳
    attributes:
      - {name: materialId, type: Id, required: true, unique: true, references: Material}
      - {name: name, type: 文字, required: true, note: 商品の今の名前}
      - {name: stockEntered, type: はい・いいえ, required: true, note: 0 本と入力した花材も「はい」}
      - {name: countedAt, type: 日時（日本時間）, required: stockEntered が「はい」のとき}
      - {name: stale, type: はい・いいえ, required: true, note: 入力が古い。未入力なら「いいえ」}
      - {name: days, type: DayFigure の並び, required: true, allowed_sizes: [7, 30], note: 今日から日を飛ばさない}
      - {name: expired, type: 整数, required: stockEntered が「はい」のとき, min: 0, note: 期限切れの本数}
      - {name: unconfirmedArrivals, type: UnconfirmedArrival の並び, required: true, min_items: 0, note: 日の早い順、同じ日は足した順}
      - {name: lots, type: LotFigure の並び, required: true, min_items: 0, note: 入荷日の早い順、同じ日は stock が先。未入力なら空}
    constraints:
      - stockEntered が「いいえ」のとき、countedAt と expired は入れない。0 で埋めない

  - name: DayFigure
    term: 1 日の本数
    owned_by: InventoryProjection
    description: 花材の在庫推移の中の値。1 日分の本数
    attributes:
      - {name: date, type: 日付, required: true}
      - {name: demand, type: 整数, required: true, min: 0, note: 出庫予定}
      - {name: arrival, type: 整数, required: stockEntered が「はい」のとき, min: 0, note: まだ「入荷した」を押していない入荷予定}
      - {name: discard, type: 整数, required: stockEntered が「はい」のとき, min: 0, note: 廃棄予定}
      - {name: available, type: 整数, required: stockEntered が「はい」のとき, min: 0, note: 1 日の終わりの見込み。不足があれば 0}
      - {name: shortage, type: 整数, required: stockEntered が「はい」のとき, min: 0, note: 不足。前の日からの持ち越しを含む}
    constraints:
      - available と shortage の両方が 1 以上になることはない
      - stockEntered が「いいえ」のとき、date と demand だけを入れる。ほかは入れず、0 で埋めない

  - name: LotFigure
    term: 入荷分の内訳
    owned_by: InventoryProjection
    description: 花材の在庫推移の中の値。入荷分ごとの本数と期限
    attributes:
      - {name: source, type: 文字, required: true, allowed: [stock, planned], note: 現在の在庫か、入荷予定か}
      - {name: arrivedOn, type: 日付, required: true, note: planned では入荷する日}
      - {name: quantity, type: 整数, required: true, min: 1, note: stock は、今日の朝の時点で残っているはずの本数（BR15.4）。planned は、その日に入荷する本数の合計}
      - {name: lastUsableDate, type: 日付, required: true, note: 使える最後の日。arrivedOn に品質維持日数を足した日}
    constraints:
      - 同じ source と arrivedOn の組は 1 つだけ
      - planned の arrivedOn は、今日から、示している期間の最後の日まで

  - name: UnconfirmedArrival
    term: 入荷の確認待ち
    owned_by: InventoryProjection
    description: 花材の在庫推移の中の値。日を過ぎても「入荷した」を押していない予定の 1 行
    attributes:
      - {name: expectedOn, type: 日付, required: true, constraints: 今日より前}
      - {name: quantity, type: 整数, required: true, min: 1}

relationships:
  - {from: ProjectionResult, to: MaterialProjection, cardinality: 1 対 0 以上, direction: ProjectionResult が MaterialProjection を持つ}
  - {from: MaterialProjection, to: Material, cardinality: 0 か 1 対 1, direction: MaterialProjection が Material を番号で指す}
  - {from: MaterialProjection, to: DayFigure, cardinality: 1 対 7 か 30, direction: MaterialProjection が DayFigure を持つ}
  - {from: MaterialProjection, to: LotFigure, cardinality: 1 対 0 以上, direction: MaterialProjection が LotFigure を持つ}
  - {from: MaterialProjection, to: UnconfirmedArrival, cardinality: 1 対 0 以上, direction: MaterialProjection が UnconfirmedArrival を持つ}
```

## まとめ

| 値 | U1 から | U6 で足すもの |
| :--- | :--- | :--- |
| ProjectionResult（在庫推移） | 花材の並びだけ | 在庫が未入力で出庫予定のある花材の数 |
| MaterialProjection（花材の在庫推移） | 名前、最後の入力、日ごとの本数 | 入力が古い、期限切れ、入荷の確認待ち、入荷分の内訳 |
| DayFigure（1 日の本数） | 出庫予定、見込み、不足 | 入荷予定、廃棄予定 |
| LotFigure、UnconfirmedArrival | なし | すべて |

- 見込みと不足は、どちらか片方だけが 1 以上になります。廃棄予定は、どちらとも同じ日に出ることがあります
- 使い切った入荷分と、0 本の入荷予定は、内訳にも「入荷の確認待ち」にも入れません（要約）
- 得意先の個人情報は、受け取りも返しもしません。Ordering から受け取るのは、花材、出荷日、本数だけです（CT6）
