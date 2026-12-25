# 見通しの設計：U5 受注の確認

[見通しの要件](../nfr-requirements/observability-requirements.md)（observability-requirements）をどう満たすかを決めます。

- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の OD1 から OD4](../../u1-walking-skeleton/nfr-design/observability-design.md) から [U4 の OD8 から OD11](../../u4-web-order/nfr-design/observability-design.md) までは、そのまま続きます。番号はその続きです。

## OD12 故障の文と番号（NFR11.22）

`OrdersController` が、Ordering の実行時の例外を受け止めます（Q6）。作り方は、今の `SaveProblems.fault` と同じです。

| 故障 | 記録 | 答え |
| :--- | :--- | :--- |
| 一覧（`listOrders`） | `OperationLog.fault("listOrders", 例外)` | 500。S2 の見出し、「受注を読み込めませんでした。もう一度お試しください」、番号（`OperationLog.currentId()`）。入れ替える部分、範囲の切り替え、選択欄は入れない。`getOrder` は呼ばない |
| 内容（`getOrder`。受注の読み取りか、花材の名前の読み取り） | `OperationLog.fault("getOrder", 例外)` | 500。一覧はそのまま示し、内容の場所に「受注の内容を読み込めませんでした。もう一度お試しください」と番号 |

- 記録の行は、U1 の故障の形（日時、操作の名前、原因、番号）のままです。原因は `FaultTrail` が例外の種類と起きた場所から書き、例外の文は入れません（U1 の OD2）。SQL に渡した値も入りません
- 受注番号と絞り込みの値は、`fault` の引数に渡しません（SD33）
- 一覧の故障の答えには入れ替える部分がないので、`app.js` は `main` をまるごと入れ替え、見出しに操作の場所を移します（今の動きのまま）

## OD13 残さないもの（NFR11.23）

- `listOrders` と `getOrder` が成り立ったときは、`OperationLog` を呼びません
- 見つからないとき（404）と、アドレスの読めない値は、SD29、SD30 で決まりの値に直すだけで、記録を呼びません
- 確かめ方：開く、範囲を変える、絞り込む、ページを移る、内容を開く、見つからない受注番号、読めない値、のあとに、記録の行が増えていないことを、試験の記録の取り込み（U1 の試験と同じ）で確かめます

監視、通知、SLI と SLO は、U1 と同じ理由で置きません。
