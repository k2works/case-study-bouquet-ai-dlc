<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-20T04:42:00Z — 内訳の「現在の在庫」は、今日の朝の時点で残っているはずの本数とした（Q1）。今日の廃棄と出庫はまだ引かない
- 2026-12-20T04:42:00Z — 在庫を入力した日にすでに期限を過ぎていた分は、入力日の廃棄とした。入力日が今日なら今日の廃棄、昨日以前なら期限切れになる

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-20T04:42:00Z — 受け渡し CT8 の答えを、一覧だけの形から、一覧と「在庫が未入力で出庫予定のある花材の数」の組に変えた。依頼者の承認済みで、使う側は在庫推移の画面だけ

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-20T04:42:00Z — 期間、絞り込み、選んだ花材をアドレスに残す形にした。開き直しても同じ表示になる。個人情報は入らない

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-20T04:42:00Z — 在庫の入力が何か月も前のとき、計算する日数が増える。2 秒以内に収める方法は非機能の設計で決める
