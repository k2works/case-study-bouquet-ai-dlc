# U3 のテストを先に書いた記録

失敗を実際に見た命令と結果、その後に通った結果を、見た順に書く。組み立てが通らないだけの失敗は数えない。1 回の Red に複数の振る舞いをまとめた所は、そのまとまりの数を書く。テストを先に書けなかった所は「先に書けなかったもの」に書く。

## Step 1 契約の形と骨組み（BR13、BR17、NFR7.8）

- `contract-summary.md` の末尾に「U3 が足した名前」を書いた（K5 の `registerInitialStock`、`disposeLot`、`correctLot`、`getDisposalRates`、`submissionKey`、K6 の `listShortages` と `simulate` の形、K10 の使い方、断りの理由 `duplicate-submission`、操作の種類 3 つ、出来事 3 つ）。今ある名前と意味は変えていない。
- 骨組み: 公開の型（`Recorded`、`Disposal`、`Correction`、`InitialStock`、`PlannedUse`、`PlanChange`、`Outcome`、`SimulationResult`、`ExpiredLot`、`RateRow`、`DisposalRateReport`、`Shortage`、`Wasted`）と、`StockPlanning` の呼び出しを、いつも `not-implemented` か空を返す形で置いた。`StockChange` を公開にし、`submissionKey` を足した。

## Step 2 `u3` の印（NFR13.5）

- 命令: `./gradlew test -Punit=u3`
- 既にある `ArchitectureTest.keepsCalculationPure`（計算の部分が Java の標準だけを使う）に `@Tag("u3")` を足して動かした。`:test: 1 件（成功 1、失敗 0、飛ばした 0）`。印に合うテストが 0 件なら失敗にする設定も、この命令で動いている。

## Step 3 から 5 番号 3 の表の変更（NFR7.8、NFR2.8、NFR14.6）

- 命令: `./gradlew integrationTest -Punit=u3`（`ThirdMigrationTest` 5 件、`StockPlanTest` 4 件。番号 3 のファイルがない状態）
- Red: 出力を途中で切って見たため合計は見ていないが、少なくとも 7 件が失敗（`column "submission_key" of relation "stock_change" does not exist`、`but could not find the following element(s): ["stock_change_submission_key_idx", "stock_lot_arrival_remaining_idx", …]`、`expected: 1 but was: 0`、実行の計画が `Bitmap Index Scan on stock_lot_remaining_idx` で、新しい索引の名前がない、入荷日の集計が `Seq Scan` のまま）。残りの件は、出力の続きを見ていない。
- Green: `V3__stock_submission_and_read_indexes.sql` を書いた。9 件中 9 件が成功。
- 直した U2 のテスト: `SecondMigrationTest.addsToFirstVersion` の「当てた変更の数」を 1 から 2 にした。番号 1 の後に当たる変更が、番号 2 に加えて、番号 3 になったため。確かめる中身（データが残る、2 回続けても変わらない）は変えていない。
- 計画からのずれ: Step 4 に書かれた索引のほかに、`stock_lot_arrival_idx`（`arrival_date`、全部の入荷分）を足した。廃棄率の入荷本数は、残りが 0 の入荷分も数えるため、残りが 1 以上の部分索引では引けない（`nfr-design/performance-design.md` に「足りなければ、同じ番号 3 の変更で足す」とある）。列と表は足していない。`submission_key` には `CHECK (submission_key <> '')` を付けた（空の文字列を置かせない。計画の「空の文字列は入口で NULL に直す」の最後の守り）。
- Step 5（整える）: 索引の名前を `<表>_<列>_idx` にそろえ、説明を日本語で付けた。

## Step 6 入荷分と増減の読み書き（BR14.3、BR15.5、BR15.6、BR16、NFR7.6、NFR7.7、NFR9.9）

- 命令: `./gradlew integrationTest -Punit=u3 --tests '*StockMovementStoreTest'`（`StockStore` の新しい読み書きを、いつも空か `false` を返す骨組みで動かした）
- Red: 7 件中 7 件が失敗（`Expecting value to be true but was false`（版つきの更新）、`Expecting Optional to contain: StockChange[…submissionKey=key-1] but was empty.`、`expected: {"BA001"=150, "KA001"=10} but was: {}`、`expected: 2 but was: 0`（期限が来た入荷分の数）、`to contain exactly: ["L1"]`（合計の合わない入荷分））。
- Green: 7 件中 7 件が成功。版つきの更新（版が違えば何も変えない）、印つきの増減の追加（同じ印は `DuplicateKeyException`）、期間の両端の日を含む集計（発注した入荷分だけ、数え違いは含めない）、入荷分と増減の合計の一致（`lotsOutOfBalance`）を確かめた。
- 「入荷した本数 + 増減の合計 = 残り」（NFR9.9）は、U1 が入荷の増減（`received`、入荷した本数だけ正）も残すため、「増減（入荷を含む）の合計 = 残り」として確かめている。

## Step 7 計算（保存を知らない部分）（BR17.1 から BR17.3、BR16.1 から BR16.4、BR19.1 から BR19.4、NFR13.5）

- 命令: `./gradlew test -Punit=u3 --tests 'bouquet.stockplanning.calculation.*'`（`ShortageCalculator` と `DisposalRates` を、空か 0 を返す骨組みで動かした）
- Red: `ShortageCalculatorTest` と `DisposalRatesTest` の 12 件のうち、少なくとも 6 件の失敗を見た（`expected: 10.0 but was: 0`、`expected: null but was: 0`、`expected: 250.0 but was: 0`、廃棄の見込みが `[]`、並べ方が入れ替わらない）。残りの件は、出力の続きを見ていない。
- Green: `:test: 13 件（成功 13、失敗 0）`（U3 の印のある小さなテスト全部。うち計算の部分は 12 件）。境目（リードタイムちょうど、最終日の翌日、期限の当日と前日、入荷 0 本、廃棄 0 本、100% 超、小数 2 桁目の 5）を含む。
- 行の通過 95% 以上は `./gradlew verify` の `calculationCoverage` で見る（Step 24）。

## Step 8 使い始めの在庫の登録（US1.5、BR13.1 から BR13.3、BR20.1、NFR15.4）

- 命令: `./gradlew integrationTest -Punit=u3 --tests '*InitialStockTest'`（`registerInitialStock` がいつも `not-implemented` で断る骨組み）
- Red: 5 件中 5 件が失敗（`断られた結果の値を使おうとしました: not-implemented`、`expected: "invalid-input" but was: "not-implemented"`）。
- Green: `StockMovements` を作って `StockPlanning` から呼んだ。5 件が成功（入荷分と増減 1 件ずつ、日本時間の日付、昨日の入荷日は「1 日前の入荷分」、明日の入荷日と 0 本と本数なしと日付なしとない単品の断り、操作の記録の中身）。
- 直した U1 のテスト: `ArchitectureTest.dependsInDecidedDirection`。操作の記録を足す部品に `stockplanning` を足した（廃棄、修正、使い始めの登録が操作の記録を足すため。BR20.1）。依存の向きを緩めたのではなく、この単位が足す依存を許した。

## Step 9 廃棄の記録（US8.1、BR14.1 から BR14.4、BR15.5、BR15.6、NFR15.4）

- 命令: `./gradlew integrationTest -Punit=u3 --tests '*DisposalTest' --tests '*CorrectionTest'`（Step 10 と同じ命令で、骨組みのまま動かした）
- Red: `DisposalTest` 11 件中 10 件が失敗（`expected: "invalid-input" but was: "not-implemented"`、期限が来た入荷分が空、ページが 0 件）。通った 1 件は、取り消す呼び出しがないことの確かめ（初めから取り消す呼び出しがない）。
- Green: 11 件が成功（部分と全部の廃棄、日本時間 23 時 59 分と 0 時 0 分で日付が分かれる、残りより多い・0 本・負・本数なしの断り、ない入荷分、先に変わっていたときの `changed-by-other`（変えた人と今の入荷分つき）、操作の記録、期限が来た入荷分の並び（過ぎたものを先に）と 50 件ずつ）。

## Step 10 在庫数の修正（US4.6、BR15.1 から BR15.6、NFR8.4）

- Red: `CorrectionTest` 8 件中 8 件が失敗（上の命令と同じ。Step 9 と合わせて 19 件中 18 件が失敗）。
- Green: 8 件が成功（数え違いの増減と入荷した本数が変わらないこと、傷みは減らすだけ、理由なし・傷みで増やす・本数が同じ・負・本数なしの断り、前と後の本数と理由と担当者の記録、2 人が同じ版を読んだとき後の人が先の人の名前と今の本数で断られること、8 件を同時に直しても通るのは 1 件、廃棄を数え違いの修正で戻せて合計が残りと合うこと）。
- 命令: `./gradlew test integrationTest -Punit=u3`。`:test: 13 件（成功 13）`、`:integrationTest: 40 件（成功 40、失敗 0）`。

## Step 11 廃棄率の集計（US8.2、BR16.1 から BR16.4、NFR15.4）

- 命令: `./gradlew integrationTest -Punit=u3 --tests '*DisposalRateTest' --tests '*ShortageListTest' --tests '*SubmissionKeyTest'`（3 つを同時に動かした）
- Red: `DisposalRateTest` 6 件中 6 件が失敗（`断られた結果の値を使おうとしました: not-implemented`、`Expecting value to be true but was false`）。
- Green: `StockPlanning.getDisposalRates` を作り、6 件が成功（全体と単品ごとの率、入荷 0 本は率が空、期間より前の入荷分の廃棄も数え 250.0% になる、使い始めと数え違いを除き傷みを含める、両端の日を含み前後の日を含めない（日本時間 23 時 59 分と 0 時 0 分）、始めが終わりより後なら断る）。

## Step 12 不足の一覧と試算（K6、BR17.1 から BR17.5、NFR1.14）

- Red: `ShortageListTest` 11 件中 11 件が失敗（同じ `not-implemented`、日数の範囲の確かめも失敗）。
- Green: 日別の予定の材料 `Plans` に不足の計算と「もし変えたら」の材料づくりを足し、`getForecast`、`listShortages`、`simulate` で同じ計算を使う形にした。11 件が成功（最終日と間に合うか、間に合わない不足にだけ受注番号を注文番号の順に付ける、並び順、入荷予定で不足が消える、`getForecast` の日ごとの不足と一致、範囲の確かめ、使用予定を足す・除く、入荷予定の置き換えと除く、実際に置いたときの結果と一致、何も保存しない）。
- 受注番号は、間に合わない不足がある単品の分だけを読む。

## Step 13 二重の送信と同時の操作（NFR7.7、NFR7.8、NFR8.4）

- Red: `SubmissionKeyTest` 6 件中 1 件が失敗。印が空の文字列のとき、増減の表の `submission_key` の CHECK（空でない）に当たり `DataIntegrityViolationException` になった。残りの 5 件は、手順 8 から 10 の取引と印の確かめで、すでに通った（同じ印の 2 回目の断り、同時に同じ印を 2 つ、同じ版で 50 回の同時、50 回の同時の読み直しつきの廃棄で、残りが負にならず通った本数の合計が元を超えない）。
- Green: `Disposal`、`Correction`、`InitialStock` の印を、空か空白だけなら null に直す（`SubmissionKeys`）。6 件が成功。
- 命令: `./gradlew test integrationTest -Punit=u3 --continue`。`:test: 13 件（成功 13）`、`:integrationTest: 63 件（成功 63、失敗 0）`。

## Step 14 整える

- 廃棄、修正、使い始めの登録の、入口の確かめ、取引、操作の記録、断りの記録は、`StockMovements` の `record` と `changeLot` に 1 か所にまとめた（手順 8 の実装で作り、手順 9 と 10 で使い回した）。`StockPlanning` は呼ぶだけ。
- 整えた後、63 件を再び動かして成功（上の命令）。

## Step 15 入口のテスト（NFR3.13 から NFR3.15、Q5）

- テスト: `StockEntryTest`（`bouquet.staffweb`、8 件）。ログインなしで全画面と操作がログインを求める、得意先の ID でログインできない、管理者でない担当者が全画面を開ける、範囲の外と型違いの送信（本数 0・負・文字・小数・空・桁あふれ・残り超え、理由なしと知らない理由、日数 0・91・文字、期間の逆と日付の誤り、使い始めの未来日・0 本・日付の誤り・ない単品）が 422 か 400 で断られて何も変わらない、確かめと記録の流れ、二重の送信、先に変わっていた場合、使い始めの在庫の登録。
- Red: 実装の前に動かして 10 件中 8 件が失敗（`expected: 422 but was: 403`、`expected: 200 but was: 404`）。通った 2 件（ログインなしの拒否、得意先の ID の拒否）は、入口の関門が登録のない入口もまとめて断るため、実装前から通った。

## Step 16 操作の種類と出来事（NFR4.8、NFR10.10、NFR10.11）

- テスト: `StockOperationKindTest`（3 件）。`stock.initial-registered`、`stock.disposed`、`stock.corrected` の名前の登録、`stock.rejected`（操作と理由だけ）、`stock.duplicate-submission`、`todo.source-failed`（種類と原因の種類だけ。電話番号や名前を含まない）。
- Red: 実装の前に 2 件が失敗（種類が登録されていない、記録に出来事がない `NoSuchElementException`）。
- Green: `StaffWebConfiguration` に種類を登録し、`StockMovements.record` が `stock.rejected` と `stock.duplicate-submission` を、`TodayWork` が `todo.source-failed` を残す。3 件が成功。
- 試しの鍵の名前を `k2` にしたため、記録に出る OS の利用者名（`k2works`）と一致して失敗した。テストの鍵の名前を `twice-B` に直した（実装は変えていない）。
- U1 の `ArchitectureTest` の依存の向きの許しに `stockplanning` を足したことは、手順 8 に記録した。

## Step 17 今日の作業の部品（US3.4、BR18、NFR1.11、NFR2.9、NFR8.5、K10）

- テスト: `TodayWorkTest`（7 件）。種類の order 順、10 件で切って total を伝える、1 つの失敗でほかを止めない、1.5 秒の打ち切り（10 秒かかる種類で、全体が 1.4 から 2.5 秒）、4 本までの並行（6 種類 × 0.4 秒が 0.78 から 1.4 秒で、同時の最大が 4）、読み直し、数の知らせ。
- Red: 部品がなく、コンパイルできない（`パッケージbouquet.staffweb.TodayWorkは存在しません`）。
- Green: `TodayWork`（専用の 4 本の枠）、`StockNotices`（種類 10、20、40 を登録し、それぞれが自分で `listShortages` か `listExpiredLots` を読む）、`TodayController` と `today.html`。`Transactions.readWithin` が `SET LOCAL statement_timeout = '1500ms'` を読み取りの取引の中で行う。7 件が成功。
- 追加の画面の入口: `ForecastListController`（S3）、`DisposalController`（S3-2）、`CorrectionController`（S3-3）、`DisposalRateController`（S3-4）、`InitialStockController`（S8 の手元の在庫）、S3-1 に発注の最終日と間に合うか・影響を受ける受注・リンクを足した。
- Green（Step 15、16 の全体）: `./gradlew integrationTest -Punit=u3` が 81 件成功。

## Step 18 から 20 画面（US3.1 から US3.4、US8.1、US8.2、US4.6、NFR11.6、NFR11.7、NFR12.4）

- 進め方の順序のずれ: 画面は手順 15 から 17 の Green のために先に作った（手順 19 が先）。ブラウザのテスト（手順 18）は、画面ができた後に書いた。そのため、ブラウザのテストには「実装がない状態の失敗」の Red はない。最初の実行の Red は 26 件中 6 件の失敗で、中身は、不足の日付の書き方（画面は `4/3`、テストは `2026-04-03` と書いていた）と、`containsText` の正規表現の書き方（JavaScript に `(?s)` がない）という、テストの期待の誤りだった。画面は変えず、テストの期待を、画面の決まった書き方（`JapaneseText.shortDate`）に合わせた。
- テスト: `StockScreenTest`（`@Tag("u3")`、13 件 × Chromium と WebKit = 26 件）。今日の作業の並びと記号、失敗した種類だけが「読み込めませんでした」で読み直すと直る、在庫予定の一覧（不足と廃棄の文字と記号、日数の選択、91 日の断り）、単品なしの案内、S3-1 の発注の最終日、廃棄の小窓（アクセシブルな名前、「やめる」に位置、Esc で閉じて押したボタンへ戻る、確定）、JavaScript なしの確かめの画面、残りより多い本数の断り、修正（理由なしの断り、不足の表示）、先に変わっていた場合の画面、廃棄率、使い始めの在庫、幅 768 と 1,280。axe（wcag2a、wcag2aa、wcag21a、wcag21aa、best-practice）が、今日の作業、在庫予定の一覧、廃棄の小窓、入荷分の一覧、廃棄率、手元の在庫で違反 0。
- Green: `./gradlew e2eTest -Punit=u3 --tests '*StockScreenTest'` が `26 件（成功 26、失敗 0）`。U1、U2 のブラウザのテストの全体は手順 24 で動かす。
- 新しい部品: `dialog-form.js`（本数を入れるフォームを小窓で開く。JavaScript が動かなければ、そのまま確かめの画面へ進む）。`dialog.js` は、フォームから開いたとき、押したボタンへ戻すために 1 行だけ足した。`Confirmation.Execution` に、見えない値（本数、送信の印）を持たせた。
- 修正した U2 のテスト: `CommandLineTest` の「表を作る」の、残りの表の変更の数を 2 から 3 に直した。V3 が増えたための数で、確かめる内容は変えていない。

## Step 20 整える

- 3 つの確かめと断り（廃棄、修正、使い始め）で、二重の送信と先に変わったことの出し方がそろうよう、`Confirmation` と `conflict.html` を使い回した。画面を自分で開いて見るために、`StockScreenTest` が実際に画面を動かした（上の 26 件）。

## U1、U2 のテストに入れた変更（期待を弱めていない。理由つき）

承認された設計が、メニューと切り替えを足したために、U1、U2 のテストの期待の数が変わったものである。確かめる内容は同じで、期待を緩めてはいない。

| テスト | 変更 | 理由 |
|---|---|---|
| `SecondMigrationTest.addsToFirstVersion` | 表の変更の数 1 件 → 2 件 | V3 を足した（手順 4） |
| `CommandLineTest` の「表を作る」 | 残りの変更の数 2 → 3、「表の変更を 2件」→「3件」 | V3 を足した。2 回目は 0 件のまま |
| `StaffAndLogScreenTest`（2 か所）、`SharedScreenTest`（1 か所） | メニューの並びの先頭に「今日の作業」「在庫予定」を足した | 承認された設計（手順 15）が、2 つのメニューを足した。担当者の許しの差（管理者だけの項目）は変えていない |
| `ArchitectureTest` の操作の記録の層 | 使ってよい側に `stockplanning` を足した | 廃棄、修正、使い始めの登録が操作の記録を残す（手順 8 の設計） |
| `BasicInfoScreenTest` | 変更なし | 「手元の在庫」の切り替えの並び順を 35 にして、「店の連絡先」が最後のままになるようにした（`tab-shop-contact` への矢印の移り方を保つため）。最初は 50 にしていて、このテストが失敗した |

## Step 21 版を上げる、戻すの試し（NFR14.6、NFR9.9）

- `docker/test/bouquet-test.sh` に「Unit ② の版」の節を足した。`5e7b334` の版を Git から取り出して起動し、入荷分を入れ、今の版に上げ、廃棄と修正を記録し、手で写しを取り、Unit ② の版に戻し（表は新しいまま）、もう一度上げ、写しを入れて起動し直し、入荷分の残りと増減の合計が一致することを確かめる。

- `DialogScreenTest`（U2）: 仕入先の切り替えから店の連絡先まで矢印を 2 回押していたのを 3 回にした。理由は、「手元の在庫」の切り替えが、仕入先と店の連絡先の間に入ったため。到達する画面と確かめる内容は同じである。

## Step 21 の結果

- `docker/test/bouquet-test.sh`: 成功 139、失敗 0（足した 20 件を含む）。

## Step 22 手順書

- `docs/operations.md` に、Unit ② の版へ戻したとき、廃棄と修正の使い方、廃棄率の読み方、二重の送信の見え方、足した出来事の数え方を書いた。

## 見直し 1 回目（review-01）への修正

- R-02: `TodayWorkTest.cutsOffSeveralSlowSourcesTogether`（遅い 3 種類）。Red: 打ち切りが種類ごとの足し算で、全体が約 4.5 秒（2.2 秒未満の期待に反して失敗）。Green: 枠に入って動き始めた時刻から 1.5 秒を数える形にして成功。`doesNotCountQueueTime`（枠がふさがっても待った時間を数えない）も足した（最初から通った。守りのテスト）。
- R-02: 数の知らせ（期限が来た入荷分）にも `readWithin` の時間切れを付けた。
- R-07: `listShortages` の不足の計算を 1 回にした（結果は既存の `ShortageListTest` が守る。成功のまま）。
- R-06: `SubmissionKeyTest.refusesTooLongKey`。Red: 101 文字の印が断られず失敗。Green: `StockMovements.MAX_KEY_LENGTH = 100`、3 つの操作の入口で `invalid-input`。
- R-07: `TransactionsTest.limitsOnlyOutsideTransactions`。Red: 取引の中で呼んでも例外にならず失敗。Green: 取引の中の `readWithin` は `IllegalStateException`、JavaDoc に明記。最初の版は、「終わった後の上限が 0」と決めつけて失敗したため、呼ぶ前の値と比べる形に直した（この保存場所の既定は 10s）。
- R-03: 測定が、`/today` に「読み込めませんでした」が出た回を数え、1 件でもあれば不合格にする。結果のファイルに残す。
- R-04（逸脱）: `memory.md` の Deviations に書いた。画面のテストを、実装を外して失敗させる確かめ直しは、していない。
- R-05: `verify` を 3 回連続で動かす確かめは、していない。直近の 3 回（2 回成功、1 回は TransactionsTest の私のテストの誤りだけで失敗）では、`AccountsTest` と `DialogScreenTest` の失敗は再現しなかった。
- R-08: `stock_change_kind_date_idx` と `stock_lot_arrival_idx` が実行の計画に現れることの確かめは、していない（残り）。

## Step 23 速さの測定

- 見直し 1 回目の修正の後、3 回測り直し、全部の目標内（S3 の 10 人同時 0.82、2.07、1.25 秒。50 人の働きの中の S2 1.29、1.44、1.41 秒。失敗した種類は毎回 0 件）。結果は `build/reports/performance/u3-run1.md` から `u3-run3.md`。詳細は `code-summary.md`。

## Step 24 通し

- `./gradlew verify --rerun-tasks`（見直しの修正の後）: `test` 111/111、`integrationTest` 361/361、`e2eTest` 149/149。行の割合 全体 95.84%（5108 / 5327）、`stockplanning/calculation` 100%。
