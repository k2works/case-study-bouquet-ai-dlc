# 速さの設計：U8 電話注文

[速さの要件](../nfr-requirements/performance-requirements.md)（NFR1.25 から NFR1.29）を、どう満たすかを決めます。手順は[機能の設計](../functional-design/functional-spec.md)の W46 から W48、質問の答えは[質問のファイル](nfr-design-questions.md)にあります。

番号は [U7 の PD28 から PD31](../../u7-staff-access/nfr-design/performance-design.md) の続きです。U4 の確定（PD の確かめ直しと押さえる行）と、U5 の S2 の読み方（PD23 から PD26）は、そのまま続きます。基準は変えていません。

## PD32 S7 を開くときの読み方（NFR1.25）

- S7 を開くときに読むのは、「出す」の花束の並び（C1 と同じ 1 つの問い合わせ）と、`getDeliveryRange` だけにします
- `getInputRules` の答えは変わらないので、StaffUI の S7 の画面の部品を作るときに 1 回読み、欄の属性にして持ちます（StorefrontUI の `EntryScreen` と同じ）
- submissionKey は、開くたびに shared の作り方（SD44）で作ります。保存先は読みません
- 花束の写真は S7 に出さないので、読みません

## PD33 確認と戻る操作は U4 と同じ道を通る（NFR1.25、NFR1.27）

- 確認は CT4 の `checkOrder`、戻る操作は花束 1 つの読み込みと `getDeliveryRange` だけで、どちらも U4 の C2 と C3 の道と同じです。読み書きを足しません
- 花束が選ばれていないとき（BR38.2）も `checkOrder` を 1 回呼ぶだけにし、2 回呼びません

## PD34 受け付けの 2 秒の内訳（NFR1.26、Q3、Q11）

| 区間 | 目安 | 中身 |
| :--- | ---: | :--- |
| 確定（POST から 303 の答えまで） | 0.4 秒 | submissionKey の形の確かめ、`placeOrder`（U4 の確かめ直しと、受注番号の行、花束、構成の花材を押さえる時間） |
| S2（303 をたどってから 200 の答えまで） | 0.6 秒 | U5 の一覧の 3 つの問い合わせ（PD23）と、受注 1 件の内容（PD25）。知らせの値を読む部品（SD46）は保存先を読まない |
| ブラウザー | 1 秒 | 画面の入れ替え、アドレスを S2 にすること、知らせへ操作の場所を移すこと |

- 目安は内訳を読むためのもので、合格の基準は要件の 2 秒（20 回のうち 19 回以上）のままです
- S2 を 2 回読まないように、`fetch` がたどった 303 の答えをそのまま示し、アドレスだけを変えます（Q11、RD60）
- 速さの測りでは、Playwright の要求の時刻（`request.timing()`）で、303 の答えまでと S2 の答えまでを分けて記録し、合計とあわせて結果に残します
- どちらかが目安を超えたときは、先に S2 の読み方を見直し、確定の確かめ直し（U4 の BR24.1）は変えません

## PD35 画面での確かめ（NFR1.29）

- S7 の欄は、C2 と同じ属性（`data-rule-*`、`data-message-*`）を持つので、全画面用の動きのファイルの今の確かめの手順がそのまま動きます。手順を足しません
- 花束の選択欄は、`data-rule-required` と `data-message-required` だけを持つ選択欄として、今の required の確かめで扱います

## PD36 測る項目（NFR1.25 から NFR1.29、NFR2.22、NFR2.23）

| 測るもの | 置き場所 | データと回し方 |
| :--- | :--- | :--- |
| S7 を開く、確認、戻る（NFR1.25、NFR1.27） | `OrderSpeedPerf` と同じ形の測りを、電話の注文に足す（名前は Code Generation で決める）。故障を起こすものは `EntryTestApp`、ほかは本番と同じ jar（`RunningApp`） | U4 の測りのデータに、電話の受注 100 件を混ぜる（`PerfSeed` に足す） |
| 受け付けの 7 つの結果（NFR1.26） | 同じ測り。故障と送り直しは `EntryTestApp` | 構成が 10 行の花束と、上限いっぱいの入力 |
| 受け付けたあとに S2 が読めない（NFR1.28） | 同じ測り。`EntryTestApp` の `BreakableOrders` で、受け付けを押す前に `LIST_BROKEN` か `FIND_BROKEN` を入れる（RD61） | 回ごとに受注が 1 件増えることも数える |
| 画面での確かめ（NFR1.29） | 今の画面での確かめの測りに S7 を足す。Chrome と Edge | 上限いっぱいの入力と、花束を選ばない状態 |
| 同時の利用（NFR2.22） | `ConcurrentUsePerf` の `servesEightPeople` に、スタッフ 3 人の電話の受け付けを足す（SC19） | 得意先 5 人の WEB の確定と同時 |
| S2 と S3 の速さ（NFR2.23） | `OrderDeskSpeedPerf` と、在庫推移の測りのまま | 電話の受注 100 件を混ぜたデータ |

測った日の PC の CPU、メモリー、ブラウザーの版と、PD34 の 2 つの区間の値を、`apps/bouquet/target/perf/` の結果に残します。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | PD36 の S2 を壊す切り替えを、押す前に入れる形に直した | 見直し（review-01）の R-02（Major） |
