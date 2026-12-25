# データの設計：U4 WEB 注文

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U4 で扱うデータを決めます。もとにしたのは、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR2.11 と FR2.12、[U1 のデータの設計](../../u1-walking-skeleton/functional-design/entities.md)と、[質問の回答](functional-design-questions.md)です。値の決まりの詳しい動きは [rules.md](rules.md) にあります。

U4 は、保存する表と項目を足しません。受注（Order）と必要な花材（RequiredMaterial）は、U1 の形のままです。U4 で決めるのは、注文の入力が受け付けられる値と、確定を断ったときに画面へ渡す、前と今の違いです。どちらも保存しません。

使う技術には依りません。下の一覧が正本です。

## Entities

```yaml
entities:
  - name: OrderInput
    term: 注文の入力
    owned_by: Ordering
    stored: false
    description: >
      得意先が C2 で入れた値。確認に進むとき（checkOrder）と、確定するとき（placeOrder）に、毎回受け取って確かめる。
      CT4 の OrderInput と同じ形。U8 の電話注文も、同じ形と同じ決まりを使う。個人情報を含むので、文字にしても中身を出さない
    attributes:
      - {name: bouquetId, type: Id, required: true, references: Bouquet}
      - {name: deliveryDate, type: 日付, required: true, constraints: 注文日の 3 日後から 30 日後まで（U1 の決まり 3.2）}
      - {name: recipient.name, type: 文字, required: true, max: 50, personal: true, constraints: 1 行。見た目の 1 文字を 1 と数える}
      - {name: recipient.address, type: 文字, required: true, max: 200, personal: true, constraints: 複数行。改行は 1 文字と数える}
      - {name: recipient.phone, type: 文字, required: true, personal: true, constraints: 半角の数字とハイフンだけ。数字は 10 個か 11 個。入力されたとおり保存する}
      - {name: message, type: 文字, required: false, max: 200, personal: true, constraints: 複数行。空白だけなら「なし」}
      - {name: customer.name, type: 文字, required: true, max: 50, personal: true, constraints: 1 行}
      - {name: customer.phone, type: 文字, required: true, personal: true, constraints: recipient.phone と同じ}
      - {name: customer.email, type: 文字, required: false, max: 254, personal: true, constraints: 入力があるときだけ。@ を 1 つ、その前後に 1 文字以上、空白を含まない}
    constraints:
      - どの欄も、前後の空白を除いてから確かめ、除いた値を使う
      - 制御の文字は、住所とお届けメッセージの改行のほかは受け付けない
      - 1 つの欄には、誤りを 1 つだけ返す。見つかった欄の誤りは、すべて返す

  - name: QuoteChange
    term: 確定のときの内容の違い
    owned_by: StorefrontUI
    stored: false
    description: >
      確定を quoteChanged で断ったときに、C3 に示す前と今の違い。CT4 の quoteChanged の before と current から作る。
      ふだんは構成を示さず、この違いを示すときだけ示す（CT4）
    attributes:
      - {name: before, type: Quote, required: true, note: 確認の画面で示し、確定のときに画面が渡したもの}
      - {name: current, type: Quote, required: true, note: 今の内容。このまま次の確定に渡す}
      - {name: priceChanged, type: はい・いいえ, required: true, note: before.price と current.price が違う}
      - {name: recipeChanged, type: はい・いいえ, required: true, note: 花材と本数の組が違う。行の順番と名前だけの違いは数えない}
    constraints:
      - priceChanged か recipeChanged の少なくとも 1 つが「はい」（CT4 の quoteChanged の条件）

  - name: FieldRule
    term: 入力の決まり
    owned_by: Ordering
    stored: false
    description: >
      CT4 の getInputRules（U4 で足す）が返す、欄ごとの決まり。StorefrontUI が C2 の欄の属性に書き出し、画面での確かめに使う（BR28.1、Q9）。
      決まりの正本は Ordering の確かめで、この形はその写し
    attributes:
      - {name: field, type: 欄の名前, required: true, note: CT4 の欄の名前。BR23.5 の欄の順に並べる}
      - {name: required, type: はい・いいえ, required: true, note: message と customer.email は「いいえ」}
      - {name: maxLength, type: 整数, required: false, note: 見た目の文字数の上限。名前 50、住所とメッセージ 200、メールアドレス 254、電話番号 20。届け日にはない}
      - {name: maxCodePoints, type: 整数, required: false, note: 符号の数の上限。maxLength の 4 倍。電話番号は文字が半角だけなので 20}
      - {name: format, type: none・phone・email, required: true, note: 値の名前。正規表現は渡さない}
      - {name: multiline, type: はい・いいえ, required: true, note: recipient.address と message だけ「はい」}
      - {name: digits, type: 整数の一覧, required: false, note: phone だけ。10 と 11}
    constraints:
      - 画面は FieldRule を確かめに使うだけで、受け取る側の確かめを省かない

  - name: Order
    term: 受注
    owned_by: Ordering
    stored: true
    description: U1 の形のまま。U4 では項目を足さない。U4 の決まりを通った値だけが入る
    attributes: []
    constraints:
      - U1 の entities.md の Order が正本
```

## まとめ

| データ | 保存するか | U4 で決めたこと |
| :--- | :--- | :--- |
| 注文の入力（OrderInput） | しない | 欄ごとの上限、電話番号とメールアドレスの形、改行と制御の文字、誤りの返し方 |
| 確定のときの内容の違い（QuoteChange） | しない | 価格と構成の前と今を示すための形 |
| 入力の決まり（FieldRule） | しない | 画面での確かめに渡す、欄ごとの必須、上限、形の名前、改行を受け付けるか |
| 受注（Order） | する | 変えない。U1 のまま |

### 部品の一覧との違い

ありません。OrderInput、Quote、FieldRule は CT4 にあり、QuoteChange は画面の側で作る見せ方の形です。電話番号は、入力されたとおりハイフンを含めて保存します（Q2）。受注を探す操作（U5）は、電話番号で探さないので、形をそろえる必要がありません。
