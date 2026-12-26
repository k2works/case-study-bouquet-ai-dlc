# 質問 - U9 在庫推移のグラフ：NFR 設計

機能設計（BR39.1〜BR39.7、縦の幅の決まり）と NFR 要件（NFR1.44〜NFR1.46、NFR2.29〜NFR2.32、NFR3.9、NFR5.49〜NFR5.50、NFR8.71、NFR11.25〜NFR11.26）で決まっていることは、聞き直しません。ここでは、決まっていない 2 点だけを聞きます。答えは、推奨の答えを選んであります（このやり方の指示を、オーナーからいただいています）。

## Q1. [オーナー] グラフの計算の置き場

縦の幅、棒の位置、代わりの文章を求める普通の Java のクラスを、どこに置くかです。S-07 の画面の部品（`staffconsole`）は、U6 の結果（`projection.screen` の `ProjectionView`）を受け取ります。

A. `staffconsole`（画面）の中に置く。U6 の `projection` には手を入れない。グラフは表示のためだけのもので、US4.8 を外すときは画面の部品だけを外せる（機能設計の「外せる」）。画面の部品は `projection.screen` だけに依存する、今の境目のまま
B. `projection.screen` に、グラフ用の結果の型を足し、そこで求めて画面に渡す。値の置き場が 1 か所になるが、U6 の入口を直すことになり、US4.8 を外すときに U6 も直す必要が出る

X. Other (please specify)

[Answer]: A

## Q2. [オーナー] SVG の作り方

A. 画面の部品が、棒、目盛り、数値、日付の位置を決めた一覧（座標を持つ値）を作り、テンプレートが `th:each` でその一覧から `rect`、`line`、`text` を出す。数値と文字は Thymeleaf がエスケープするので、文字を組み立てる処理が要らず、許した要素以外が混ざらない（NFR5.49、NFR5.50）。座標は単体テストで確かめられる
B. 画面の部品が、SVG の文字列を Java で組み立て、テンプレートがそのまま出す。テンプレートは短くなるが、エスケープを自分で保証する必要があり、文字列を作る処理のテストが増える

X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 計算の置き場：`staffconsole` の中。U6 の `projection` は変えない
- Q2 SVG の作り方：座標を持つ値の一覧を作り、テンプレートの `th:each` で `rect`、`line`、`text` を出す

次のとおり、NFR 設計を書きます。

- 速さ：グラフは 14 個の値から、1 回の呼び出しの中で、読み取りなしで描く（O(14)）。S-07 の読み取りの回数は変えない（NFR1.44〜NFR1.46）。グラフの計算の時間は、計算だけの時間として `measureSpeed` が別に出す（NFR1.45）
- 使いやすさ：枠は、グラフの幅（14 本が重ならない幅）を持ち、`overflow-x: auto` で枠の中だけがスクロールし、枠にキーボードの位置と名前を付ける。色は `app.css` のクラスで決め、`style` 属性を使わない（NFR2.30、NFR3.9、NFR5.50）
- 安全：SVG の要素と属性は、許した一覧（`svg`、`g`、`rect`、`line`、`text`、`title`）に限る。文字は値から作った数字、日付、固定の文言だけ（NFR5.49、NFR5.50）
- 動きの信頼性：グラフの部品は、画面を描く前に作る。失敗したら、グラフの部品だけを渡さず、表は出し、想定外のエラーの記録に残す（NFR8.71）
- 保守：計算のクラスは、Spring、データベース、ほかのまとまりを import しない。境目の検査に、`staffconsole` のグラフの部品が `projection.internal` に依存しないことを足す（NFR11.25）。U9 のテストに `@Tag("u9")` を付ける
- 表は足さず、ライブラリも足さない

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
