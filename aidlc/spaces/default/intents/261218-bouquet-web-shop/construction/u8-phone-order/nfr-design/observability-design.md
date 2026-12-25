# 見通しの設計：U8 電話注文

[見通しの要件](../nfr-requirements/observability-requirements.md)（NFR11.28 から NFR11.31）を、どう満たすかを決めます。質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U7 の OD14 から OD16](../../u7-staff-access/nfr-design/observability-design.md) の続きです。U1 と U4 の記録の設計は、そのまま続きます。

## OD17 確定の行の経路（NFR11.28、NFR11.29、Q8）

- `OperationLog` の確定の行を書く方法に、経路（`OrderChannel` の値の文字）を受け取る引数を足し、行の最後に ` channel=web` か ` channel=phone` を書きます

| 方法 | 今の行 | U8 の行（電話のとき） |
| :--- | :--- | :--- |
| `doneForOrder` | `op=placeOrder kind=done order=A-0014` | `op=placeOrder kind=done order=A-0014 channel=phone` |
| `doneForOrder`（送り直し） | `... order=A-0014 resent=true differs=true` | `... resent=true differs=true channel=phone` |
| `refusedForBouquet`（quoteChanged、notOrderable、deliveryDateOutOfRange の 3 つ。入力の誤りは今のとおり行を残さない） | `op=placeOrder kind=refused reason=quoteChanged bouquet=...` | 最後に ` channel=phone` |
| `slowForOrder`、`slow` | `op=placeOrder kind=slow elapsedMillis=... result=...` | 最後に ` channel=phone` |
| `malformed` | `op=placeOrder kind=malformed fields=submissionKey` | 最後に ` channel=phone` |
| `fault`（保存できなかった。押さえの待ちすぎを含む） | `op=placeOrder kind=fault ...` | 最後に ` channel=phone` |

- 受け付けには混み合って断る道がないので、`busy` の行はありません（Q12）。`busy` の方法は、今の花材と花束と写真の保存のまま、経路を受け取りません
- StorefrontUI の確定は `web`、StaffUI の受け付けは `phone` を渡します。確認（`checkOrder`）と戻る操作の行は、経路を渡さず、今の形のままです
- 今の記録の試験のうち、確定の行の形をそのまま比べているものは、Code Generation の計画で名前を挙げて書き直します

## OD18 花材の番号の確かめ（NFR11.31）

- `LogValues` に `materialId` を足します。花束の番号と同じく、UUID の正規の形のときだけそのまま返し、ほかは `unreadable` を返します
- `done`、`received`、`conflict` の花材の番号は、この方法を通して書きます
- 試験は、`OperationLog` の試験で、3 つの方法に決まった形の番号と形の違う値（空、長い値、記号、改行）を直接渡し、行の文字を確かめます

## OD19 故障の番号（NFR11.30）

- S7 と、受け付けたあとの S2 の故障は、U1 の故障の示し方（番号を画面と記録の両方に出す）のままです。新しい番号の作り方は足しません
- 受け付けたあとに一覧か内容を読めないときは、U5 の故障の行（`op=listOrders` か `op=getOrder`）と番号のままで、受け付けの知らせの値は記録に書きません

## 記録しないもの

S7 の欄の値、誤りの文、submissionKey の値、受けたスタッフの名前、知らせを示したことと、知らせの値をアドレスから除いたこと。監視、通知、SLI と SLO は U1 と同じ理由で置きません。電話の受注の数は、記録のファイルの `channel=phone` の行で数えられます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | OD17 から `busy` の行を除き、断りを 3 つ、故障の行を `fault` と書いた | 見直し（review-01）の R-01（Major）。Q12 |
