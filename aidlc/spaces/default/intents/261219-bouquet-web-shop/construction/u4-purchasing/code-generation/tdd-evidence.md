# U4 の TDD の記録（失敗を確かめてから通した順）

方法はすべて、「失敗するテストを先に書く、失敗を実際に確かめる、通す最小のコードを書く、整える」である。命令はすべて、プロジェクトの根で実行した。

## 手順 6: 計算（`purchasing/calculation`）

- Red: `./gradlew test -Punit=u4 --tests 'bouquet.purchasing.calculation.*'`。結果は `BUILD FAILED`、`compileTestJava FAILED`、シンボルが見つからない誤り 100 個（計算の 10 のクラスがまだなかった）。
- Green: 10 のクラス（`PurchaseLimits`、`Problem`、`OrderQuantities`、`ArrivalDates`、`PurchaseState`、`Differences`、`PurchaseNumbers`、`SubmissionKeyForm`、`ShortageGap`、`ShortageQuery`）を書いた。最初の実行は、`PurchaseNumbers.format` の書式の組み立ての誤りで通らなかった（`"%0%dd"` の入れ子）。`String.format("%0" + 桁数 + "d", 数)` に直し、再実行して `:test: 28 件（成功 28、失敗 0）`。

## 手順 3 と 4: 番号 4 の表の変更

- Red: `FourthMigrationTest`（11 件）を書き、`V4` なしで `./gradlew integrationTest -Punit=u4 --tests 'bouquet.shared.database.FourthMigrationTest'`。結果は 11 件すべて失敗（`purchase_order` と `purchase_number_counter` がない）。同時に `DatabaseSchemaTest` の表の数の期待を 14 から 16 に足し、失敗を確かめた（`:integrationTest: 41 件（成功 40、失敗 1）`）。
- Green: `V4__purchase_order.sql` を書き、`FourthMigrationTest` は `11 件（成功 11、失敗 0）`。
- 既存のテストを変えた理由（期待をゆるめていない）:
  - `DatabaseSchemaTest.createsAllTables`: 表の一覧に `purchase_order` と `purchase_number_counter` の 2 つを足した（14 から 16）。U4 が表を 2 つ足したため。足しただけで、既存の 14 の確かめは同じ。
  - `SecondMigrationTest.addsToFirstVersion`: 番号 1 の版に当てたときに流れる移行の数を 2 から 3 に直した。番号 4 が足されて、番号 2、3、4 の 3 つが流れるため。2 回目の `isZero`（何も変わらない）はそのまま。
  - `ThirdMigrationTest`: 同じ理由で、番号 2 の版に当てたときの数を 1 から 2 に直した。
  - `Fixtures.clearBusinessData`: `DELETE FROM purchase_order` と数え場所の 0 戻しを足した（発注が入荷分を指すため、入荷分より先に消す）。

## 手順 7 と 8: 保存と数え場所

- Red: `PurchaseStoreTest`（9 件）を書き、`./gradlew integrationTest -Punit=u4 --tests 'bouquet.purchasing.PurchaseStoreTest'`。結果は `compileTestJava` が失敗（シンボルが見つからない誤り 16 個）。
- Green（1 回目）: `PurchaseOrder`、`StatusFilter`、`PurchaseStore` を書いたが、9 件すべて失敗した。理由は `NoSuchBeanDefinitionException`（`BouquetApplication` の走査に `bouquet.purchasing` がなかった）。走査に足して、`:integrationTest: 9 件（成功 9、失敗 0）`。10 人 × 20 回の同時の取得で 200 件が重ならず穴もないことを含む。

## 手順 9 から 18: 発注の 4 つの書き込みと見込み

- Red: `PurchaseRecordTest`、`PurchaseChangeTest`、`PurchaseReceiveTest`、`PurchasePreviewTest`、`PurchaseConcurrencyTest` を書いた。`./gradlew compileIntegrationTestJava` は `Purchasing` がなくて失敗（`PurchaseCase.java` のシンボルが見つからない誤り）。
- Green: `Purchasing` と入力、出力の型を書いた。1 回目の実行は `80 件（成功 77、失敗 3）`。失敗した 3 件は、テスト側の期待の誤りだった（本数の上限の断りの文は、計算に書いた「必要な本数は 100000 本までです（購入単位数 100）。」であること。今日 + 90 日（6月30日）は受け付ける境目の内側で、断る最初の日は 7月1日であること。日付の上限の断りの文には、BR21.4 の説明が続くこと）。期待を実際の仕様に合わせて直した。製品側は変えていない。直した後、`:integrationTest: 41 件（成功 41、失敗 0）`（記録と取り消しと日付の変更）、その前の全体の実行で、入荷、見込み、門とロック待ちを含む残りも通った（80 件中、上の 3 件を除いてすべて成功）。
- 途中の段の失敗は、保存場所に、owner の接続で `BEFORE INSERT` か `BEFORE UPDATE` か `BEFORE DELETE` の引き金（trigger）を作って起こす。製品の部品には、段の名前を指定して例外を出させる差し込みの口を置かない（計画からの違いは `memory.md` の Deviations に書いた）。
- 同時の確かめ（`PurchaseConcurrencyTest`、`PurchaseReceiveTest`）:
  - 同じ発注に 50 本の流れが同時に送って、入荷分は 1 件だけ、残り 49 件は `invalid-input`（入荷済み）か `changed-by-other`。
  - 門を使い切らせた 9 件目は約 5 秒で `lock-timeout`（原因 gate）。単品を押さえる操作に当たったときは 5 秒で `lock-timeout`（原因 lock）。
  - 同じ単品に 10 人 × 20 回の記録で `lock-timeout` が 0 件、番号が重ならない。
  - 同じ単品に 4 種類の操作を 10 本の流れで送り、失敗 0、途中までの変更 0。

## 手順 20 から 26: 画面、操作の種類、今日の作業、確かめ

- 手順 20 Red: `PurchaseEntryTest`（8 件）。`./gradlew integrationTest -Punit=u4 --tests 'bouquet.staffweb.PurchaseEntryTest'` で 6 件失敗（入口がまだない）。ログインの門が先に止める 2 件は、そのまま通った。
- 手順 20 Green: `PurchaseController`、`ReceiptController`、`PurchaseViews`、画面の部品を作り、`:integrationTest: 8 件（成功 7、失敗 1）`。残る 1 件は、日を進めてからログインしていないテストの誤り（ログインが日の進みで切れて 303 になった）。テストの順を直した（期待は変えていない）。`8 件（成功 8、失敗 0）`。
- 手順 21、22: 画面の部品（操作の種類の登録、`PurchaseNotices`）は、手順 20 の画面と同じ流れで先に書いた。テスト（`PurchaseOperationsTest`）は後から書いたため、この 2 手順は、部品が先で、テストが後になった（`memory.md` の Deviations に書いた）。ただし、テストの最初の実行で、本物の欠陥を見つけた: 二重の送信の早い戻りの道（`record` の先の確かめ）が `purchase.duplicate-submission` を出していなかった。`Purchasing.record` の早い戻りを `reported` で包んで直した（`Expected size: 1 but was: 0` から、`3 件（成功 3）`）。
- 手順 23 Red: `PurchaseHealthTest`。`./gradlew integrationTest --tests 'bouquet.staffweb.PurchaseHealthTest'` は `expected: 503 but was: 200`（表が欠けても答えが通る）。Green: `HealthProbe` を 1 つの文（更新と 2 つの読み取り）にし、失敗のときだけ 3 つの読み取りを 1 つずつ試して `probe` を付けた。`PurchaseHealthTest`、`OutageTest`、`EntryTest` で 27 件成功。
- ArchUnit（手順 15、23）: `purchasing` の層、`calculation` の純粋さ、外へ送る部品に頼らないこと、`runInOneTransaction`、`runKeepingChanges` を直接呼ばないこと、パッケージの輪がないこと。規則は書いてすぐ通った（先に違反するコードがなかったため）。`ArchitectureTest` 11 件成功。
- 手順 24 Red / 25 Green: `PurchaseScreenTest`（Chromium と WebKit の 2 つで 7 件ずつ）。最初の実行は `14 件（成功 8、失敗 6）`。原因 4 つ: (1) 欄の名前の違い（テストの誤り。`必要な本数 (必須)`）、(2) 日を進めてからログインしていない（テストの誤り）、(3) 発注番号の欄の名前が同じ 2 つの領域（axe `landmark-unique`。表の領域の名前を「発注の表」に変えた）、(4) 見込みの問い合わせが `form.elements.item`（集まりの `item()` 関数に当たる）を使っていた（`purchase-preview.js` を `namedItem` に直した。画面の写真で気づいた）。直した後、`:e2eTest: 14 件（成功 14、失敗 0）`。
- 既存のテストの変更: `CommandLineTest.migrates`: 表の変更の数を 3 から 4 に直した（番号 4 が足されたため。ほかの期待は同じ）。

## 手順 27: 計算の 95% の規則を 2 つに分ける

- `build.gradle.kts` の `calculationCoverage` を、`element = "PACKAGE"` と `includes`（`bouquet.stockplanning.calculation*`、`bouquet.purchasing.calculation*`）の 2 つの規則にした。各 `LINE` 95%。通る: `./gradlew calculationCoverage`、`BUILD SUCCESSFUL`。
- 規則が実際に効くことの確かめ（`build.gradle.kts` に `tasks.test { filter { excludeTestsMatching(...) } }` を一時的に足し、確かめて元に戻した。元に戻したことは `grep` で確認した）:
  - `bouquet.purchasing.calculation.PurchaseRulesTest` を外す: `Rule violated for package bouquet.purchasing.calculation: lines covered ratio is 0.71, but expected minimum is 0.95`。`BUILD FAILED`。
  - `bouquet.stockplanning.calculation.DisposalRatesTest` を外す: `Rule violated for package bouquet.stockplanning.calculation: lines covered ratio is 0.93, but expected minimum is 0.95`。`BUILD FAILED`。
  - どちらも、割った側のパッケージの名前が出た。元に戻した後は `BUILD SUCCESSFUL`。

## 既存の U1 から U3 のブラウザのテストの変更（手順 31 の `verify` の 1 回目の失敗から）

`./gradlew verify --rerun-tasks` の 1 回目は、`test` 143 件、`integrationTest` 464 件が成功し、`e2eTest` が `163 件（成功 153、失敗 10）` で止まった。失敗は、U4 が設計どおりに画面に足したもの（メニューの「発注」「入荷」、今日の作業の「未入荷」の種類、不足の行の「この不足から発注する」）に、U1 から U3 のテストの期待が合わなかったためである。期待を弱めず、足したものを期待に足した。

- `SharedScreenTest`（メニューの並び）、`StaffAndLogScreenTest`（メニューの並び 2 か所）: 「在庫予定」の次に「発注」「入荷」を足した。
- `StockScreenTest.showsTodayWork`: 種類の並びの 3 番目に「未入荷」（order 30）、4 番目に「期限」を置いた。
- `ForecastScreenTest.choosesPeriod`: 不足の行の文を `! 不足 20本` から `! 不足 20本この不足から発注する` に直した（完全一致のまま）。
- 直した後: `./gradlew e2eTest --tests ForecastScreenTest --tests SharedScreenTest --tests StaffAndLogScreenTest --tests StockScreenTest` は `70 件（成功 70、失敗 0）`。

## 手順 28: 入れ物の確かめ

`docker/test/bouquet-test.sh`: `成功 190、失敗 0`（1 回目で通った。所要 27 分 53 秒）。足した「Unit ③ の版から Unit ④ に上げる」の節（U3 の版を作る、U4 に上げる、発注、入荷、手で `pg_dump`、通常の戻し、完全に戻す 6 手順、上げ直す、`pg_restore`）の確かめがすべて成功した。この節は、U3 の版の `bf35954` を `git archive` で作る。

## 手順 30: 速さの測定（`./gradlew perfTest -Punit=u4 --rerun-tasks` を 3 回）

3 回とも `:perfTest: 4 件（成功 4、失敗 0）`。結果は `build/reports/performance/u4-run1.md` から `u4-run3.md`。測った PC は別の仕事で混んでいた（負荷の平均 15 から 32）。目標は変えていない。詳しくは `code-summary.md`。
最初の 1 回（`--rerun-tasks` なし）は、4 つ目の測定が失敗した。50 人の背景の流れが、ログインを 40 回同時に行って断られたため。測定の作り方の誤りで、背景は U3 と同じく業務の部品を直接呼ぶ形に直した（目標は変えていない）。
