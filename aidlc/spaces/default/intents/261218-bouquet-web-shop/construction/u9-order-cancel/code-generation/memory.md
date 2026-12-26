<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-25T01:35:00+09:00 — 段階 4 の試験（Step 16、18、20、22、24、26、27）を先にまとめて書いて失敗を確かめ、そのあとで Green を順に作った。0 時の区切りの試験は EntryTestApp#at で書いた（Q16）。故障を起こす試験は、壊す前に CSRF の値を読むように直した（Q17）
- 2026-12-25T01:35:00+09:00 — Step 28 の verify で、書き直すと決めていない U1 の OrderListScreenTest.ordersByShippingDate が落ちた（81 件が 50 件の 1 ページに収まらない）。U9 の入り口の試験が今日以降の受注を足したため。単独では通る。計画の止まる条件に当たるので、段階 4 をコミットせずに止めて返した
- 2026-12-25T02:23:00+09:00 — Q18 の直しのあと、段階 4 と 5 をまとめて流した verify（02:22 終わり）で、surefire 1,442 件は通ったが、failsafe 243 件のうち、書き直すと決めていない U8 の PhoneOrderHistoryIT.restoresChoicesAfterFailedPart が chrome と msedge の 2 件落ちた。S2 の内容に足した取り消しのフォームの見えない欄 `scope` が、試験の `input[name=scope][value=upcoming]` にも当たり、Playwright の strict mode の違反になる。計画の止まる条件に当たるので、段階 4 と 5 をコミットせずに止めて返した。段階 6 の試験と文書は書いたが、まだ動かしていない
- 2026-12-25T02:30:00+09:00 — Q20（範囲の選択欄のロケーターを `#order-choice` に絞る）で、4 つのファイルの直しを別の `test(staffui)` コミット（bc33fe7）にした。`OrderDeskUsabilityIT` と `OrderDeskSpeedPerf` には段階 5 と 6 の直しも入っているので、ロケーターの行だけを索引に入れる差分を `apps/bouquet/target/` に置いて `git apply --cached` で入れた（`git add -p` は使っていない）。そのため、bc33fe7 は段階 4 と 5 のコミット（207cba5、f0298e2）より前に来ている
- 2026-12-25T02:30:00+09:00 — 段階 6 の `SavedDataSurvivesIT.keepsCancelAfterForcedStop` と `ResetCommandTest.cancelsOrderAfterRebuilding` は、書いた時点で実装があり、最初から通る。比べる値を一時的に変えて（`isNotEqualTo`、`OrderStatus.ACCEPTED`）どちらも失敗することを確かめ、Edit で元に戻した
- 2026-12-25T03:02:00+09:00 — 段階 4 から 6 をまとめて流した verify（03:02 終わり）が通ったので、段階 4、5 をコミットした。1 回の verify で、ロケーターの直しを含む 3 つのコミットを確かめた
- 2026-12-25T03:27:00+09:00 — `bouquet:perf` で、U9 で足した `PhoneOrderSpeedPerf.measureCancelledResend` が `Please use browser.newContext()` で落ちた（`newPage(1280)` で作ったページの文脈に、別のページを開けない）。試験の誤りなので、ページを `newContext(1280).newPage()` で作るように直し、単独で通してから段階 6 をコミットした。測りの値の誤りではない
- 2026-12-25T04:10:00+09:00 — a59c2a7 の上の verify（04:06 終わり）で、書き直すと決めていない `OrderDeskScreenIT.keepsListWhenAnswerMissing(String)[1]`（chrome）が「Clicking the checkbox did not change its state」で落ちた。Q15 と同じ試験と文なので、Q15 のとおりこの試験だけを動かし直して 12 件すべて通ることを確かめ、perf（04:36、24 件すべて通る）のあとに verify をもう一度流した
- 2026-12-25T05:20:00+09:00 — コードの見直し（review-01）の R-05 の試験（1447c20）は、機能がすでにあるので最初から通る。比べる値を一時的に `cancel-noticeX` に変え、足した 4 つの確かめ（already、tooLate、取り消したあと一覧を読めない、内容を読めない）がどれも落ちることを 3 回に分けて確かめ、Edit で戻した。最後の説明の直しのあとにフォーマッターを流さずにコミットしたため、verify の書式の検査で落ち、書式だけの 69a7389 を足した
- 2026-12-25T07:10:00+09:00 — 依頼者の答え（2619c392 の Q3 = 1）で、`keepsListWhenAnswerMissing` の原因を調べた。単独で 10 回通り、CPU に重さをかけても 1 回では出なかった。一時的に `window.fetch` をすぐ失敗させると、Chrome と Edge で 3 回とも「Clicking the checkbox did not change its state」で落ちた（Red）。`check()` を `click()` に替えると通った（Green）。一時的な替えは Edit で戻した。重さをかけるのに使った自分の node の処理と、止めた mvn が残したアプリの処理は止めた（Q23）
- 2026-12-25T05:20:00+09:00 — R-01 で頼まれた計画の Step 29 への注記は、このステージの決まり（計画で変えてよいのはチェックの印だけ）に従って計画には書かず、Q21 に書いた

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->

- 2026-12-25 Build and Test の戻し（loop-back 1）で全 Unit を開き直した。原因は U3 のプログレッシブの JPEG の画素数の上限（1,200 万 → 1,000 万画素、NFR2.9）で、U9 は影響を受けないため「保つ」と決めた。開き直しで外れた計画の完了の印は付け直した。
