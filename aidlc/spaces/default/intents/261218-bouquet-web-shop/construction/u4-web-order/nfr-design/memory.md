<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-23T10:25Z — 入力の例の表は src/test/resources/ordering/order-input-examples.json の 1 つの JSON にし、base と rows（id、scope、note、input、expected、messages）の形にした（Q1）; 3 つの比べ方が同じファイルを読み、Spring Boot に入っている JSON の部品だけで読めるため
- 2026-12-23T10:25Z — 画面の試験は本当の C2 に fill で入れ、data-error-kind と文を読み、route で /order/confirm への送信の回数を数える（Q2）; ブラウザーが欄の値を変える動きと属性の読み込みまで確かめられるため
- 2026-12-23T10:25Z — NFR11.18 から NFR11.21 は、traceability の検査が upstream に入れなかったが、OD8 から OD11 で受け持っている; 検査は通っており、表に足すと検査の対象の外になるため
- 2026-12-23T10:45Z — 見直し（review-01）の R-04 を受け、NFR11.18 から NFR11.21 を traceability の upstream と表に足し、OD8 から OD11 に結び付けた。上の 10:25Z の判断は取り下げた; 足しても検査が通り、表から受け持ちが読めるため
- 2026-12-23T10:45Z — 範囲の外の届け日の行は、表の expected を checkOrder の答えとし、placeOrder の期待は試験の側で手順で作る（Q9）; 1 行に期待を 2 つ書かずに済み、CT4 の決まりから一意に決まるため
- 2026-12-23T10:45Z — 届け日を選び直した C2 は、storefrontui/parts の、移すかを引数で受け取る誤りの一覧を使い、届け日の欄にだけ data-focus-on-load を付ける（Q10）; common/parts の errorList はスタッフの画面が使うため変えない

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-23T10:25Z — 前後の空白を White_Space に広げるのは、shared の InputText ではなく ordering の OrderText だけにした（Q3）; U1 から U3 の花材、花束、在庫、スタッフの登録の動きを変えないため
- 2026-12-23T10:25Z — 機能の設計の BR23.4 を、CR だけの改行を LF にそろえてから確かめる順に直した（Q4）; 今のコードの動きと CT4 の決まりに合わせ、U1 の受け付ける値を変えないため
- 2026-12-23T10:45Z — CT4 の placed に任意の項目 resent（since U4）を足し、logical-components の「受け渡しへの追加はありません」を直した（Q7）; 今の placed では同じ内容の送り直しを見分けられず NFR11.21 を満たせないため。任意の項目を足す変更なので、contract-summary の CT4 の決まりの終わりに書き足した

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-23T10:25Z — 確定の時間は StorefrontUI で System.nanoTime で測る（Q5）; 故障のときも答えを返す前に残せるが、10 秒の値を全画面用の動きのファイルと 2 か所に持つので、試験で両方を確かめる
- 2026-12-23T10:25Z — 故障は試験用の設定だけで入れる壊せる部品で起こす（Q6）; 操作ごとに壊す場所を選べるが、ふつうのアプリの部品とは別のコードが増える
- 2026-12-23T10:45Z — 記録の花束の番号は、UUID の正規の形に合うときだけ書き、ほかは unreadable にする（Q8）; 保存先を読まずに書き換えた文字を記録から除けるが、古い試験の固定の番号（spring など）も unreadable になる

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-23T10:25Z — 写真付きの花束 50 種類のデータのファイルは U3 で 284.7 MB だった。上限いっぱいの受注 1,000 件を足すと 297 MB ほどになり、NFR2.14 の 300 MB に近い。超えたときに上限を上げるか、測るデータを変えるかは、最終承認で依頼者に確かめる; 決めた基準を変えることになるため
- 2026-12-23T10:45Z — U3 のスタッフの記録（conflictForBouquet、doneForBouquet）も、送られた花束の番号をそのまま書いている。U4 の範囲の外なので直していない。同じ確かめを当てるかは、後の Unit か依頼者の判断に任せる; 見直しの R-02 と同じ形の危険だが、ログインしたスタッフの操作に限られるため
