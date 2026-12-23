# U4 のコードの計画

## Summary

- Builds: 発注の記録、不足から発注を始める、発注の一覧と取り消し、入荷の記録、入荷予定日の変更、発注の前の余りと廃棄の見込み（US4.7）、今日の作業に未入荷の知らせと今日の入荷予定の件数、不足の行の「この不足から発注する」
- Touches: `src/` の purchasing（新しい部品。`calculation` の保存を知らない計算を含む）、staffweb と画面（S4、S5、S2、S3-1）、操作の種類 4 つ、動作の記録の出来事 3 つ、動いているかの確かめ（`HealthProbe`）、表の変更 1 つ（番号 4）、`build.gradle.kts`（`calculationCoverage` の規則）、`docker/test/`、`docs/operations.md`、`contract-summary.md` に追加
- Tests: 約 140 件を足す（小さなテスト約 45、本物の PostgreSQL とつないだテスト約 70、ブラウザを動かすテスト約 25）。速さの測定 8 場面。失敗するテストを先に書く
- Adds: なし。新しい表 2 つ（`purchase_order`、`purchase_number_counter`）は、機能の設計（`entities.md`）と NFR の設計（`nfr-design/`）が求めたもので、名前と理由を Step 4 に挙げる。要件にない設計者の仮置きは 3 つの値だけで、`## Assumptions` に書く

もと: 同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/`（見直し後の版）、`contract-summary.md`（K1、K4、K5、K6、K10、K11）、`unit-of-work-story-map.md`。

## 承認すると、この PC に入るもの

新しく取り込む部品はない。テスト用の入れ物とブラウザは、Unit ① で入れたものを使う。`docker/test/bouquet-test.sh` は、U3 のコミット `bf35954` を `git archive` で取り出して、捨てる場所に U3 の版を作る（Git の履歴にある。ネットワークの新しい取り込みはない）。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| 発注の 4 つの書き込みが、U1 の同時の門（`runChangingStock`、8 件、待ち 5 秒）を通ること。通らないと、U3 との同時の数の守りが破れる | 4 つの書き込みは、すべて `runChangingStock` で始める。`runInOneTransaction` を直接使わない。門の `BusyException` は U4 の入口が受け、`lock-timeout`（原因 gate）に写す。呼び出しのテストと ArchUnit で守る | 15、23 |
| U1 の単品の押さえが自分で `lock_timeout` を設定するか（実物の確かめでは「しない」） | 接続の初期設定の 5 秒がそのまま効く。ロックを 6 秒保つ操作を割り込ませて、5 秒で `lock-timeout`（原因 lock）になることを試験で確かめる | 15 |
| U1 のリクエストの記録がクエリを残すか（`RequestFacts.begin` は残す） | 前の不足のクエリ（単品コード、日付、本数だけ）が記録に出ても許す。4 KB 以内に絞る。結果の画面に外へのリンクを置かない | 17、25 |
| U2 の仕入先の停止、削除が、単品より先に仕入先の行を押さえないか（押さえる順） | 順が逆なら、行き詰まりは `lock-timeout`（原因 deadlock）として戻る。U2 の実装を読み、逆の順があれば、`code-summary.md` に書き、本人に相談する | 1、15 |
| 仮の値 3 つ（本数の上限 100000 本、発注番号の形と P999999、入荷予定日の上限 今日 + 90 日）と、待ち、時間、SLO の見積もり | 1 か所の定数（`PurchaseLimits`）で持つ。事業責任者に確かめる前の値として進み、確かめた結果を `code-summary.md` に残す。上限の数は Java にだけ置き、表の制約には入れない | 1、6、7 |
| NFR7.10 の断りの基準（95% が 3 秒、全件 4 秒）は、前の不足の読み取りを含む最悪の見積もりで超えうる | 典型の条件で測る。測って合わなければ、基準を変えずに本人に相談する。結果をファイルに残す | 15、30 |
| `calculationCoverage` が、2 つのパッケージを合算して見る | 規則を 2 つに分け（`element = "PACKAGE"`、`includes`）、片方を外して失敗することを確かめる | 27 |
| `container` の時間 | 最初の U4 の push で記録する。12 分を超えたら版の作成を共有し、15 分を超えたら本人に相談する | 28、31 |
| 戻した後の U3 の版が、番号 4 の表のままで起動するか | `DatabaseMigration` の `*:future` の確認と、入れ物の段の起動で確かめる | 28 |

## 作り方の決まり

- Unit ① から ③ の決まり（パッケージ、`data-testid`、1 つの振る舞いごとに、失敗するテスト、通すコード、整える）を守る。
- Unit ① から ③ のテストは、通したままにする。業務の決まりが変わったために直すテストは、どれをなぜ直したかを `tdd-evidence.md`（この計画と同じ場所）に書く。期待を緩めるためには直さない。
- 失敗を見た結果と、通った結果を、手順ごとに `tdd-evidence.md` に残す。
- 保存を知らない計算の部分（`purchasing/calculation`）は、保存、画面、時計の部品を使わない（ArchUnit が守る）。日付は引数で受ける。
- 4 つの書き込みは `runChangingStock` で始める。押さえる順は、単品、（仕入先の行。`markUsed`）、発注、数え場所。入荷の順は、単品、発注の押さえと確かめ（更新しない）、`receiveLot`、発注の 1 回の更新、`removePlannedArrival`。
- 接続の設定（主の組 20 本、接続待ち 5 秒、`lock_timeout` 5 秒、`statement_timeout` 10 秒）と門の値は、U1 のまま変えない。U4 の都合で変える必要が出たら、本人に相談する。
- 測っている最中の目標を、通すために変えない（性能、行の割合、時間）。

## 手順

### 土台

- [x] Step 1: 実物の確かめ。`contract-summary.md` の K1、K4（`markUsed`）、K5（`putPlannedArrival`、`removePlannedArrival`、`receiveLot`）、K6（`listShortages`、`simulate`）、K10、K11 の形と、コードの実物（`Transactions.runChangingStock`、`ConnectionPools`、`HealthProbe`、`RequestFacts`、U2 の仕入先の停止、削除の押さえる順）を読み、`code-summary.md` に結果を書く。足りない名前は `contract-summary.md` に書き足す（今ある名前と意味は変えない）。仮の値 3 つの確認の状況を書く。後の手順で使う骨組み（`bouquet.purchasing` と `bouquet.purchasing.calculation` のパッケージ、`PurchaseLimits` の定数）を置く。（BR27.4、NFR7.14、NFR7.12、NFR6.4）
- [x] Step 2: `u4` の印（`@Tag("u4")`）を付けたテストが、小さなテスト、つないだテスト、ブラウザのテスト、速さの測定のそれぞれで 1 件動くことを確かめ、`unit-test-instructions.md` の命令を使えるようにする。（NFR13.6）

### 表と保存（データの形）

- [x] Step 3: Red。U1 から U3 の表とデータに番号 4 の変更を当てられること、2 回続けても変わらないこと、`purchase_order` の制約が働くこと（状態の 3 つ以外を断る、`received` のときだけ入荷した日、本数、入荷分の番号の 3 つがすべて入り、それ以外では 3 つとも空であること、1 つか 2 つだけ入った行が断られること、発注番号の形 `^P[0-9]{6}$`、本数が 1 以上、送信ごとの番号が空文字でないこと）、送信ごとの番号の 2 つが空でないものだけ一意であること、索引が使われること（実行の計画）、`bouquet_app` の権限（`purchase_order` は SELECT、INSERT、UPDATE。数え場所は SELECT、UPDATE。DELETE がない）、数え場所の最初の値（残っている `planned_arrival` と `stock_lot.purchase_number` の最大。形に合わない `P-1` があっても変換が失敗しない。何もなければ 0）のテストを書く。（NFR3.18、NFR2.11、NFR7.11、NFR7.13、NFR14.7）
- [x] Step 4: Green。`V4` の変更を書く。今ある列、表は変えない。
  - `purchase_order`（発注。BR21、BR23、BR24、BR25、entities の PurchaseOrder）: `purchase_number`（主キー、`COLLATE "C"`、形の制約）、`item_code`、`supplier_id`、`supplier_name`、`supplier_contact`、`purchase_unit`（控え。BR21.5）、`required_quantity`、`ordered_quantity`、`ordered_date`、`expected_arrival_date`、`status`（pending、received、cancelled）、`received_date`、`received_quantity`、`lot_id`（入荷したときだけ。両方向の制約。NFR3.18）、`submission_key`、`receive_submission_key`（NULL でもよい。長さ 100 まで。BR21.10、BR24.3）、`version`、`created_by`、`updated_by`、`updated_at`（BR27.2、BR27.3）。数の上限（100000、90 日）は、表に入れず Java にだけ置く。
  - `purchase_order` の索引（NFR2.11）: `(status, purchase_number DESC)`（状態で絞った一覧）、`(status, expected_arrival_date, purchase_number)`（S2 の未入荷と今日の入荷予定の件数）、`(item_code, status)`（同じ単品の発注の一覧。BR21.8）、`submission_key` と `receive_submission_key` の `WHERE … IS NOT NULL` の一意の索引（NFR7.11）。
  - `purchase_number_counter`（発注番号の数え場所。BR21.6、NFR7.13）: 1 行だけ（`id` と `last_number`。1 行以外を断る制約）。最初の値は、残っている `planned_arrival` と `stock_lot.purchase_number` の、`^P[0-9]{6}$` の形のものの最大の数（なければ 0）。数への変換は、`CASE` で形を絞った後に行う。
  - 権限（NFR3.18、NFR14.7）: `bouquet_app` に、`purchase_order` の SELECT、INSERT、UPDATE と、数え場所の SELECT、UPDATE。DELETE は付けない。
- [x] Step 5: Refactor。名前、制約の書き方、権限の書き方を U1 から U3 の変更とそろえる。

### 読み書き

- [x] Step 6: Red、Green、Refactor。保存を知らない計算（`purchasing/calculation`）。切り上げた本数と、本数の倍数、最小、上限の確かめ（上限を超える切り上げのときは、入れられる最大の必要な本数を示す）、入荷予定日の最短と上限の確かめ（リードタイムが 90 日を超える単品は最短の日にそろえる）、入荷した日の範囲、状態の決め（入荷待ち、未入荷、入荷済み、取り消し）、余りと入荷の差、発注番号の形と P999999 の次、送信ごとの番号の形（32 桁の 16 進数、空文字は断る）、入荷した日の期限切れの案内の判定、`PurchaseLimits` の仮の値の定数。境目を含める。`calculation` の行の通過を 95% 以上にする。（BR21.1 から BR21.4、BR21.6、BR21.9、BR23.1、BR24.1、BR24.2、BR24.5、BR24.7、BR25.1、BR28.1、NFR13.6）
- [x] Step 7: Red、Green、Refactor。発注の保存（`PurchaseStore`）。発注の追加（控え、送信ごとの番号）、発注番号の読み取り、一覧（発注番号の新しい順、50 件ずつ、直前の最後の番号より小さいものを読む形、状態の絞り込み、「未入荷」は pending で入荷予定日が今日より前）、同じ単品の入荷待ちと未入荷の一覧、行を押さえて読む（`FOR UPDATE`。更新しない）、版つきの更新（版が違えば 0 行）、入荷の更新（状態、入荷した日、本数、入荷分の番号、送信ごとの番号を 1 回で。条件は `status = 'pending' AND version = ?`）、送信ごとの番号の検索、S2 の未入荷と今日の入荷予定の件数の数え上げ。（BR21.5、BR21.8、BR23.1、BR23.2、BR24.4、BR26.1、BR26.2、BR27.2、NFR1.16、NFR1.21、NFR2.11）
- [x] Step 8: Red、Green、Refactor。数え場所。1 回の更新で次の番号を取ること（`GREATEST(last_number, 発注の表の最大の番号の数 + …) + 1`。最大の番号は主キーの索引の端から 1 行）、控えから戻した後に、すでに使った番号を重ねないこと、取り消した番号を再び使わないこと、P999999 を超えるときに取引ごと戻して断ること、10 人 × 20 回の同時の記録で重複が 0 であること。（BR21.6、NFR7.13、NFR2.12）

### 業務の処理（4 つの書き込みは `runChangingStock` で始める）

- [x] Step 9: Red と Green。発注の記録。1 つの取引の順（単品を押さえる、停止中の確かめ、`markUsed`（単品と仕入先）、数え場所、発注の追加、`putPlannedArrival`、操作の記録）、控えを残すこと、入荷予定が加わること、仕入先へ送らないこと、途中の各段で失敗させると全部戻ること（テストの差し込みの口）、停止中の単品は不足があるときだけ記録できること。（US4.1、US1.4 の AC1.4.4、BR21.1 から BR21.9、BR22.1、BR22.4、BR27.4、NFR7.9）
- [x] Step 10: Red と Green。発注の送信ごとの番号。同じ番号の 2 回目は何も増やさず 1 回目の内容を返すこと（duplicate-submission）、同時の 2 つは片方だけが通ること、同じ番号で中身が違えば断ること、番号は残して消さないこと。重複の確かめは、前の不足の読み取りと単品の押さえの前に 1 回の読み取りで行う。（BR21.10、NFR7.11、NFR3.19）
- [x] Step 11: Red と Green。取り消し。入荷待ちと未入荷だけ取り消せること、入荷済みと取り消し済みの断り、版が違えば何も変えずに changed-by-other、`removePlannedArrival` と状態の更新が 1 つの取引であること、各段の失敗で全部戻ること、2 人の同時の取り消しで片方だけが効くこと。（US4.3、BR23.4、BR23.5、BR27.2、NFR7.9、NFR8.6）
- [x] Step 12: Red と Green。入荷の記録。入荷の順（単品を押さえる、発注を押さえて確かめる（更新しない）、`receiveLot`、発注の 1 回の更新、`removePlannedArrival`、操作の記録）、入荷分と増減が 1 件ずつできること、期限が入荷日と品質維持可能日数から決まること、入荷した日と本数の範囲、各段の失敗で全部戻ること、更新が表の制約（received の両方向）を満たすこと、予定との差が返ること。（US4.4、BR24.1、BR24.2、BR24.4、BR24.7、NFR7.9、NFR3.18）
- [x] Step 13: Red と Green。入荷を 1 回だけにすること。同じ発注に 50 回同時に送って入荷分が 1 件だけであること、残りが入荷済みか changed-by-other の断りになること、同じ送信ごとの番号の再送は 1 回目の結果を返すこと（duplicate-submission）、別の番号の 2 回目は「入荷済みです」、同じ番号が別の発注にあれば断ること、断りは 95% が 3 秒以内で全件 4 秒以内（典型の条件で測る。要求を送ってから応答を受けるまで）。（BR24.3、BR24.4、NFR7.10、NFR7.11、NFR3.19）
- [x] Step 14: Red と Green。入荷予定日の変更。入荷待ちは今日 + リードタイム以降、未入荷は今日以降、どちらも上限まで、入荷予定が同じ番号で置き換わること、未入荷が入荷待ちに戻ること、版が違えば断ること、各段の失敗で全部戻ること。（US4.5、BR25.1、BR25.3、BR27.2、NFR7.9）
- [x] Step 15: Red と Green。同時の門とロック待ちと押さえる順。4 つの書き込みが `runChangingStock` で始まること（`runInOneTransaction` を直接呼ぶ箇所がないことを、呼び出しのテストと ArchUnit で確かめる）、門を使い切らせる（8 件を 6 秒保つ操作で埋め、9 件目が 5 秒で `lock-timeout`（原因 gate）になり何も変わらない。門を通らないログインと読み取りは影響を受けない）、ロックを 6 秒保つ操作を割り込ませて 5 秒で `lock-timeout`（原因 lock）になること、同じ単品に 10 人 × 20 回で `lock-timeout` が 0 件であること、同じ単品に 4 種類の操作を 10 本の流れで各 50 回（合計 200 件）送って行き詰まりが 0、途中までの変更が 0 であること、入荷の取引の各段で表の制約を満たすこと。`BusyException` を `lock-timeout`（原因 gate）に写し、画面は「ほかの操作が続いています。もう一度試してください。」で入力を残す。U2 の押さえる順を確かめた結果を書く。（BR27.2、NFR7.9、NFR7.12、NFR7.14）
- [x] Step 16: Red と Green。余りと廃棄の見込み、取り消しと日付変更の影響。余りは入力だけで決まること、`simulate` を 1 回呼ぶこと（記録前の仮の入荷予定の追加。取り消しは `removeArrivals`。日付変更は `removeArrivals` と `putArrivals`）、何も保存しないこと、廃棄が増えても記録できること、`simulate` の失敗は見込みだけ「読み込めませんでした」で記録は止めないこと、文の時間切れ 1.5 秒。（US4.7、BR23.4、BR25.2、BR28.1 から BR28.4、NFR1.18、NFR1.20）
- [x] Step 17: Red と Green。入荷の前後の不足の比べ。前の不足を、入荷の取引の前に 1 回読むこと、確定の応答のリダイレクトのクエリで運ぶ形（単品コードと、日付と本数の組。1 組 16 文字まで、90 組まで、全長 4 KB まで）、結果の画面が後の不足を読んで、新しく生じた不足と増えた不足を示すこと、クエリがない、形が外れている、単品コードが違う、読み取りの失敗では「比べられません」と示し `purchase.compare-skipped` を出し確定に影響しないこと、確定の答えが後の不足の読み取りを待たないこと、もとからあった不足を新しいとして示さないこと。（BR24.5、NFR1.23、NFR4.9）
- [x] Step 18: Red と Green。不足から発注を始める初めの値（単品、不足の本数、不足の日）、間に合わない不足では最短の日を入れて間に合わないことを示すこと、同じ単品の入荷待ちと未入荷の一覧を出すこと（記録は止めない）。（US4.2、BR21.8、BR22.2、BR22.3）
- [x] Step 19: Refactor。4 つの書き込みに共通の処理（入口の確かめ、門と取引、操作の記録、`BusyException` の写し）を整える。名前と文言をそろえる。

### 入口

- [x] Step 20: Red。S4、S5、見込み、確かめの画面のすべての入口が、ログインなしと得意先の ID で使えず、どの社内の担当者でも使えることのテストを書く。本数、日付、状態、送信ごとの番号（必須、32 桁の 16 進数、空文字は断る。確認用のデータの投入だけ空を許す）の範囲外と型違いの送信が拒まれること、形を変えた POST（入荷済みへの入荷、入荷待ちなのに入荷日が入る、など）が状態の決まりを破れないことを含める。（BR27.1、NFR3.16、NFR3.17、NFR3.18、NFR3.19）
- [x] Step 21: Red と Green。操作の種類の名前 4 つ（発注の記録、発注の取り消し、入荷の記録、入荷予定日の変更）を `registerOperationKind` で登録すること、動作の記録の出来事（`purchase.rejected`（操作の種類、理由 invalid-input、changed-by-other、duplicate-submission、lock-timeout。lock-timeout には原因 lock、connection、gate、deadlock と待った時間）、`purchase.duplicate-submission`、`purchase.compare-skipped`）、取引が途中で失敗したときの段の名前と例外の種類。担当者の氏名、パスワード、電話番号、仕入先の連絡先を出さないこと。（BR27.3、NFR4.9、NFR10.12、NFR10.13、NFR10.14）
- [x] Step 22: Red と Green。今日の作業の種類。未入荷の知らせ（order 30。10 件まで、全部の数、入荷予定日の古い順、同じ日は発注番号の順）と今日の入荷予定の件数を K10 で登録し、自分で 1 回の問い合わせを行い（K6 を呼ばない）、文の時間切れ 1.5 秒、1 つの失敗でほかの種類が出ること（`todo.source-failed` の種類「未入荷」「発注の見込み」）。K11 の `registerScreenAction` で、S2 と S3-1 の不足の行に「この不足から発注する」、S3-1 の見出しの下に「発注する」を足す。（US3.4 の AC3.4.4 と AC3.4.5、BR26.1 から BR26.3、NFR1.21、NFR2.13、NFR10.13）
- [x] Step 23: Red と Green。動いているかの確かめの拡張（`HealthProbe`）。更新と、発注の表と数え場所の表の読み取り（各 `LIMIT 1`）を 1 つの文にまとめ、文の時間切れ 1 秒が全体の上限になること、読めなければ U1 の失敗の答えを返すこと、失敗したときだけ 3 つの読み取りを 1 つずつ試して `health.failed` に `probe` を付けること、U4 の表の欠けで `/health/ready` が失敗すること（意図した判断）。ArchUnit の規則も足す（`calculation` は保存と画面に頼らない。`stockplanning`、`catalog`、`operationlog` は `purchasing` に頼らない。`purchasing` は外へ送る部品（HTTP の呼び出し、メール）に頼らない。今日の作業の部品は `purchasing` から頼られない。パッケージの輪がない。`runInOneTransaction` を直接呼ばない）。（NFR10.15、NFR6.4、NFR7.14）

### 画面

- [x] Step 24: Red。S4（発注の記録、一覧、状態の絞り込み、取り消しの確かめ、余りと廃棄の見込み）、S5（入荷、入荷予定日の変更、期限切れの案内の確かめ、結果の画面の新しい不足と「比べられません」）、S2（未入荷と件数）、不足の行の「この不足から発注する」のテストを、Chromium と WebKit で書く。確かめの小窓のキーボード（Tab の順、閉じ込め、Esc）、JavaScript なしの確かめの画面、axe（状態の文字と記号、間に合わない発注の記号）、幅 768 と 1,280（一覧は 6 列で横に動かさない）、日本時間の日付の固定を含める。（US4.1 から US4.5、US4.7、US3.4、NFR11.8、NFR11.9、NFR12.5、NFR15.5）
- [x] Step 25: Green。Thymeleaf の画面（S4、S5、結果の画面）、CSS、短い JavaScript（U2 の小窓の部品を使う。見込みの問い合わせは入力が止まって 0.4 秒後に 1 回、最新の返りだけ使う）、コントローラ（`PurchaseController`、`ReceiptController` の想定）を作る。結果の画面に外へのリンクを置かない。`data-testid` を付ける。
- [x] Step 26: Refactor。画面の共通の部品を整える。作った画面を自分で開いて見て、直す。

### 動かす場所、測定、文書

- [x] Step 27: `build.gradle.kts` の `calculationCoverage` の規則を、`stockplanning/calculation` と `purchasing/calculation` の 2 つに分ける（各 `rule` に `element = "PACKAGE"` と `includes`。`bouquet.stockplanning.calculation*`、`bouquet.purchasing.calculation*`。各 95%。または対象ごとに別のタスク）。基準は変えない。片方の対象のクラスを一時的にテストから外して規則が実際に失敗し、割った側の名前が出ることを、両方の対象で 1 回ずつ確かめ、結果を `tdd-evidence.md` に残して元に戻す（この確かめが終わるまで、この手順を終わりにしない）。（NFR13.6）
- [x] Step 28: `docker/test/bouquet-test.sh` に、`UNIT3=bf35954` と、U3 の版から U4 に上げる確かめを足す（`infrastructure-design/cicd-pipeline.md` の手順 1 から 9）。U3 の版を作る、U4 に上げる（写しが 1 つ増える、数え場所の最初の値、権限、`/health/ready`）、発注を入れる、入荷する、手で `pg_dump`、通常の戻し（U3 の版が番号 4 の表のままで起動する）、完全に戻す 6 手順（U4 が置いた入荷予定が残らない）、上げ直す（番号が入荷予定と入荷分に重ならない）、`pg_restore` の後の 1 対 1 の確かめ（アプリを止めてから）。画面の送信（S4、S5）の道具は、Step 25 で決まる入口に合わせる。最初の U4 の push の `container` の時間を記録する。（NFR14.7、NFR9.10）
- [x] Step 29: `docs/operations.md` に、発注と入荷の画面の使い方、二重の送信と「ほかの操作が続いています。もう一度試してください。」の出方、足した出来事（`purchase.rejected`、`purchase.duplicate-submission`、`purchase.compare-skipped`）の数え方、発注番号の使用量の見方（SQL 1 行）、U3 の版に戻したときに変わること、発注の表まで完全に戻す手順（6 手順と、失われるものと番号の再使用の限り）を書く。（NFR14.7、NFR9.10、NFR10.12）
- [x] Step 30: `ScaleData` に発注を足し（1 年分およそ 36,500 件、入荷待ちと未入荷が 100 件と 300 件の 2 つの規模）、S4 の一覧と絞り込み、発注の記録、見込み、入荷の確定、取り消しと日付変更の確かめ、S2 の未入荷を、50 人の負荷の中でも測り、結果をファイルに残す。超えたら直し、目標は変えない。**目標内になるまで、この手順を終わりにしない。**（NFR1.16 から NFR1.22、NFR2.10、NFR2.11）
- [x] Step 31: `./gradlew verify` と `docker/test/bouquet-test.sh` を通し、`tdd-evidence.md`、`code-summary.md`（実物の確かめの結果、仮の値の確認の状況、`container` の時間、測定の結果を含める）、`source-manifest.json`（`{stage, unit, version, writes: [{path}]}`。この単位が作った、変えた、消したアプリのソースの全部の道）、`traceability.json`（対応表）を作る。（NFR13.6）

## Assumptions

- 仮の値 3 つ（機能の設計の「未決の問い」と同じ）。要件にない設計者の仮置きで、事業責任者への確認が済むまで、`PurchaseLimits` の 1 か所の定数として進める（Step 1、6）。
  - 本数の上限 100000 本（BR21.9。Step 6、9、12）
  - 発注番号の形（「P」と 6 桁の連番）と、P999999 の次の扱い（BR21.6。Step 4、6、8）
  - 入荷予定日の上限（今日 + 90 日。BR21.4、BR25.1。Step 6、9、14）
- 待ちと時間（門 8 件・5 秒、ロック待ち 5 秒、断りの 95% 3 秒・全件 4 秒、SLO）は、設計者の見積もりで、測っていない。Step 15、30 で測り、合わなければ、基準を変えずに本人に相談する。
- 画面の道（`/purchases` など）、クラスの名前（`PurchaseStore`、`PurchaseController` など）は、既存の命名（`Disposal`、`DisposalController` など）に合わせたこの計画の想定で、要件にはない。コードを書く段階で既存の名前と衝突すれば、既存に合わせる。

## 物語との対応

| 物語 | 手順 |
|---|---|
| US4.1（発注を記録する） | 3、4、6、7、8、9、10、15、17、20、24、25 |
| US4.2（不足から発注を始める） | 18、22、24、25 |
| US4.3（発注を一覧で見て取り消す） | 7、11、16、20、24、25 |
| US4.4（入荷を記録する） | 7、12、13、15、17、20、24、25 |
| US4.5（入荷予定日を変える） | 14、16、20、24、25 |
| US4.7（余りと廃棄の見込み） | 6、16、24、25 |
| US1.4（AC1.4.4。停止中の単品の発注） | 9 |
| US3.4（AC3.4.4、AC3.4.5。今日の作業） | 22、24 |

## この計画でしないこと

- 得意先の画面、注文。後の単位が作る。U4 は、K5 の入荷予定、入荷分を通して、U5 以降が使う在庫を作るところまでを作る。
- 毎日の控えの自動化と、U8 の控えと戻しの命令。U8 が作る。U4 は `pg_dump` と `pg_restore` で確かめる。
- 仕入先への自動の送信（メール、外へのつなぎ。FR5.5）。人が連絡する。
- 入荷の取り消しと本数の訂正の操作（BR24.6）。U3 の在庫数の修正で直す。
- U1 の接続の設定と門の値の変更。
- 今この PC で動いている仕組みと、そのデータを変えること。④を使い始めるときは、本人が `./bouquet upgrade` を動かす。
- コミットと push は、作ったものの見直しと確認が終わってから、`pure-aidlc` だけに行う（push は本人の指示まで行わない）。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。\n- **Methodology evidence**: 進め方の聞き取りで、本人が TDD を選んだ。\n- コードの行の 80% 以上をテストで通す。\n- push の前に、手元で全部のテストを通す。push の後に、GitHub でも同じ確認（CI）を動かす。失敗したら、次の作業より先に直す。\n- 直接 push するため、`org.md` の既定である「取り込む前に CI を通す」は、上の進め方に置き換える。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:f7adf48ce95a9dd8780bf8f73f058509a4d3ccc61c6f294adfad5bc35b29d295",
  "contract_sha256": "sha256:ca3a36b042f1f7e400b0ce467cb0af203a0cd34e28deb804d42849147247c0b0"
}
```
