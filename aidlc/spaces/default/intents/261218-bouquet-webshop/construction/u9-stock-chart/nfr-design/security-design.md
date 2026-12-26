# 安全の作り方 - U9 在庫推移のグラフ

U1 から U8 の、認証、許可、個人情報の扱い、内容の安全の方針（CSP）は、そのまま使います。ここでは U9 で足すものだけを書きます。許可の表は変えません（U6 の S-07 の行のまま）。

## 守るもの

U9 は、データも個人情報もログも持ちません。グラフの内容は、U6 の結果から開くたびに描き、保存しません。

## グラフの文字と要素（NFR5.49、NFR5.50）

| 決め | 内容 |
| :--- | :--- |
| 文字の出どころ | 日付（`LocalDate`）、整数、固定の文言だけ。利用者の入力、単品の名前、得意先の情報は、グラフの文字に使わない。単品の名前は、表の上の見出しにすでにあるので、グラフの説明には入れない |
| エスケープ | テンプレートの `th:text` と `th:attr` で出す。Thymeleaf のエスケープに任せ、文字列を Java で組み立てて `th:utext` で出すことはしない |
| 許す要素 | `svg`、`g`、`rect`、`line`、`text`（`title` は使わない。説明は `aria-label` に入れる） |
| 許す属性 | 位置と大きさ（`x`、`y`、`x1`、`y1`、`x2`、`y2`、`width`、`height`、`viewBox`、`text-anchor`）、`class`、`role`、`aria-label`、`aria-hidden`、`focusable` |
| 使わない | `style` 属性と `<style>`（現在の CSP は `style-src` を持たず、止まる）、`script`、イベント属性、`href`、`xlink:href`、`image`、`use`、`foreignObject`、外部のフォントと画像 |
| CSP | 変えない。`style-src` を足すこともしない |

## 確かめ

- 単体テスト：グラフ用の値のすべての文字が、数字、日付、固定の文言だけであること。
- 画面からの自動テスト：S-07 の応答の SVG の要素と属性が、上の一覧の中にあること。応答に得意先の氏名、電話番号、注文番号がないこと。
- ブラウザーを使う画面テスト：CSP 違反が 0 件で、棒が見えること（NFR5.50）。

## 許可（BR39.6）

グラフの内容は、U6 の S-07 と同じ入口を通ってから描きます。ログインがない、役割が合わないときは、U6 のとおり断り、グラフは描きません。U9 は、許可の表に行を足しません。

## Sources

- `nfr-requirements/security-requirements.md`、`nfr-design-questions.md`（Q2）
- `functional-design/functional-spec.md`（BR39.1、BR39.6、BR39.7）
- `construction/u6-stock-projection/nfr-design/security-design.md`
