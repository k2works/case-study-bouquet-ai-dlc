<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-24T00:00:00Z — S7 は C2 と C3 と同じ部品の流れなので、U4 の NFR1.13 から NFR1.16 の目標をそのまま当てた（Q1）。placed の 2 秒には、S2 へ移って一覧と内容を読む時間も入れると読んだ

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-24T00:00:00Z — review-01 の R-02 で、花材の番号の unreadable は画面から起こせない（MaterialNotFound で行を書かない）と分かり、確かめを記録の部品の試験に移した（Q13）。channel は確定の行の全種類に付け、確認と戻る操作には付けない（Q12）

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-24T00:00:00Z — S2 のアドレスの値に署名を付ける案は鍵の扱いが増えるので選ばず、値の形を確かめて決まった文だけを出すことにした（Q6、NFR7.37）

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-24T00:00:00Z — submissionKey の作り方と確かめを shared に移すか StaffUI に同じ作りを持つかは、NFR Design で決める（TSD-15）。placed の時間が U4 の確定と U5 の S2 の和で 1 秒を超えるときは、NFR Design で読み方を見直す
