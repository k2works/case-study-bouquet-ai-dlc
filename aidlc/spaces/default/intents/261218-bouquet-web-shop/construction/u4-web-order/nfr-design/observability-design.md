# 見通しの設計：U4 WEB 注文

[見通しの要件](../nfr-requirements/observability-requirements.md)（observability-requirements）をどう満たすかを決めます。

- 記録に入れてよい値は、機能の設計の [rules.md](../functional-design/rules.md) の BR28.3 のとおりです。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の OD1 から OD3](../../u1-walking-skeleton/nfr-design/observability-design.md) から [U3 の OD6 と OD7](../../u3-catalog/nfr-design/observability-design.md) までは、そのまま続きます。番号はその続きです。

## OD8 故障の文と番号（NFR11.18）

| 操作 | 名前（記録の操作の名前） | 画面 | 文 |
| :--- | :--- | :--- | :--- |
| 商品一覧の読み込み | `listBouquets` | C1 | 「花束を読み込めませんでした。もう一度お試しください」と番号と「もう一度読み込む」 |
| 確認 | `checkOrder` | C2 | 「確認に進めませんでした。もう一度お試しください」と番号（U1） |
| 確定 | `placeOrder` | C3 | 「注文は完了していません。注文を送れませんでした。入力した内容は残っています。もう一度お試しください」と番号 |
| 戻る操作 | `editOrder` | C3 | 「入力の画面を開けませんでした。もう一度お試しください」と番号 |

- どれも、今の `OperationLog.fault` で、操作の名前と原因を残し、`currentId` の番号を画面に示します（U1 の NFR11.2）
- 「注文は完了していません」を示すのは、確定の故障だけです

## OD9 確定の断り（NFR11.19）

- `OperationLog` に、確定の断りの書き方を足します。受け取るのは、操作の名前、断りの種類（`quoteChanged`、`notOrderable`、`deliveryDateOutOfRange`）、花束の番号だけです。重さは情報です
- invalidInput と、画面での確かめの誤りは残しません
- 欄の値を受け取る引数は持ちません
- **花束の番号の確かめ**（Q8）：
  - 花束の番号は、C3 の見えない欄で届いた文字なので、書き換えられます（NFR7.21）。deliveryDateOutOfRange と、花束がないときの notOrderable では、ProductCatalog で確かめていません
  - そこで、断りの書き方の中で、花束の番号の決まった形（UUID の正規の形。小文字の 16 進と 4 つのハイフンの 36 文字。アプリは `ProductCatalog.newId` でいつもこの形で作る）に合うかを確かめます
  - 合うときだけ、その値を書きます。合わないとき（空、改行、長い文字、名前、電話番号の形など）は、値の代わりに `bouquet=unreadable` を書きます。入ってきた文字は、一部も書きません
  - 確かめは、文字の並びを決まった形と比べるだけで、保存先を読みません。断る順番（RD32）は変えません
  - 古い試験だけが使う固定の番号（`spring` など）は、この形に合わないので `unreadable` になります。動きは変わらず、記録の印だけが変わります
- 試験では、改行、200 文字の文字、電話番号の形、名前を花束の番号に入れて確定し、記録に `unreadable` の 1 行だけが出て、入れた文字がどの行にもないことを確かめます

```text
INFO  placeOrder refused kind=quoteChanged bouquet=<花束の番号>
INFO  placeOrder refused kind=notOrderable bouquet=unreadable
```

## OD10 確定に時間がかかったとき（NFR11.20）

- StorefrontUI の確定の操作で、`placeOrder` の前とあとの時刻を `System.nanoTime` で測ります（Q5）。故障のときも測ります
- 10 秒以上なら、`OperationLog` に足す書き方で、注意の重さで 1 行残します。受け取るのは、操作の名前、かかった時間（ミリ秒）、結果の種類、受注番号（受注ができたときだけ）です

```text
WARN  placeOrder slow elapsedMillis=10432 result=placed order=<受注番号>
```

- 10 秒は、全画面用の動きのファイルが答えを待つのをやめる時間（U1 の `ANSWER_WAIT_MILLIS`）と同じです。同じ値を 2 か所に書くので、試験で両方が 10 秒であることを確かめます
- 試験では、壊せる受注の保存先で保存を遅らせて確かめます（RD36）

## OD11 受注ができたときと、送り直し（NFR11.21）

- 今の `doneForOrder`（受注番号だけ）に、送り直しの印と、違ったことの印を足します。新しい受注のときは、どちらも付けません
- 送り直しの印は、CT4 の `placed` に足した任意の項目 `resent`（`PlacementResult.Placed` にも足す）から書きます（Q7）。Ordering は、同じ submissionKey の受注を見つけて返したときに `resent` を「はい」にします。違ったことの印は、今の `differsFromAccepted` から書きます
- 同じ内容の送り直しは `resent=true` だけ、直した内容の送り直しは `resent=true differs=true` になります

```text
INFO  placeOrder done order=<受注番号> resent=true differs=true
```

## 記録しないもの

| 記録しないもの | 理由 |
| :--- | :--- |
| 入力の誤り、画面での確かめの誤り | 得意先がふつうに起こすことで、記録を埋めるため（NFR Requirements の Q4） |
| 戻る操作ができたこと | 何も保存しない、ふつうの画面の移動のため |
| submissionKey | 知っていれば受注を開ける値のため（BR28.3） |

監視、通知、SLI と SLO は、U1 と同じ理由（PC の中で使うときだけ起動する）で置きません。
