# データの形（Entities）- U3 商品

U3 では、新しいデータは作りません。U1 で作った単品（Item）と花束（Bouquet）に、項目を 1 つずつと、重なりを断る決まりを足します。ここに書いていない項目は、U1 の `entities.md` のままです。

```yaml
entities:
  - name: Item
    owner: Catalog
    change: 項目と決まりを足す
    description: 花束の材料になる単品
    attributes:
      - { name: name, type: text, required: true, unique: true, constraints: 前後の空白を除いた値で保存し、文字がまったく同じものを重なりとみなす。全角と半角、大文字と小文字は区別する }
      - { name: revision, type: integer, required: true, default: 1, min: 1, constraints: 更新の回数。登録したときは 1。直して保存するたびに 1 増える。画面から好きな値には変えられない }

  - name: Bouquet
    owner: Catalog
    change: 項目と決まりを足す
    description: 得意先が選ぶ花束（商品）
    attributes:
      - { name: name, type: text, required: true, unique: true, constraints: 重なりの比べ方は Item と同じ。販売停止の花束の名前とも比べる }
      - { name: revision, type: integer, required: true, default: 1, min: 1, constraints: 更新の回数。登録したときは 1。直して保存するたび、販売状態が変わるたびに 1 増える }
      - { name: saleStatus, type: enum, required: true, allowed: [販売中, 販売停止], default: 販売中, constraints: U3 から、登録と修正の画面、一覧の画面で変えられる }
      - name: composition
        type: list
        required: true
        constraints: 1 行以上、50 行以下。同じ単品は 1 行だけ
        of:
          - { name: itemId, type: id, required: true, references: Item }
          - { name: quantity, type: integer, required: true, min: 1 }

relationships:
  - { from: Bouquet, to: Item, cardinality: 多対多（1 つの花束に 1 種類以上）, meaning: 花束に使う単品と数量 }
```

## まとめ

| データ | 日本語 | U3 での変更 |
| :--- | :--- | :--- |
| Item | 単品 | 更新の回数を足す。同じ名前を断る |
| Bouquet | 花束 | 更新の回数を足す。同じ名前と、構成の中の同じ単品を断る |

- 更新の回数（revision）は、画面を開いた後にほかの人が保存したかどうかを知るためのものです（Q1）。画面には出しません。
- 単品の名前は Item だけが持ちます。単品の名前を変えると、その単品を使う花束の表示にも新しい名前が出ます。受け付け済みの受注は、注文したときの名前を写して持っているので変わりません（U1 の決まり 4.6）。
- 更新した人と日時は持ちません（Q1）。
- 重なりを断る決まりは、データベースにも置きます。決まりを足す前から同じ名前があると、足せません。本番のデータはまだなく、あるとすれば開発者の手元のデータだけです。

## Sources

- `construction/u1-walking-skeleton/functional-design/entities.md`
- `inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`（C0、C3）
- `inception/requirements-analysis/requirements.md`（FR1、FR2）
- `functional-design-questions.md`（Q1〜Q3）
