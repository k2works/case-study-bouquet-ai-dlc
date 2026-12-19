<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

- 2026-12-19T05:35:00Z — H2 2.5.252 の REPEATABLE READ は、あとから初めて読む表に途中の変更が混ざった。依頼者の決定で、在庫推移の読み取りを SERIALIZABLE に変え、動かす環境の設計と計画の Step 3 を直した
- 2026-12-19T05:35:00Z — Java の内部の通信に使う一時ファイルが AppData\Local の下だと、この環境ではアプリが起動しない。起動のコマンドと試験で、置き場所をプロジェクトの中にする
- 2026-12-19T10:30:00Z — H2 2.5.252 では、強制終了すると、終わったと答えた保存が消えることがあった。設計の対策（保存のたびに書き出す命令）は効かず、依頼者の決定で H2 を 2.2.224 に固定し、技術の選定と信頼性の設計を直した

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
