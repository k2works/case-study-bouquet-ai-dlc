# 安全の設計：U4 WEB 注文

[安全の要件](../nfr-requirements/security-requirements.md)（security-requirements）をどう満たすかを決めます。

- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、決まりは [rules.md](../functional-design/rules.md) にあります。
- 受け渡しは[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4 にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の SD1 から SD7](../../u1-walking-skeleton/nfr-design/security-design.md) から [U3 の SD16 から SD22](../../u3-catalog/nfr-design/security-design.md) までは、そのまま続きます。番号はその続きです。

## SD23 入力の値の決まりを 1 か所に置く（NFR7.19、NFR7.21）

- 決まりの正本は、`ordering` の `domain` の注文の入力の決まり（仮に `OrderInputRules`）です（Q3）。必須、上限の文字数と符号の数、形の名前、改行を受け付けるか、電話番号の数字の数と長さを、欄ごとに持ちます。`getInputRules` は、これをそのまま返します
- 確かめの手順は、欄の形ごとに分けます。文字の欄（名前、住所、メッセージ）、電話番号、メールアドレスの 3 つです。どれも、required、tooLong、badFormat の順に確かめ、最初の 1 つだけを返します（BR23.5）
- 文字の整え方は、`OrderText` を直します。前後から除く文字は、Unicode の White_Space の性質を名指しして決めます（`\p{IsWhite_Space}`、BR23.6）。改行は、そのあとで CRLF と CR だけの改行を LF にそろえます（U1 のまま。Q4）。`shared` の `InputText` は変えません
- checkOrder と placeOrder は、同じ確かめを呼びます。placeOrder では、送り直しを見分けたあとに確かめ直し（BR24.1）、それから届け日、花束、価格と構成を確かめます（U1 の順）。そのため、C3 の見えない欄の値を書き換えて送っても、決まりに合わない受注はできません
- 答えの種類は、FieldError に `BAD_FORMAT` を足して表します。今ある種類は変えません
- 送り直しを見分けたときは、`placed` の任意の項目 `resent` を「はい」にして返します（Q7。CT4 への追加）。入力の確かめ直しより先に返すのは、今のとおりです

```text
// 1 つの欄の確かめ（考え方だけ）
check(field, raw):
  value = normalizeNewlines(stripWhiteSpace(raw))
  if value is empty:            return required if rule.required else none
  if graphemes(value) > rule.maxLength
     or codePoints(value) > rule.maxCodePoints: return tooLong
  if hasControl(value, rule.multiline) or not formatOk(rule.format, value): return badFormat
  return none
```

電話番号は、FieldRule の maxLength（20）を、tooLong ではなく badFormat の確かめに使います（BR23.2）。

## SD24 画面と受け取る側を、1 つの例の表で比べる（NFR7.20、NFR12.13）

**表の置き場所と形**（Q1）：`apps/bouquet/src/test/resources/ordering/order-input-examples.json` に 1 つだけ置きます。

```json
{
  "base": { "deliveryDate": "<今日の 3 日後>", "recipient.name": "見本 花子", "...": "..." },
  "rows": [
    { "id": "name-51", "scope": "both", "note": "名前の上限を 1 文字超える",
      "input": { "recipient.name": "<あ を 51 個>" },
      "expected": [{ "field": "recipient.name", "kind": "tooLong" }],
      "messages": { "recipient.name": "届け先のお名前は 50 文字までです" } }
  ]
}
```

- `input` は、`base` から変える欄だけを書きます。長い値と、文字を重ねた値は、短い書き方（たとえば `<あ を 51 個>`）で書き、試験の側で組み立てます。書き方は Code Generation で決めます
- 目に見えない文字と制御の文字は、`\u00a0` のように書きます
- 届け日は、試験を動かす日の日付から決まる値（今日の何日後）で書きます

**3 つの比べ方**（NFR Requirements の Q8）

| 比べ方 | 動かし方 | 比べるもの |
| :--- | :--- | :--- |
| (1) Ordering の試験 | すべての行で、Ordering の `checkOrder` と `placeOrder` を呼ぶ | 欄と誤りの種類の並び |
| (2) StorefrontUI を通す試験 | すべての行を、画面を通さずに `/order/confirm` に送る | 欄と誤りの種類と文。答えの画面の誤りの文の要素の `data-error-kind` と文を読む |
| (3) 画面の試験 | `both` の行だけを、Chrome と Edge で、本当の C2 に入れる（Q2） | 欄と誤りの種類と文。同じ要素から読む |

- 誤りの文の要素（`storefrontui/parts` の `fieldError`）に、受け取る側も画面も、種類の名前（`data-error-kind`）を付けます。JavaScript がなくても、受け取る側が付けた種類で比べられます
- 画面の試験では、欄に Playwright の `fill` で値を入れ、「内容を確認する」を押します。誤りがある行では、`/order/confirm` への送信が 0 回であることを、`route` で数えて確かめます。誤りのない行では、送信が 1 回起き、C3 に進みます。欄を離れたときの確かめ直しも、誤りを示した欄を直して Tab で離れる操作で、行ごとに確かめます
- **範囲の外の届け日の行**（Q9）：表の `expected` は checkOrder の答えです。(1) の placeOrder の期待は、試験の側で次の手順で作ります。`expected` から deliveryDate の outOfRange を除いた残りがあれば、invalidInput とその残り。残りがなく outOfRange があれば、答えの `deliveryDateOutOfRange`。どちらもなければ `placed`。placeOrder の invalidInput は outOfRange を含まず、入力の値を届け日より先に確かめるためです（CT4、RD32）。placeOrder は、行ごとに新しい submissionKey で呼びます
- (a) FieldRule が許す組の確かめは、試験の中で `getInputRules` の答えから「欄ごとに出てよい種類」の一覧を作り（deliveryDate の outOfRange は、範囲が `getDeliveryRange` で決まり FieldRule にはないので、一覧に足す）、(1) から (3) で出た組がその中にあることと、一覧の組がどれも表の `expected` に 1 回以上出ることを確かめます
- (b) 誤りにならない行は、`expected` を空にした行です。欄ごとに、上限ちょうど、10 個と 11 個の数字、20 文字の電話番号、改行を含む住所とメッセージ、幅のない文字と絵文字の合わせ字を含む名前を入れます
- 表の行が足りないこと（欄ごとに 1 行、許される組ごとに 1 行、`serverOnly` の理由の表の入力ごとに 1 行）も、試験が確かめます

## SD25 戻る操作のアドレス（NFR7.22、NFR7.23）

| アドレス | 方法 | 入り口 | 返すもの |
| :--- | :--- | :--- | :--- |
| `/order/edit` | POST | ログインなし（得意先用）。操作の確かめの値が要る | 入力を欄に戻した C2。作れなかったときは C3 |
| `/order/edit` | GET | ログインなし | C1 へ移す（303）。`/order/confirm` と `/order/place` の GET と同じ |

- アドレスは `StorefrontAddresses` の定数に置き、`StorefrontAddresses.ALL` に足します。ログインなしで開けるアドレスの一覧（`PublicAddresses`）は、これを読むだけです
- フォームは Thymeleaf の `th:action` で書き、操作の確かめの値（CSRF）を自動で入れます。値がない、古い、ほかの値なら、Spring Security が断ります（U1 の SD3）。何も起きず、C2 も開きません
- 戻る操作は保存先に書きません。見えない欄の値は、C2 の欄の値（`value` 属性と `textarea` の中身）に、Thymeleaf の文字としての書き出し（`th:value`、`th:text`）でだけ入れます。確かめは、次の「内容を確認する」の checkOrder に任せます
- 押したボタンの値（`purpose`）は、`edit` と `chooseDeliveryDate` のほかは `edit` として扱い、画面の操作の場所だけに使います（BR25.1）。答えにそのまま書き出しません
- submissionKey は、U1 の `SubmissionKeyCheck` で形を確かめてから、見えない欄に戻します

## SD26 文字と属性の書き出し（NFR7.24）

- 入力された文字は、どの画面でも Thymeleaf の `th:text`、`th:value` でだけ書き出します（U1 の SD のまま）。`th:utext` は使いません
- `data-rule-*` と `data-message-*` の属性に入れるのは、FieldRule の値と、StorefrontUI の文の表の文だけです。入力の値と誤りの文に、入力の値を入れません
- 全画面用の動きのファイルは、文を `textContent` でだけ入れます。`innerHTML` は使いません。属性の値は、数と名前として読み、命令として動かしません
- quoteChanged の前と今の花束と花材の名前も、`th:text` で示します

## SD27 送れる量（NFR7.25）

- `/order/edit` は、`RequestSizeFilter` の今の上限（100 KB）にそのまま当たります。アドレスごとの上限の表（U3 の SD17）には足しません
- すべての欄を上限ちょうど（8 つの欄で符号の数 3,056）にして送っても、1 つの符号が UTF-8 で 4 バイトになり、送るときの形で 3 倍に増えるとしても 37 KB ほど（見えない欄の花束の内容を足しても 50 KB に届かない）なので、100 KB に収まります
- 長すぎる値は、確かめの中で tooLong（電話番号は badFormat）にし、故障にしません

## SD28 個人情報（NFR8.7、NFR8.8、NFR8.9）

- 戻る操作と確定の断りも POST の本文で入力を渡し、アドレスに載せません
- 記録に入れる値は、機能の設計の BR28.3 のとおりです（OD8 から OD11）。`OperationLog` に足す書き方は、欄の値を受け取る引数を持ちません。種類、番号、時間、印だけを受け取ります
- 受け取る値のうち、花束の番号だけは、見えない欄で届いた、書き換えられる文字です。そのため、引数を絞るだけでは足りません。書き方の中で決まった形（UUID の正規の形）に合うかを確かめ、合わなければ `unreadable` を書き、届いた文字を記録に入れません（OD9、Q8）。受注番号は Ordering が作った値、かかった時間と印は数と真偽なので、届いた文字は入りません
- `EntryFilter` の `no-store` は、`/order/edit` の答えと断りの C3 にも当たります。試験で、答えの頭を確かめます
- 画面での確かめは、ブラウザーの中だけで終わり、送信を起こしません（SD24 の試験で、送信の回数を数えます）
- 確定の断りの答えは、その注文の見えない欄の入力と、その花束の今の内容だけから作ります。同じ submissionKey の受注を返すときも、U1 のとおり、受注番号、花束の名前、届け日だけを返します

## 危険と守りの対応

| 危険 | 守り | 設計 |
| :--- | :--- | :--- |
| 画面の確かめを外して、決まりに合わない受注を作らせる | 受け取る側でいつも確かめ直す | SD23 |
| 画面と受け取る側の決まりがずれる | 1 つの例の表と 3 つの比べ方 | SD24 |
| 見えない欄を書き換えて、古い価格で受注させる | 確定のときに今の内容で確かめ直す | SD23 |
| 戻る操作を、別のサイトから送らせる | 操作の確かめの値 | SD25 |
| 入力の中の HTML やスクリプトを動かす | 文字としての書き出し、`textContent` | SD26 |
| とても長い値で重くする | 送れる量と、符号の数の上限 | SD27、SD23 |
| 新しい操作や記録から個人情報が漏れる | 本文で渡す、記録の書き方を絞る、控えに残させない | SD28 |
| 書き換えた花束の番号で、個人情報や偽の行を記録に入れる | 決まった形に合う番号だけを書き、ほかは `unreadable` | SD28、OD9 |
