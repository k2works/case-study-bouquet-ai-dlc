<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-20T00:52:56Z — 点検 1 回目の R-04（切り替えの理由が事実と違う）は、PostgreSQL 18.7 の使い捨てのデータベースで動かして確かめ、元の理由が正しいと分かったので、理由を残して根拠を足した。R-03 は、同じ方法で指摘が正しいと確かめて直した

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-20T00:43:37Z — オーナーの確認の返事（c735522e）は文書を書く前に届いていたが、記録の命令が書き換えの道具の制限で止まり、記録は文書を書いた後になった
- 2026-12-20T00:43:37Z — 販売状態の切り替えは、NFR Requirements の「更新の命令 1 回だけ」の前に、行を押さえる命令を足した。待つ前の内容で条件が選ばれ、後から来た切り替えが効かない場合があるため

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-20T00:43:37Z — 同時の修正は、例外を待つ形でなく、短く行を押さえて更新の回数を比べる形にした。断り方が 1 通りになり、例外を断りに変えるのは名前の重なりだけで済む

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
