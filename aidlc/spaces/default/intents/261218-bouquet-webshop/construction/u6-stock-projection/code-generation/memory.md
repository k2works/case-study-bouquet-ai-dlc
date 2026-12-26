<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
2026-12-24 — Red の記録（Step 3）: `InventoryPartsTest > 外側の取引_read_committed_の中から呼んでも_同じ時点の内容を返す() FAILED`。入荷予定が `[12-22 の 3 本, 12-23 の 9 本]` で返り、期待は 12-22 だけ。4 並列の接続のテストは Red では通っていた。
2026-12-24 — Red の記録（Step 6）: 計算のクラスがなく、コンパイルエラー（`StockCalculation` が見つからない）。
2026-12-24 — Red の記録（Step 9）: `NoSuchBeanDefinitionException: No qualifying bean of type 'com.bouquet.projection.screen.ProjectionScreen'`。
2026-12-24 — Red の記録（Step 12）: `ProjectionAddressTest` が複数件失敗（期待 200 に対して 404、期待 403 に対して 404 など。開く画面が 404、メニューの `menu-S-07` がない、許可の表にない）。
2026-12-24 — Red の記録（Step 15）: `ProjectionScreenTest` は画面（`projection.html`）が先にあったため、キーボードのテストだけが失敗した（Chromium で select をキー入力で変えられず、`itemId=1` のままだった）。テストを `selectOption` ＋ Tab ＋ Enter に直して通した。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
2026-12-24 — 失敗の文章は、計画の「在庫推移を表示できませんでした。もう一度お試しください。」ではなく、既存の共通の失敗の画面（`Pages.failure()`、「表示できませんでした」と「もう一度読み込む」）を使った。画面ごとの文章を足すと共通の部品が増えるため。
2026-12-24 — 単品を選ぶ処理は、画面ではなく入口（`ProjectionScreenService.open`）が行う。`itemId` が空なら先頭の単品を選ぶ。単品の一覧を 2 回読まないため。
2026-12-24 — `StaffMenu` の並びは 56（いちばん後ろ）にした。ログイン直後の最初の画面（BR6.2）を変えないため。`DisplayText.tableDate`（web）を 1 つ足した。
2026-12-24 — Step 5 と Step 8、11、14、17 の Refactor は、変える所がなく、コードの変更なし。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
