<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-24T00:00:00Z — StaffUI は StorefrontUI に頼れない（ComponentBoundaryTest）ので、S7 の欄の属性は CT4 の getInputRules から StaffUI が書き出し、誤りの文は C2 と同じ文を StaffUI にも持つと読んだ（Q1）。同じであることは U4 の入力の例の表で確かめる

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-24T00:00:00Z — 画面の設計の見本の「登録」「登録しました」を、言葉の決まりに合わせて「受け付ける」「受け付けました」に替えた（Q2、BR41.2）。承認済みの文書は書き換えず、functional-spec.md に違いを書いた

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-24T00:00:00Z — review-01 の R-01 で、受け付け後に S2 が読めなくても受注番号を示すことにした（Q14）。2 件目を防ぐ手立ては、内容で同じ注文とみなす案（CT4 を広げる）を選ばず、知らせと送り直しと入力の画面の案内の文で防ぐことにした（Q15）。知らせは history.replaceState でアドレスから除く（Q16）
- 2026-12-24T00:00:00Z — 受けたスタッフを受注に残す案は表の形の変更（6 から変わる）が要るので選ばず、保存しないことにした（Q7）。受け付け後は S7 の完了画面を作らず S2 へ移して知らせる（Q5）

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-24T00:00:00Z — S7 の支払いの案内の文（要件にない。mockups の R-06）を残すかは、最後の承認で確かめてもらう（Q3）
- 2026-12-24T00:00:00Z — 記録の花材の番号にも LogValues の確かめを当てる（Q11、BR42.2）。U4 のコードの見直しの R-06 の決着として、最後の承認で確かめてもらう
