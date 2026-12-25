# 見通しの設計：U9 キャンセル

[見通しの要件](../nfr-requirements/observability-requirements.md)（NFR11.32 から NFR11.34）を、どう満たすかを決めます。質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U8 の OD17 から OD19](../../u8-phone-order/nfr-design/observability-design.md) の続きです。U1、U4、U8 の記録の設計は、そのまま続きます。

## OD20 取り消しの行（NFR11.32、NFR8.17、Q7）

- `OperationLog` に、取り消しの行の方法を足します。行を書くのは、取り消しの受け取る部品（StaffUI）だけで、Ordering は書きません（BR47.1）

| 方法（仮の名前） | 結果 | 行 |
| :--- | :--- | :--- |
| `doneForCancel(operation, orderNumber)` | cancelled | `op=cancelOrder kind=done order=A-0012` |
| `refusedForOrder(operation, reason, orderNumber)` | alreadyCancelled、tooLate、notFound | `op=cancelOrder kind=refused reason=alreadyCancelled order=A-0012`（tooLate、notFound も同じ形） |
| 同上 | 受注番号がないか読めない（要件の Q15） | `op=cancelOrder kind=refused reason=notFound order=unreadable` |
| `slowForCancel(operation, elapsed, result, orderNumber)` | 10 秒以上かかった（OD22） | `op=cancelOrder kind=slow elapsedMillis=10000 result=cancelled order=A-0012` |
| 今の `fault(operation, fault)` | 故障 | `op=cancelOrder kind=fault` と故障の跡（今の形） |

- 理由と結果の文字は、方法が受け取る決まった値（仮に `OperationLog.CancelResult`。cancelled、alreadyCancelled、tooLate、notFound、fault）から書きます。呼ぶ側が文字を渡すことはありません
- 受注番号は、`LogValues.orderNumber` を通して書きます。「A-」と 4 桁から 9 桁の数字でなければ `unreadable` です。StaffUI は、`OrderNumbers.isWellFormed` で確かめた値か `unreadable` を渡します（SD54）
- 確かめの POST が読めたときと、2 つのアドレスの GET では、行を書きません。確かめの POST が読めなかったときは、今の S2 と同じ `op=listOrders kind=fault` か `op=getOrder kind=fault` を残します
- 試験は、`OperationLog` の試験（今の `PlacementLogTest` と同じ形の、取り消しの行の試験）で、方法ごとに行の文字を確かめることと、画面からの操作で 4 つの結果と受注番号を読めないときを起こし、記録のファイルの行がそれぞれ 1 つ増え、確かめの POST と GET では増えないことを確かめることです

## OD21 故障の番号（NFR11.33、Q11）

- 取り消しの故障、確かめの POST の故障、移った先の S2 の故障は、U1 の故障の示し方（番号を画面と記録の両方に出す）のままです。新しい番号の作り方は足しません
- 取り消しの故障のあとに読み直した S2 も故障したときは、`cancelOrder`、`listOrders`、`getOrder` の故障の行が同じ番号で並びます（1 回の要求で番号は 1 つ。RD67）
- 移った先の S2 が読めないときの故障の行は、U5 の `listOrders` か `getOrder` の行のままで、取り消しの知らせの値は記録に書きません
- 試験は、故障の 5 つの場合（RD69）をそれぞれ起こし、画面の番号と記録の行の番号が同じであることを確かめます

## OD22 時間がかかった行（NFR11.34、要件の Q16）

- 取り消しの受け取る部品は、「はい、取り消す」の POST を受け取ったときと答えを返す前に、今の `MonotonicClock` の単調な時刻を読み、差が 10 秒以上のときだけ `slowForCancel` を書きます。10 秒は、今の確定（`OrderPlacementController` と `PhoneOrderController`）の `SLOW` と同じ値です
- 結果は、cancelled、alreadyCancelled、tooLate、notFound（受注番号を読めないときを含む）、fault のどれかです。故障のときも、故障の行に加えて `result=fault` で書きます（今の確定と同じ）
- 時間を測るのは取り消しの POST の中だけで、移った先の S2 の読み込みは入りません。故障のときの S2 の読み直しは同じ要求の中なので入ります
- 確かめの POST には、時間の行を書きません（要件に目標がないため）
- 試験は、単調な時刻を差し替えた試験で、10 秒ちょうどと 9.999 秒の場合を起こし、10 秒のときだけ行が 1 つ増えること、`CANCEL_BROKEN` を立てて 10 秒ちょうどの場合を起こし、故障の行と `kind=slow … result=fault` の行が 1 つずつ増えることを確かめることです

## 記録しないもの

届け先と注文者の名前、住所、電話番号、メールアドレス、お届けメッセージ、花束の名前、取り消したスタッフの名前、確かめの POST で読めたこと、知らせを示したこと、知らせの値をアドレスから除いたこと。監視、通知、SLI と SLO は U1 と同じ理由で置きません。取り消した受注の数は、記録のファイルの `op=cancelOrder kind=done` の行で数えられます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の設計 |
