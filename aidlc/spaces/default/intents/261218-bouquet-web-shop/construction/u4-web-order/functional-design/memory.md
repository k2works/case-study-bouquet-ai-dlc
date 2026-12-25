<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-23T04:00Z — placeOrder が押さえる順番は、今のコードで受注番号の行、花束、構成の花材（番号の順）で、在庫と入荷予定は押さえない。U3 の RD23 の始めの 3 つと同じと判断した; 引き継ぎの確かめのため、コードを読んで確かめた
- 2026-12-23T04:00Z — 取り消しの確かめ（小窓か確かめの画面）は、U4 に取り消しも消す操作もないので当てはまらないとし、U9 に引き継いだ; C3 が確定の前の確かめの画面のため
- 2026-12-23T10:05Z — 確定のときに入力の誤りと届け日の範囲の外が重なったら、StorefrontUI が getDeliveryRange で範囲を確かめ、「届け日を選び直してください」を一覧の最初に足す（Q12）; CT4 の答えを変えずに理由を示せるため
- 2026-12-23T10:05Z — 誤りの文は届け先と注文者で欄の名前を分け、mockups の C2 も合わせて直した（Q11）; 一覧に同じ文が 2 つ並ぶと、どちらの欄か分からないため
- 2026-12-23T10:25Z — NFR Design の Q4 で、BR23.4 の「CR だけの改行」を制御の文字の例から外し、確かめる前に CRLF と CR を LF にそろえる順番を書いた; 今の OrderText.normalize が CR を LF にそろえるので、そろえたあとに CR が残らず、受け付ける値も U1 と変わらないため
- 2026-12-23T10:45Z — NFR Design の見直しを受け、BR28.3 に、記録の花束の番号は UUID の正規の形に合うときだけ書き、ほかは unreadable にすることと、送り直しの印を placed の resent から書くことを足した。functional-spec の placed の行も合わせた（NFR Design の Q7、Q8）; 書き換えられる花束の番号を記録に入れないため、また同じ内容の送り直しを見分けるため

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-23T04:00Z — 電話番号とメールアドレスは要件の文のとおりに確かめ、ハイフンの位置や「.」の有無は見ない（Q2、Q3）; 厳しくすると AC2.2.4 と食い違い、要件にない決まりが増えるため
- 2026-12-23T04:00Z — 確定のときも入力の値の決まりをすべて確かめ直す（Q1）; C3 の見えない欄は書き換えて届くことがあり、U8 も同じ決まりを使うため
- 2026-12-23T04:00Z — 画面での確かめは、Ordering の決まりを欄の属性として書き出して使う（Q7）; 決まりを 1 か所に保ち、maxlength で切ると上限の文が出せないため
- 2026-12-23T10:05Z — C3 の戻る操作は、横取りしないふつうのフォーム（POST /order/edit）にし、2 つのフォームを 1 つのまとまりにして両方のボタンを押せなくする（Q8、BR25.2）; 画面の入れ替えにすると、保存しない操作でも「結果が分からない」の文が出てしまうため
- 2026-12-23T10:05Z — 決まりは CT4 の getInputRules で値の名前と数字だけを渡し、正規表現は渡さない。同じ例の表を両方の試験で使う（Q9）; Java と JavaScript で正規表現の意味が違うため
- 2026-12-23T10:05Z — 空白は White_Space、制御の文字は Cc と Zl、Zp と決め、電話番号は 20 文字、符号の数は上限の 4 倍までとした（Q10）; 言語の標準の strip と trim は範囲が違い、長い値を保存させないため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
