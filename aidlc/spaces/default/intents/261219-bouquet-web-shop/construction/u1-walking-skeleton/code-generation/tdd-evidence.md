# U1 のテストを先に書いた記録

失敗を実際に見た命令と結果、その後に通った結果を、見た順に書く。組み立てが通らないだけの失敗は数えない。1 回の Red に複数の振る舞いをまとめた所は、そのまとまりの数を書く。テストを先に書けなかった所は「先に書けなかったもの」に書く。

## Step 2 業務の日付（BR5.9、NFR15.1）

- 命令: `./gradlew test -Punit=u1`
- Red: 3 件中 3 件が失敗。時計の地域（ロサンゼルス）の日付が返り、指定した日付を使わず、正しくない日付でも例外が出ない（`AssertionFailedError`、`BusinessCalendarTest.java:27、37、44`）。
- Green: 3 件中 3 件が成功。
- 動かし方の確かめ: `-Punit=u9`（合うテストなし）は「動かすテストが 1 件もありません。」で失敗する。`./gradlew calculationCoverage -Punit=u1` は動く。
- ブラウザ: `./gradlew e2eTest -Punit=u1` で、Chromium 161 と WebKit 27.2 が動くことを確かめた（動かし方の確かめのため、Red はない）。

## Step 3 から 5 表の形と権限（NFR3.1、NFR9.3、NFR14.2、BR7.2）

- 命令: `./gradlew integrationTest -Punit=u1`（`DatabaseSchemaTest`、41 件）
- Red 1: 表が 1 つもないため、準備の段階で失敗（`relation "supplier" does not exist`）。
- Red 2: 個々の失敗を見るため、決まりと権限のない表だけを作って動かした。権限の 6 件（`expected: "42501" but was: "null"`。`UPDATE operation_entry`、`DELETE FROM stock_change` など）、範囲と重なりの 25 件（`23` で始まる番号を期待したが `null`）、「コードにある変更が済んでいなければ起動しない」（例外が出ない）が失敗した。つなぎの本数と待つ時間の 2 件は、出力を途中で切って見たため、失敗の表示を見ていない。
- Green: 41 件中 41 件が成功。

## Step 4 同時の数、Step 6 の前に要る共通の形（BR1.1、NFR4.2、NFR7.2、NFR15.2）

- 命令: `./gradlew test -Punit=u1`（`ConcurrencyLimitTest`、`InputNormalizerTest`、`SharedTypesTest`。まとめて書いた）
- Red: 上限を超えても動いてしまう、全角の空白と英数字がそのまま返る（`but was: " ｂａ－００１ "`）、整数でないものに値が返る、日付と金額が日本語の形にならない、番号が作った順に並ばない、秘密の値が文字に出る、で失敗。「処理が失敗しても空きを戻す」は、骨組みの段階から通っていた。
- Green: 25 件中 25 件が成功。

## Step 6、7 まとめての確定と、基本情報・在庫の読み書き（NFR7.1、NFR7.2、NFR8.1、BR1.4、BR1.5、BR1.8、BR3.14）

命令はどれも `./gradlew integrationTest -Punit=u1 --tests '<名前>'`。

- `TransactionsTest` の Red: 6 件中 5 件が失敗。断った変更と例外の前の変更が残る（期待 `DONE`、実際 `DONE, FAILED, REFUSED`）、読み取りの途中でほかの人の変更が見える（実際 `BEFORE, LATER`）など。「大きなまとまりの中からの読み取り」は、骨組みの段階から通っていた。Green: 6 件が成功。
- `CatalogStoreTest` の Red: 5 件中 5 件が失敗。版が違っても変えたことになる、同じコードを何人でも登録できる、一覧が空、単品を押さえない。Green: 5 件が成功。
- `StockStoreTest` の Red: 3 件中 3 件が失敗。今日以降の予定と残りのある入荷分が読めない、問い合わせの名前と時間が届かない。Green: 3 件が成功。

## Step 9 担当者とログイン（AC2.2.1 から AC2.2.3、AC2.3.5、BR3、NFR4.1、NFR5）

- 命令: `./gradlew integrationTest -Punit=u1 --tests '*AccountsTest'`
- Red: 17 件中 17 件が失敗。何を頼んでも決まった断りか、決まった 4 文字のパスワードを返す骨組みに対する失敗（`Expected size: 16 but was: 4`、`Expected size: 4 but was: 0` など）。
- 途中: 14 件が成功、3 件が失敗。テストのパスワードが 11 文字で、12 文字以上の決まりに断られた。テストのデータの誤りなので、データを直した。
- Green: 17 件中 17 件が成功。
- 強さの測定: `./gradlew perfTest --tests '*PasswordTime*'`。繰り返し 4 回では中央 89 ミリ秒で、下限の 100 ミリ秒に届かず失敗。7 回にして中央 206 ミリ秒、最大 258 ミリ秒で成功。

## Step 11 操作の記録（US9.1、BR7、BR1.7）

- 命令: `./gradlew integrationTest -Punit=u1 --tests '*OperationLogTest'`
- Red: 4 件中 4 件が失敗。記録が 1 件も残らない（`Expected size: 21 but was: 0`）、まとまりの外でも呼べる、記録を残せなくてもパスワードが変わる（`Expecting code to raise a throwable`）。
- Green: 4 件が成功。この時点の全部は、小さなテスト 25 件、つないだテスト 76 件が成功。

## Step 13 基本情報の登録、変更、一覧（US1.1、US1.2、US1.3、BR1、BR2、NFR8.1）

- 命令: `./gradlew integrationTest -Punit=u1 --tests '*CatalogTest'`
- Red: 14 件中 14 件が失敗。決まった断りと空の一覧だけを返す骨組みに対する失敗（`断られた結果の値を使おうとしました: stub`、`expected: "duplicate-code" but was: "stub"`、`Expected size: 50 but was: 0` など）。
- Green: 14 件が成功（`--tests '*Catalog*'` で、読み書きの 5 件と合わせて 19 件が成功）。

## Step 15 日別の在庫予定の計算（US3.2 の AC3.2.1、BR5）

- 期待する数は、もとの資料の在庫予定表を見て書き写した。6 日分のすべての数が、`functional-spec.md` の表とも同じだった。
- 命令: `./gradlew test -Punit=u1 --tests 'bouquet.stockplanning.*'`
- Red: 10 件中 10 件が失敗（空の並びと 0 を返す骨組みに対する失敗。`expected: 20 but was: 0`、`Expected size: 90 but was: 0` など）。
- Green: `./gradlew test calculationCoverage -Punit=u1` で、小さなテスト 35 件が成功し、計算の行 95% の検査も通った。

## Step 17、18 入荷分、予定、在庫予定と、確認用のデータ（US3.2、AC3.2.2、BR4、BR6、NFR1.3、NFR7.2）

- 命令: `./gradlew integrationTest -Punit=u1 --tests '*StockPlanningTest' --tests '*CheckDataTest'`
- Red: 15 件中 15 件が失敗。決まった断りと空の並びだけを返す骨組みに対する失敗（`expected: "future-arrival-date" but was: "stub"`、`expected: "real-data-exists" but was: "stub"` など）。Step 6 の残りだった「4 回で読むこと」と「大きなまとまりの中からの読み取り」も、ここで失敗を見た。
- Green: 全部を動かし、小さなテスト 35 件、つないだテスト 105 件が成功。もとの資料の表は、保存した値を通した在庫予定でも、6 日分のすべての数が一致した。

## Step 20、21 関門と入口（NFR3.1 から NFR3.6、NFR5.2、NFR6.1、NFR10.3、BR3.9）

- 命令: `./gradlew integrationTest -Punit=u1 --tests 'bouquet.staffweb.*'`
- Red: 28 件中 28 件が失敗。入口がなく、Spring Security の既定の画面が答えるため（違う宛先で `expected: 400 but was: 200`、1 MB を超える送信で `expected: 413 but was: 302`、`JSESSIONID` が作られる、守りのヘッダーが `but was: ""`、進む先が `expected: "/basic-info/products" but was: "/login?error"`、合言葉なしで `expected: 403 but was: 401` など）。
- 途中: 26 件が成功、2 件が失敗。ログアウトの後に送った操作が、ログインの画面ではなく合言葉の断りになった（`expected: "/login" but was: ""`）。ログインの値も合言葉もない操作には、ログインを求めるように直した。もう 1 件は、合言葉を受け取る前に送っていたテストの順番の誤りで、画面を開いてから送る順に直した。
- Green: 28 件が成功。

## Step 22 部品の頼り方と、画面の書き方（NFR3.4、NFR3.5）

- 命令: `./gradlew test -Punit=u1 --tests '*ArchitectureTest'`
- 5 件は、書いたときから通った。すでにあるコードの形を守るためのテストで、失敗は見ていない。この時点の小さなテストは 40 件が成功。

## Step 23 動作の記録（NFR4.2、NFR10.1、NFR10.2、NFR10.4 から NFR10.6）

- 命令: `./gradlew integrationTest -Punit=u1 --tests 'bouquet.staffweb.*'`
- Red: `OperationalLogTest` の 6 件中 6 件が失敗（記録のファイルがないため `Expected size: 1 but was: 0`。30 日を過ぎたファイルも残ったまま）。初めに書いた 4 件のうち 1 件は、準備の SQL の誤りで失敗していたため、直してから失敗を見直した。
- 途中: 3 件が失敗。ない画面の場所の文字が、Spring の記録（`No mapping for GET /himitsu-page`）から漏れていた。200 日前のファイルが Logback の片付けで消えなかった（起動のときに消す処理を足した）。残りの 1 件は、準備のときのログインが期限で終わる行を、期待に入れていなかったテストの誤り。
- 続けて足した Red: 長さを示さない 1 MB を超える送信（`expected: 413 but was: 500`）と、読み取れない形の送信（`expected: 400 but was: 500`）。
- Green: 全部を動かし、小さなテスト 40 件、つないだテスト 140 件が成功。

## Step 24 命令の受け口（AC2.3.5、BR3.11、BR3.12、BR6、NFR4.2）

- 命令: `./gradlew integrationTest -Punit=u1 --tests '*CommandLineTest'`
- Red: 9 件中 9 件が失敗。いつも 0 で終わり、何もしない骨組みに対する失敗（`expected: 2 but was: 0`、表がないなど）。
- 途中: 5 件が失敗。表を変えるときのつなぎが 2 本では足りず、変更の後の処理が待ち続けて失敗していた（`SQLTransientConnectionException`）。5 本にした。1 件は、テストの準備の SQL が重なりの決まりに合わない誤り。
- Green: 9 件が成功。

## Step 25 画面のテスト（US1.1 から US1.3、US2.2、US3.2、NFR1.5、NFR11、NFR12、NFR15.2）

- 命令: `./gradlew e2eTest -Punit=u1 --continue`
- Red: 63 件（Chromium と WebKit で同じものを動かす）のうち 60 件が失敗。多くは、まだないフォーム、一覧の列、在庫予定の画面を待って時間切れ（`waiting for getByTestId("itemCode")` など）。確認用のデータを使うものは、テストの準備の誤り（ふだんの使い手では `DELETE` が許されない）で、画面の前で失敗していた。
- 初めから通った 3 件: ブラウザの起動（前の手順で作った）、確認用の日付の帯と「本文へ移る」（Chromium。Step 21 で作った最小の枠が満たしていた）。

## Step 26 画面の Green と Refactor

- 途中: 63 件中 2 件が失敗（キーボードだけの操作。Chromium と WebKit）。テストの誤りが 2 つあった。初めの位置を待たずに文字を打っていた。選択肢を日本語の文字入力で選ぼうとしていたが、文字入力では選択肢は動かない。初めの文字のキーで選ぶ形に直した。
- 同じテストが、コードの誤りも見つけた。期間を切り替えた場所に、空の `columns=` が付いていた（`waiting for navigation to "**/forecast?days=30"` に対して `?days=30&columns=`）。付けない形に直した。
- Refactor: 画面の写真を目で見て、誤りのまとめに並ぶ文だけではどの欄か分からないことに気づき、欄の名前を前に付けた。このコードは、確かめる文をテストに足すのと同じ時に書いたため、失敗は見ていない。
- Green: `./gradlew test integrationTest e2eTest -Punit=u1` で、40 件、149 件、63 件がすべて成功。初めの表示の量は、S8 が 13,755 バイト、S3-1（90 日）が 13,118 バイト。

## Step 27、28 入れ物と `./bouquet`（NFR4.3、NFR6.1、NFR9.1、NFR9.3、NFR14）

- 命令: `docker/test/bouquet-test.sh`。今のコードの写しを、別の名前（bouquet-pure-trial）の入れ物と置き場所で動かし、終わると消す。
- Red: 65 件中 54 件が失敗（`./bouquet` がないため）。残りの 11 件は「出さない」「止めない」の形の確かめで、何もなくても成り立つ。
- 途中 1: 18 件が失敗。多くは 1 つの誤りで、全角の文字のすぐ前の変数が、名前の続きと読まれていた（`APP_VERSION: 未割り当ての変数です`）。番号の重なりの 3 件は、テストの道具が番号を押さえ終える前に進んでいた誤り。
- 途中 2: 5 件が失敗。起動できなかった版が「残す 3 個」に数えられ、戻したい前の版が消えていた（`版 second はありません。残っている版: third broken fourth`）。起動できなかった版は、前の版に戻した後に消すように直した。
- Green: 73 件が成功。表の変更を 1 つ足した試しの版に上げ、前の版に戻し、失敗する変更では前の版で動き続け、写しから表まで戻せた。
- この後に、止めて起動し直してもログインと確認用のデータが残ること（NFR9.1）の 4 件を足した。前から満たしていたもので、失敗は見ていない。

## Step 31 速さの測定（NFR1.1 から NFR1.4、NFR2）

- 命令: `./gradlew perfTest -Punit=u1`
- 1 回目: 規模のデータの件数が 2 件多く、準備で止まった（`operation_entry の件数が予定と違います: 100002件`）。パスワードの確かめも 480 ミリ秒で、範囲（100 から 300）を外れた。
- 2 回目: ログインの 95% が 5,282 ミリ秒で、目標の 2 秒を超えた。行の割合を測る JaCoCo の仕掛けが測定にも入り、同時の処理が同じ場所に書き込んで遅くなっていた（4 つ同時で 1 回 1,800 ミリ秒。外すと 200 ミリ秒）。本番にはないものなので、測定から外した。目標と、パスワードの強さは変えていない。
- 3 回目: すべて成功。ログインの 95% は 739 ミリ秒。この後に、10 人が始まりをそろえてログインする測り方を足し、95% は 691 ミリ秒だった。

## Step 32 全部の確かめ

- 命令: `./gradlew verify`。成功。小さなテスト 40 件、つないだテスト 149 件、ブラウザのテスト 63 件がすべて成功し、飛ばしたものはない。行の割合は全体 93.6%（2,691 行のうち 2,520 行）で、計算の部分は 100%（54 行）。`docker/test/bouquet-test.sh` の最後の結果は 77 件が成功。

## 先に失敗を見られなかったもの

- 部品の頼り方のテスト（Step 22）は、すでにある形を守るもので、書いたときから通った。
- 商品の読み書き、登録した後に進むページの計算、フォームの選択肢の読み取りは、画面の手順で確かめるつもりで、それだけの失敗するテストより先に書いた。後の画面のテストで通している。
- 起動できない理由を動作の記録に残す項目（`error.reason`）は、命令の失敗の原因を調べる中で足し、専用のテストを先に書いていない。
- 誤りのまとめに付けた欄の名前（Step 26）と、止めて起動し直しても残ることの 4 件（Step 27）は、失敗を見ていない。
- 自動の確認の `.github/workflows/verify.yml` は、push していないため、GitHub の上では動かしていない。書き方の検査（actionlint）だけを行った。
