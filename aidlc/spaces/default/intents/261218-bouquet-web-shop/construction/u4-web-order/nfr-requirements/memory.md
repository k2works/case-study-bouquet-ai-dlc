<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-23T10:30Z — NFR4 は U4 には当てはまらないとし、得意先の確定とスタッフの花束の変更の重なりは NFR3.17 で扱った; U4 の画面は同じものを 2 人で直す操作を持たず、重なりは上書きでなく確定の確かめ直しで扱うため
- 2026-12-23T10:30Z — 番号は U1、U2、U3、U6 の nfr-requirements の最大の番号の続きにした（NFR1.13、NFR2.12、NFR3.16、NFR7.19、NFR8.7、NFR9.13、NFR10.6、NFR11.17、NFR12.11、NFR13.9、NFR14.9、TSD-11）; 番号を重ねないため

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-23T11:00Z — 機能の設計の rules.md の BR25.1、BR28.2、BR28.3 を、この段階から書き足した（purpose の値、操作の場所の例外、記録に入れてよい値）; 見直しの指摘が、機能の設計の側を直すように求めたため

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-23T10:30Z — 画面での確かめは 0.2 秒以内とした（Q1）; 受け取る側に問い合わせないので、NFR1 の 2 秒より短くでき、遅くなったときに気づけるようにするため
- 2026-12-23T10:30Z — 確定の断りのうち 3 つは情報の行で残し、invalidInput は残さない（Q4）; 価格の変更が注文を妨げた数は店が知りたいが、入力の誤りはふつうに起きて記録を埋めるため
- 2026-12-23T10:30Z — Unicode の版の違いは部品を足してそろえず、例の表の試験で見つけ、受け取る側を正とする（TSD-12）; 新しいライブラリを足さずに済み、分かれても受け取る側の文で得意先が直せるため
- 2026-12-23T11:00Z — 例の表の行を both と serverOnly に分け、Ordering は種類、StorefrontUI と画面は種類と文で比べる。余分な確かめは、FieldRule が許す組と、誤りにならない行で見つける（Q8）; 画面で作れない入力と、文を返さない Ordering でも合否を決められ、基準を下げずに済むため
- 2026-12-23T11:00Z — 速さの故障は試験だけの壊せる部品で起こし、受注 1,000 件はすべて上限いっぱい（見た目の文字数と符号の数の両方）にし、花束 50 種類には写真を付ける（Q9）; 測り方を 1 通りにし、いちばん重い条件で測るため
- 2026-12-23T11:00Z — 「届け日を選び直す」で開いた C2 は届け日の欄に操作の場所を移し、ボタンは purpose の値で見分ける（Q10）; 得意先が直そうとした欄に直接移れ、JavaScript がなくても値が届くため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-23T10:30Z — 入力の例の表のファイルの置き場所と形、画面の試験で全画面用の動きのファイルを動かす方法は、NFR Design と Code Generation で決める; この段階では満たすべきことだけを決めたため
