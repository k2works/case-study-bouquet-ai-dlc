<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-23T03:52:52Z — 番号は U1、U2、U6 の最大（NFR1.8、NFR2.7、NFR3.11、NFR4.5、NFR7.12、NFR8.4、NFR9.8、NFR10.4、NFR11.11、NFR12.8、NFR13.6、NFR14.7、TSD-8）を確かめて、その続きから振った; 重ならないようにするため
- 2026-12-23T03:52:52Z — 質問は 4 問とし、依頼者の指示（d7787c0d）どおりすべておすすめの A を選んだ; Summary Confirmation は off なので、要約の確認は置かなかった

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-23T03:57:37Z — 承認済みの機能の設計の BR20.1 に、PNG の CRC を確かめる一文を足した（Q6）; 見直し（review-01 の R-03）が BR20.1 と TSD-9 に書くよう求めたため。足しただけで、ほかは変えていない

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-23T03:52:52Z — 写真を読み解くメモリーは、アプリの -Xmx512m を変えずに、1 件 64 MB 以下、同時 2 件までとした（Q3、TSD-10）; 上限の 5,000 万画素をそのまま広げると 1 枚で 150 MB から 200 MB になり、2 件で足りなくなるため。運用の手順を変える案は退けた
- 2026-12-23T03:52:52Z — 上限の写真の確かめは 5 秒以内とし、ふつうの写真は 2 秒以内とした（Q1）; 要件の NFR1 は写真の読み込みを含めないため、基準を下げることにはならない
- 2026-12-23T03:57:37Z — 待ちきれないときは新しい答え busy を CT3 に足した（Q5）; photoUnreadable に含めると、読める写真を読めないと伝えてしまう。追加なので、今ある答えは変わらない
- 2026-12-23T03:57:37Z — メモリーは、試験用の別の処理のピークのワーキングセットの差で測ることにした; Java の中の値だけでは、プログレッシブの JPEG が Java の管理の外に取る作業用メモリーを見落とすため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-23T03:52:52Z — 64 MB で上限の写真を読み解けないか、間引いた読み方で途中で切れたことを見つけられない場合は、画素数の上限かメモリーの上限を変えることになる; どちらも依頼者に確かめる。WebP を読む部品も、足さないまま本人に聞くことに残した
- 2026-12-23T03:57:37Z — プログレッシブの JPEG が 64 MB を超えたときに、断るか画素数の上限を下げるかは、測った結果を見て依頼者に確かめる
