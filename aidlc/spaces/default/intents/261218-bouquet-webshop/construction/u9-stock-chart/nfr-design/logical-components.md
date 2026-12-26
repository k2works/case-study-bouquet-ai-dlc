# まとまりと境目 - U9 在庫推移のグラフ

U1 のまとまり（パッケージ）を使います。新しいまとまりは、足しません。新しい外部ライブラリも、新しい設定の項目も、表の変更（V8）もありません。

## まとまりごとに足すもの

| まとまり | 足すもの |
| :--- | :--- |
| staffconsole（画面） | グラフ用の部品（`ChartScale`：縦の幅と目盛り、`StockChart`：棒と目盛りと数値と日付の座標の一覧、`ChartSummary`：代わりの文章）。`ProjectionController` が、画面を描く前にグラフ用の値を作り、モデルに足す。テンプレート `projection.html` に、表の下のグラフの部分を足す。`app.css` にグラフの枠と色のクラスを足す |
| projection | 変えない。U6 の結果（`ProjectionView`）を読むだけ |
| catalog、inventory、ordering、accounts | 変えない |
| shared | 変えない |

## 受け持ちと依存の向き

| 受け持ち | すること |
| :--- | :--- |
| ChartScale、ChartSummary、StockChart（staffconsole） | 日付と `balance` の 14 個から、縦の幅、座標、説明の文章を求める。入力だけで結果が決まる。Spring、データベース、時計、ほかのまとまりを import しない（`java.*` と、渡される値の型だけ） |
| ProjectionController（staffconsole） | U6 の入口を呼び、結果を受け取り、グラフ用の値を作る。作るのに失敗したら、グラフ用の値だけをモデルに入れず、表は出す。失敗は、想定外のエラーの記録に残す（NFR8.71） |
| テンプレート | 値を出すだけ。計算しない。`th:each` で回して要素を出す |
| 境目の検査 | staffconsole のグラフの部品は、`projection.internal` に依存しない。`ChartScale`、`StockChart`、`ChartSummary` は、`projection.screen` の `ProjectionView` と `java.*` だけを使う |

## 失敗のときの動き（NFR8.71）

| 場面 | 動き |
| :--- | :--- |
| U6 の読み取りの失敗 | U6 のとおり。途中までの表を出さず、失敗の文章を出す（NFR8.56）。グラフは描かない |
| グラフ用の値を作るときの想定外のエラー | グラフだけを出さず、表は出す。U6 の想定外のエラーの記録（NFR10.24）のとおりに残す（日時、操作の名前、起きた場所、問い合わせ番号。値は出さない） |
| 14 日分より少ない、すべて 0、すべてマイナス | 崩れずに描く。数値と棒が重ならない |

## 実装の細部

| 決め | 内容 |
| :--- | :--- |
| 属性の出し方 | 位置と大きさは `th:attr="x=${bar.x},y=${bar.y},width=${bar.width},height=${bar.height}"` の形で出す。`class` は `th:class` |
| 失敗の扱いの置き場 | `ProjectionController.open` の `showOr` の中で、状態が `NORMAL` のときだけグラフ用の値を作る。try-catch で受け、想定外のエラーを `EventLog.fault`（操作の名前は S-07 の既存の名前）で記録して、モデルの `chart` を入れない。テンプレートは `th:if="${chart != null}"` で出し分ける |
| 属性の一覧 | `security-design.md` の一覧を正とする。要件の NFR5.50 の「程度」は、この一覧で具体にする。`aria-hidden="true"` は、棒の数値と目盛りと日付の `text` に付け（画像の説明があるため、二重に読ませない）、`title` は使わない（NFR5.50 の許す要素から外す） |
| 部品の検査 | 「グラフの部品が Spring、データベース、ほかのまとまりを import しない」は、単体テストで、クラスのソースが `java.*` と `projection.screen` の型だけを使うことを確かめる（新しい検査のライブラリは足さない）。`projection.internal` への依存は、Spring Modulith の既存の境目の検査が止める |
| 計算だけの時間（NFR1.45） | `measureSpeed` が、グラフ用の値を作る時間と、テンプレートが SVG を書き出す時間を、S-07 全体とは別の行で報告する |
| 対応の一覧 | NFR8.71、NFR11.25、NFR11.26 は、この文書の「失敗のときの動き」と「確かめと計測」で受ける（`traceability.json` に足した） |

## 確かめと計測（NFR11.25、NFR11.26）

| 決め | 内容 |
| :--- | :--- |
| 試験の印 | U9 のテストに `@Tag("u9")` を付け、`-Punit=u9` で動かせる。U6 の S-07 のテストは変えず、グラフを足した状態で通る |
| 行カバレッジ | 全体 80% 以上を U1 のとおり守る。グラフの計算の部分は、90% を目標にする（届かなくてもマージは止めない） |
| 値の確かめ | 表の「在庫予定数」14 個の文字と、棒の数値 14 個の文字を取り出して比べる（マイナスは U+2212）。棒の位置と高さは、値と縦の幅から計算した期待値と比べる |
| 速さの測定 | `measureSpeed` に、グラフの計算だけの時間の行を足す（NFR1.45） |
| 保守 | 循環的複雑度 10 以下。縦の幅の決め方は 1 つの小さな関数に分ける |

## Sources

- `nfr-design-questions.md`（Q1、Q2）、`nfr-requirements/` のすべての文書
- `functional-design/functional-spec.md`、`functional-design/frontend-components.md`
- `construction/u6-stock-projection/nfr-design/logical-components.md`
