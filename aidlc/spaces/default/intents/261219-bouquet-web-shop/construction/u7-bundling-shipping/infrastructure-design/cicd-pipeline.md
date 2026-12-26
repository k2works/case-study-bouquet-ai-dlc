# U7 の自動の確認と、版の上げ方

もと: `team.md`、`nfr-design/reliability-design.md`、`logical-components.md`、`infrastructure-specification.md`、U6 の `cicd-pipeline.md`。流れ、段、GitHub Actions の作り（`verify`、`container`、`security` の 3 つの job）は U1 から U6 のままとし、段ごとに足す確かめだけを書く。**GitHub の側は、この文書では記述だけで、push はしない**（本人が動かす。`pure-aidlc` への直接の push は、本人の指示があるときだけ）。

表記について: U5 と U6 の NFR と BR を引くときは、「NFR 7.30」のように空白を入れる（U7 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U6 と同じ形式）。

## U6 から引き継ぐ決まり

- 行の割合の規則は、対象ごとに別の `rule` にし、`element` と `includes` を付ける。`classDirectories` の `include` にも対象を足す。足さないと、規則が何も検査せずに通る（U4 の指摘）。
- 同時の門は、8 席、待ち 5 秒（U1）。確定専用の門 6 席（U5）。結束の列 1 席、待ち 5 秒、`StaffReadGate` 2 席、待ち 3 秒（U7）。U7 は確定専用の門を通らず、共通の門の残り 2 席を共有する。待ちの確かめは、この値で行う。
- 版を 3 つ（`unit6base`、`unit7`、`unit7again`）作る。`./bouquet` の保管（`KEPT_VERSIONS=3`）に収まる。
- 時間の上限は、測っていない見積もりで「近づく」と言わない。最初の U7 の push で測り、閾値 12 分（`container`）と 15 分（`verify`）を使う。
- 未達の扱い（U5 と U6 と同じ）: 測定の結果は記録し、見積もりと違えば、退き道を `nfr-design/` の設計の順で適用する。**目標は弱めない**。直せなければ GAP に戻して本人に相談する。

## 段ごとに足す確かめ

| 段 | 足す確かめ | 失敗にする条件 | 手元 | GitHub |
|---|---|---|---|---|
| 単位テスト | 保存を知らない計算。`stockplanning/calculation` の `LotAllocator`（入荷日の古い順の割り当て、足りない受注の飛ばし、受注番号の順、同じ入力で同じ結果、複数の入荷分にまたがる分け方）。`ordering/calculation` の `BundlingRules`（対象の件数と形と重なり、上限の件数、月の範囲、出荷できずの条件（状態と日付）、拒みと結果の対応）、`BundlingInstructionRules`（商品ごとの作る数、単品ごとの合計、足りる受注と足りない受注と不足）、`MonthlyCounts`（0 件の月を補う）。S2 の知らせの選び方（10 件まで、総数）。日付の境目（23 時 59 分と 0 時 0 分。出荷日が今日より前と後の分け方）。時計を引数で受ける。失敗するテストを先に書く（TDD）。ArchUnit の規則（`logical-components.md` の 4 の 1 から 7、9。`customerweb` は U7 の入口を呼ばない、`Bundling` は `OrderGate` に頼らず `runChangingStock` から始める、`BundlingLane` は `runChangingStock` の外側で通る、`Shipping` は `StaffReadGate` を通り単品を押さえない、`BundlingReader` は `StaffReadGate`、`CalendarGate` の順で取引を呼ばない、`consumeLotsForBundling` は `Bundling` だけから呼ぶ、`Order` は U7 の型に頼らない）。`SafeLocation` の機械の洗い出しのテストに、U7 の名前（`shipDate`、`fromMonth`、`toMonth`、`month`、`bundledCount`、`shippedCount`、`couldNotShipped`）と、残さない名前（`target`）を足す | 1 件でも失敗、全体の行の通過が 80% 未満、`stockplanning/calculation`、`purchasing/calculation`、`ordering/calculation`、`accounts/calculation` のどれかの行の通過が 95% 未満、U7 の計算のクラス 4 つのどれかの行の通過が 95% 未満（別の規則。合算しない） | する | する |
| つないだテスト | U1 から U6 の表を作ってから、番号 7 の変更を当てる（`SeventhMigrationTest`。`@Tag("u7")`。版 6 の状態から V7 を上げて `migrate()` が 1、続けて 0。表と列と権限が変わらない。2 つの索引が `pg_index` で有効で、部分の条件が決めのとおり。V7 の後で U6 のテストが通る。索引を落とした後で `check-orders` が正しい結果を返す。規模のデータの上げる時間を測って記録する）。結束の取引の各段（`nfr-design/reliability-design.md` の 2.2、2.5 の P1 から P12）へ失敗を差し込み、5 つの表（入荷分、在庫の増減、使用予定、受注、操作の記録）が全行の完全一致で前と同じ（NFR7.31）。同じ入力での再実行が成功する。2 人が同じ受注を同時に結束し、入荷分の減少は 1 回分。別の受注を選んだ 2 つの結束が重なっても、入荷分の連鎖が続き、残りが 0 以上（NFR7.32）。入荷分ごとに `残り = 入荷した本数 + 在庫の増減の合計`。割り当ての一致（指示の割り当てと確定の割り当てが同じ入力で同じ。選ばなかった受注の分を採らない。NFR7.39）。出荷と出荷できずの各段で失敗させ、前後を比べる（NFR7.33）。押さえる順の記録の確かめ（**初回の押さえだけを数える**。単品がコードの順、受注が注文番号の順。`removePlannedUses` の再押さえは数えない）と、結束、変更、取り消し、確定、出荷できず、U3 と U4 の変更、出荷を同時に動かして行き詰まり 0（NFR7.34）。**結束の列と共通の門**: 共通の門を 8 件の長い操作で埋めると結束と出荷できずが `lock-timeout`（原因 gate）。確定専用の門を 6 件の長い操作で埋めても結束が通る。結束の列で待つ結束が共通の門の席を持たない（共通の門の使用中の数を数える。NFR7.35）。結束の列を埋めると、待った結束が 5 秒で `lock-timeout`。`StaffReadGate` を 2 席埋めると、出荷、結束指示、月ごとの件数が 3 秒で `lock-timeout`。`CalendarGate` を 6 席埋めると、結束指示（今日）が `lock-timeout`。`BusyException` が社内の「ただいま休止しています」の画面に流れず、社内の枠で入力を残して返る。**S2 の読み取り**: `readShipmentSummary` を `TodayWork` の並列の読み込みの中で呼び、席を同時に 1 つしか取らない。1.5 秒の打ち切りで `todo.source-failed`（`cause = timeout`）になり、割り込みで席が残らない（`StaffReadGate` の使用中の数が 0 に戻る）。2 つの登録が同じ読み取りを共有し、2 秒の間は 2 回目を読み直さない。**接続の確かめ**: 担当者のログイン 2 件、確定 6 件、暦と可否の調べと結束指示で 6 件、U7 の読み取りと出荷で 2 件を同時に動かしても、履歴の読み取りと受注の画面が、接続待ち 5 秒以内に通る（NFR7.36。通らなければ、`nfr-design/reliability-design.md` の 5.4 の順）。集合が増えたとき（日付の境目で受付済みが増える）は、再試行できる拒み（`changed-by-other`）。日付の境目（23:59 に指示を開き、0:00 に結束で `transition-not-allowed`（`date-passed`）。出荷日が今日より後の受注は `not-yet`。NFR15.8）。結束と出荷の前後で受注の商品、価格、写した構成、届け日、出荷日、個人情報が変わらない。合言葉なし、違う合言葉の確定を断る。読み取りの GET の前後で表の内容と版が同じ。得意先の応答に在庫の増減と操作の記録が出ない（NFR3.43）。記録（動作の記録、操作の記録）に個人情報が出ない（NFR4.14。印を付けた氏名での通し）。`CheckOrders` の `bundle-record-missing`、`bundle-quantity-mismatch`、`bundle-record-orphan`、`planned-use-left`（それぞれのずれを作り、報告され、終了番号 1。`CHECK-` の受注は除く）。`./bouquet check-orders` の実行中、その JVM の接続が 3 本以内。結束の取引を走らせたまま `pg_dump` を取り、戻した後に不変条件の 5 つが成り立つ（NFR9.13） | 1 件でも失敗、全部かゼロでない（5 つの表が前と違う）、使用予定の取りこぼし、入荷分の残りが負、行き詰まり 1 件以上、`lock-timeout` が基準を超える | する | する |
| 実行の計画 | 出荷できずの月ごとの数えと一覧（`shop_order_could_not_ship_idx`）、1 受注の結束の行の読み取りと結束の整合の確認（`stock_change_order_idx`）、結束の取引の入荷分の読み取り（`stock_lot_remaining_idx`）、S2 の「出荷の記録がない受注」と「今日の件数」（`shop_order_status_ship_idx`。1,000 件を足しても）が、索引を使う（全件の読み取りにならない。NFR2.24、NFR2.25、NFR2.27）。索引を落とした状態では全件の読み取りになり、テストが落ちる（索引が効いていることを確かめる） | 全件の読み取り | する | する |
| 端から端 | 社内の流れ。S7 で今日の指示を開く、足りる受注と足りない受注の表示、選んで確かめ（独立した確かめの画面。小窓ではない）、結束する、出荷の区切りで出荷する、受付済みの受注を出荷できずにする（確かめの画面。Esc では閉じない）、月ごとの件数と一覧。S2 に知らせと件数が出る。得意先の画面で、状態だけが見えること（在庫の情報が出ない）。axe（状態の文字と記号を含む）、幅 1,280、1,024、768、キーボードだけの流れ（上限を超える選択は確定を押せない。NFR11.15、NFR11.16、NFR12.8）。U1 から U6 の既存の画面のテストが、そのまま通ること | 1 件でも失敗、違反 1 件以上 | する | する |
| 入れ物 | `docker/test/bouquet-test.sh` に、下の「U6 の版から U7 に上げる確かめ」の節を足す | 1 件でも失敗 | する | する |
| 速さ | `./gradlew perfTest -Punit=u7`（印 `u7`。測定のテストのクラスは、例として `BundlingShippingPerformance`）。下の「速さの段の測定項目」 | 目標を超える（測定の結果は記録し、見積もりと違えば、退き道を `nfr-design/performance-design.md` の 3 と `nfr-design/reliability-design.md` の 5.4、6 の順で適用する。目標は弱めない） | 単位の終わりに 1 回 | しない |

- 規模のデータは、テストの中の `ScaleData` が作る（`infrastructure-specification.md` の「規模のデータ（`ScaleData`）への U7 のデータ」）。Git には置かない。作った件数を件数の表（`COUNTS`）で確かめ、`check-orders` がずれ 0 になることを、規模のデータの作成直後に確かめる（作成の完了条件）。
- 日付（出荷日、今日の判定）は、時計を固定して確かめる。日本時間の 23 時 59 分と 0 時 0 分の端を含める。今日の判定は取引の中の日本時間（`BusinessCalendar.today()`）で行う。
- 同時のテストは、U3 から U6 と同じく、つないだテストの中で動かす。待ちの時間の見積もりは測っていない値なので、測った値が見積もりと違うときは、退き道の順に直し、基準は弱めない。同時の門（8 席、5 秒）、ロック待ち（5 秒）、接続（20 本）は U1 の値で、U7 の都合では変えず、変える必要があれば本人に相談する。暦の門（6 席）、確定専用の門（6 席）は U5 の値、結束の列（1 席）と `StaffReadGate`（2 席）は U7 の値で、測定で変えてよい。
- **既存テストの期待値の更新**（番号 7 を足す変更。`infrastructure-specification.md` の表）: `SecondMigrationTest` から `SixthMigrationTest` の `migration.migrate()` の戻りの件数を 1 ずつ増やす（6、5、4、3、2）。`DatabaseSchemaTest` の表の一覧は変えない。これを忘れると、`./gradlew verify` が V7 を足した途端に 5 件失敗する。
- **テストの後始末（`Fixtures`）**: U7 は表を足さないので、`Fixtures.clearBusinessData` の削除の順は変えない。ただし、`stock_change` の `bundled` の行（受注番号つき。外部キーではないが、`stock_change` の削除に含まれること）を、つないだテストで確かめる。規模のデータを作り直す呼び出し側は、同じ `clearBusinessData` を使う。
- **Code Generation の最初の手順**（`logical-components.md` の 5 と同じ順）: (0) 契約の足し（`contract-summary.md` の K8、K5、K3）。(1) V7 と `SeventhMigrationTest`、既存テストの期待値の更新（上の注記）、`docker/test/bouquet-test.sh`（**U6 の節の `copy_sources` を `copy_sources_of "$UNIT6"` に切り替えることを含む**。下の「入れ物の確かめ」）、`ScaleData` の足し。以降に計算、保存、取引、画面の順で、テストを先に書く。**`build.gradle.kts` の `calculationClasses` への名前の足しは、そのクラスを作る手順と同じ変更で行う**（下の「行の割合」）。

## 速さの段の測定項目（`perfTest -Punit=u7`）

| 測定 | 内容 | 基準（目標。弱めない） |
|---|---|---|
| 結束指示（今日） | 規模のデータ（今日の受付済み 200 件）で 100 回以上。`order.bundling-instruction-read` の `millis`、`waitMillis` | 95% が 2 秒以内。席を持つ時間は平均 0.3 秒以内、95% が 0.6 秒以内（NFR1.38） |
| **結束指示（暦の門が埋まっている間）** | 得意先 50 人が 45 種類の商品を取り置きなしで同時に開く間に、社内 10 人が結束指示を続ける。`millis` と `waitMillis` の 95% | 2 秒（NFR1.38。満たさない恐れ。約 2.3 秒の待ちの見積もり） |
| 結束の取引（件数 n） | n = 1、20、100、200 件の取引の中の時間（`txMillis`）と答えまでの時間。単品 1 種、10 種、100 種の受注での押さえる行の数と時間（NFR2.26）。**結束の件数の上限の定数を、ここで決める**（95% が 1.5 秒以内に収まる最大の件数。既定は 100） | `T(n) = F + n × c` の見積もりのとおりか。20 件で 95% が 1.5 秒以内（NFR1.39）。上限の件数の決め方は NFR1.40 |
| 結束の最中の確定と変更の遅れ | 結束 100 件の取引（`txMillis`）の間に、同じ単品を使う確定と変更の `waitMillis` | 結束の取引の残り + 自分の処理（95% で 1.8 秒、20 件で 1.4 秒。NFR1.41） |
| 出荷、出荷できず | 出荷（n = 1、20、100）、出荷できず（1 件）の `txMillis` と答えまでの時間 | NFR1.42、NFR1.43 の基準 |
| 月ごとの件数と一覧 | 12 か月分の件数（0 件の月を補う）と月の一覧。規模のデータの出荷できず 約 1,800 件 | NFR1.44 の基準。実行の計画で `shop_order_could_not_ship_idx` が使われる |
| S2 の読み込み | 出荷日が過ぎた受付済みと結束済みを 1,000 件足した状態で、`readShipmentSummary` の `millis`。S2 の表示全体の `todo.source-failed` が出ないこと（1.5 秒の打ち切り） | NFR1.45。0.05 から 0.1 秒の見積もり。1.5 秒以内 |
| `judgeShipDates` に相当する遅れ | 結束の割り当て（`planLotAllocation`）を 2 秒遅らせたテスト | 結束の取引の中の時間とほかの変更の待ちが、遅れなしから 0.1 秒を超えて伸びない（U6 の同じ測定の形） |
| **通しの負荷** | 得意先 50 人（暦と確定）に社内 10 人（結束指示 30%、結束 5%、出荷 10%、出荷できず 2%、月ごとの件数 3%、S2 の表示 10%、U6 の可否の調べ、変更、取り消し 40%。1 人 10 から 20 秒に 1 回）を 5 分重ねる | NFR 1.24 から NFR 1.37 と NFR1.38 から NFR1.45 を満たす（NFR1.46）。接続の使用中の数の最大が 20 本以内。**門の待ちの 95% が 0.5 秒以内**（`StaffReadGate`） |
| **NFR7.40** | 確定専用の門を埋めた状態で、社内 10 人が結束、出荷できず、U3、U4、U6 の変更を 5 分使い、共通の門の待ちと `lock-timeout` の件数を測る | `lock-timeout` が 0 件、門の待ちが 95% で 0.5 秒以内（NFR7.40）。占有 約 0.007 席の見積もりと比べる |
| 結束の列 | 同じ日の結束が 1 件ずつ進む処理量（`laneWaitMillis`） | 1 日 10 回前後の結束で、列の待ちが 5 秒を超えない（NFR7.35） |
| 規模のデータの前後 | `ScaleData` に使用予定の削除と受付済みの追加を足した後、`-Punit=u1` から `u7` をすべて動かし、前に記録した値と比べる | U7 の変更だけが理由で、基準を満たさなくなる測定が出ない。出たら `ScaleData` を戻す（退き道。`infrastructure-specification.md` の「規模のデータ」） |

- 測定は、**見積もりを書いた値と実測を並べて記録する**。実測が見積もりと違えば、設計の文書の「未測定の見積もり」の値を、実測で書き換える。
- 速さの段は、GitHub では動かさない（手元で単位の終わりに 1 回）。

## 行の割合（NFR13.9）

| 項目 | 内容 |
|---|---|
| 全体 | `totalCoverage` で、行の 80% 以上。U1 から U6 のまま、`./gradlew verify` の中で確かめる。基準は変えない（弱めない） |
| 計算の部分（パッケージ） | 現在は 4 つの `rule`（`stockplanning`、`purchasing`、`ordering`、`accounts` の `calculation*`。各 `element = "PACKAGE"`、`LINE` 0.95）と、`classDirectories` の `include` 4 つがある。U7 の計算（`LotAllocator`、`BundlingRules`、`BundlingInstructionRules`、`MonthlyCounts`）は、**既存の `stockplanning/calculation` と `ordering/calculation` の中**なので、パッケージの `rule` と `include` は足さない。`calculationTargetsExist` の対象のパッケージも増えない |
| クラス単位の規則（足す） | `ordering/calculation` は U5 と U6 のクラスが高く、`stockplanning/calculation` は U3 のクラスが高いので、パッケージ全体の 95% では、新しい 4 つのクラスの穴が隠れうる（U4 の「合算で隠れる」指摘と同じ種類。U6 の `DeliveryChangeRules` と同じ扱い）。そこで、`build.gradle.kts` の `calculationClasses`（いまは `bouquet.ordering.calculation.DeliveryChangeRules` だけ）に、次の 4 つを**足す**。`bouquet.stockplanning.calculation.LotAllocator`、`bouquet.ordering.calculation.BundlingRules`、`bouquet.ordering.calculation.BundlingInstructionRules`、`bouquet.ordering.calculation.MonthlyCounts`。**順序（R-04）**: `calculationTargetsExist` は、足した名前に当たる `.class` が出力先になければ失敗する（実物）。名前を先に足し、クラスを後で作ると、その間の `./gradlew verify` が落ちる。そこで、**各クラスの名前は、そのクラスを作る手順（計算のテストを先に書き、クラスを作る変更）と同じ変更で足す**。クラスを作るより前に、4 つをまとめて足さない。各クラスに `rule`（`element = "CLASS"`、`includes = listOf(名前, 名前 + "$*")`、`counter = "LINE"`、`minimum = 0.95`）が、一覧から自動で作られる（実物の `calculationClasses.forEach { rule { … } }`）。`$*` は、内部の型（バイナリ名に `$` を含む）を別のクラスとして数えるため。**内部型は避ける方針も併せる**: 結果の型（割り当ての結果、拒みの種類など）は、内部型にせず、同じパッケージの独立した型にする。クラス名は、Code Generation で実際の名前に合わせて綴りを確かめる（`logical-components.md` の名前を元にしたので、綴りが変わりうる） |
| 毎回の検査（変更なし） | `calculationTargetsExist` は、`calculationClasses` から対象を作る（実物）ので、足した 4 つが自動で「出力先に `.class` がある」の確認の対象になる。コード変更は要らない（U6 の確認の足しが、一覧から作る形にしてあるため）。綴りを間違えると、クラスがないとして失敗し、対象の名前が出る |
| 完了条件 | 4 つのクラスのそれぞれについて、テストを一時的に外して、クラス単位の規則が実際に失敗し、クラス名が出ることを確かめる（1 回。確かめたら元に戻す）。クラス名を一時的に綴り違いにして、`calculationTargetsExist` が失敗することを確かめる（1 回） |
| 手元と GitHub | どちらも `./gradlew verify`。push の前に手元で全部通し、push の後に GitHub でも同じ確認を動かし、失敗したら次の作業より先に直す（`team.md`）。**この文書では、GitHub の動かし方の記述だけで、push はしない** |

## 入れ物の確かめ（`docker/test/bouquet-test.sh`）

U6 の Bolt のコミット `c5589d8` を、`UNIT6` として足す（`UNIT1` から `UNIT5` と同じ形。`readonly UNIT6=c5589d8` と、直前に「# Unit ⑥ を終えたときのコード。」の 1 行）。**先に、U6 の節（1057 行付近）の `copy_sources` を `copy_sources_of "$UNIT6"` に切り替える**（U5 の節が U6 のときに `copy_sources_of "$UNIT5"` へ切り替えたのと同じ。U4 の節も `copy_sources_of "$UNIT4"`。直前に「# Unit ⑥ の源で上げる。今の源では、番号 7 の表の変更も当たり、番号 6 だけを完全に戻す確かめが成り立たない。」の 1 行を足す）。切り替えないと、U7 の変更を入れた後は、U6 の節の `unit6` が V7 入りの作業ツリーから作られ、U6 の節の「完全に戻す」（`DELETE FROM flyway_schema_history WHERE version = '6'`）が版 7 を残したまま版 6 だけを消し、続く `unit6again` で Flyway が「適用されていない版 6」を見つけて検証に失敗する（`*:future` は未来の版だけを許す）。切り替えた後は、U6 の節は固定した U6 のコード（`c5589d8`）で動き、U6 の節の以降の確かめ（版の数 3、写しの数、履歴の件数）は、U6 のときに通った値のまま変わらない。**この切り替えは、Code Generation の最初の手順（1）に含める。** U6 の節の後（「待ち受けの口（Unit ⑥）」の後）に、次の節「Unit ⑥ の版から Unit ⑦ に上げる（NFR14.10、NFR9.13）」を足す。命令は、`./bouquet` の既存のもの（`setup`、`create-admin`、`start`、`upgrade`、`rollback`、`stop`、`check-orders`）と、既存の道具（`sql`、`send`、`visit`、`hidden`、`shop_visit`、`shop_send`、`shop_place_order`）だけを使う。**足す命令はない。**

| 段 | することと確かめ（成功の条件） |
|---|---|
| 1 U6 の版を作る | `clean_up` の後、`git archive "$UNIT6"` で U6 の版（`unit6base`）を作って起動し、担当者を作ってログインする。SQL で、仕入先、単品 `BA001`（1 つ）、商品 `HT001`（`BA001` を 4 本）、入荷分 `LOT1`（今日の前日の入荷、1,000 本。`received` の行 +1,000 を持つ。不変条件は、`received` と `initial` を除く増減の合計で数える）を入れる。得意先 1 件、受注 4 件（`shop_place_order` で確定し、U6 と同じ道）。`O000001` から `O000003` は、SQL で届け日を明日、出荷日を今日にし（`CHECK (ship_date = delivery_date - 1)` を満たす同じ 1 回の更新で、`planned_use` の出荷日も今日にする）、`O000004` は出荷日が今日の 8 日後のまま。確かめ: U6 の版で起動する、`check-orders` が終了番号 0 |
| 2 U7 に上げる | `copy_sources` の後、`BOUQUET_VERSION=unit7 ./bouquet upgrade`。確かめ: 上げる、写しが 1 つ増える（`backups` が 1）、**表の一覧と列が変わらない**（`information_schema.tables` の数が上げる前と同じ）、`flyway_schema_history` に版 7 が成功（`success = true`）で入る、`shop_order_could_not_ship_idx` と `stock_change_order_idx` が `pg_indexes` にあり、`pg_index.indisvalid` が真、部分の条件（`indpred`）が決めのとおり（出荷できずの索引は `status = 'could-not-ship'`、結束の行の索引は `order_number IS NOT NULL`）、**権限が変わらない**（`bouquet_app` の表ごとの権限の一覧が上げる前と同じ）、`/health/ready` が 200、受注の表と使用予定の件数が上げる前と同じ |
| 3 結束、出荷、出荷できずの流れ | 担当者として（Cookie 入れを使う）、今日の結束指示を開く（GET `/bundling`）。確かめ: `O000001` から `O000003` が足りる受注として出る、開いただけでは `shop_order`、`planned_use`、`stock_lot`、`stock_change` が変わらない。`O000001` と `O000002` を選んで結束する（POST、合言葉つき、確かめの画面を通る）。確かめ: 2 件が結束済み、版が 1 進む、入荷分 `LOT1` の残りが `1000 - 2 × 受注の本数（4 本 × 個数）` になる、在庫の増減に種類 `bundled` の行ができる（受注番号つき、`quantity_after = quantity_before + quantity`）、2 件の使用予定が消える、操作の記録に `order.bundled` が 2 件。**同じ POST（同じ版）をもう一度送ると断られ（`changed-by-other` か `transition-not-allowed`）、入荷分の残りと在庫の増減が変わらない**。`O000001` を出荷する（出荷の区切りで選び、確かめ、POST）。確かめ: 出荷済み、出荷した日が今日、操作の記録に `order.shipped` が 1 件、在庫と使用予定は変わらない。`O000003` を出荷できずにする（独立した確かめの画面から POST）。確かめ: 出荷できず、出荷できずにした日が今日、使用予定が消える、在庫の増減と入荷分は変わらない、操作の記録に `order.could-not-ship` が 1 件。結束できない受注（`O000004`。出荷日が今日でない）を選んだ結束は断られ、何も変わらない。月ごとの件数（GET）に今月の出荷できずが 1 件。得意先として（別の Cookie 入れ）`/shop/orders` に、今の状態だけが出て、在庫の情報が出ない。**この確かめの直後に、`pg_dump --format=custom` で写し `backups/manual-trial.dump` を取る**（手順 9 で戻す写し。この時点の、入荷分 `LOT1` の残り、在庫の増減の `bundled` の行数、`O000001` が出荷済み、`O000002` が結束済み、`O000003` が出荷できず、操作の記録の件数を覚える） |
| 4 ずれの確認 | `./bouquet check-orders`。確かめ: 終了番号 0。SQL（`bouquet_owner`）で次の 4 つを順に作り、そのたびに確認し、直す。(a) `O000002` の結束の行を消す: `bundle-record-missing`（注文番号つき）、終了番号 1。戻して 0。(b) `O000001` の結束の行の数量を 1 つ違う値にする（`quantity` と `quantity_after` の両方）: `bundle-quantity-mismatch`。戻して 0。(c) 出荷済みの `O000001` に使用予定を 1 行足す（出荷日は今日より前でもよい）: `planned-use-left`。消して 0。(d) `O000002` の結束の行の受注番号を `O000004`（受付済み）に変える: `bundle-record-orphan`（と、`O000002` の `bundle-record-missing`）。戻して 0 |
| 5 索引を落とした後の確認 | 上の手順 4 の後、SQL で 2 つの索引を `DROP INDEX` する。確かめ: U7 の版の `check-orders` が、索引なしでも終了番号 0 を返す（遅くなってよい。時間を記録するだけ）。ずれ（手順 4 の (c)）を作ると、索引なしでも 1 になる。その後、**`V7__bundling_shipping_indexes.sql` をそのまま流し直して索引を作り直し**（ファイルは入れ物の中の jar ではなく、写した `src/main/resources/db/migration` を使う）、2 つの索引が有効になる |
| 6 通常の戻し | `./bouquet rollback unit6base`。確かめ: U6 の版が、番号 7 が履歴にあるままで起動する（`/health/ready` が 200）、結束済み・出荷済み・出荷できずの受注を U6 の版が読める（S6 に出る、得意先の画面に出る）、入荷分の残りと在庫の増減の `bundled` の行は残る、2 つの索引は残る、結束と出荷の画面（`/bundling`）は 404、**U6 の版の `check-orders` が終了番号 0**（結束済みの受注は使用予定を持たない。ずれ 0）、担当者のログインと画面は動く |
| 7 完全に戻す（手順書の 5 手順） | 先に写しを取る。アプリを止める。`DROP INDEX shop_order_could_not_ship_idx`、`DROP INDEX stock_change_order_idx`、`flyway_schema_history` の番号 7 の行を消す、U6 の版を起動する。確かめ: 2 つの索引が無い、履歴の番号 7 の行が無い、**結束済み・出荷済み・出荷できずの受注、在庫の増減の `bundled` の行、入荷分の残り、操作の記録は残っている（データが失われない）**、U6 の版で起動して `check-orders` が 0 |
| 8 上げ直す | `BOUQUET_VERSION=unit7again ./bouquet upgrade`。確かめ: 上げ直せる、写しが増える、2 つの索引が作り直される（有効）、`check-orders` が 0、**出荷できる**（手順 3 で結束済みのままの `O000002` を出荷し、出荷済みになる） |
| 9 `pg_dump` と `pg_restore`（NFR9.13） | 手順 8 の後に、アプリを止め、**手順 3 の直後に取った写し**を `pg_restore --clean --create` で入れ、U7 の版（`unit7again`）で起動する。写しの時点は、`O000001` が出荷済み、`O000002` が結束済み、`O000003` が出荷できず。確かめ（`infrastructure-specification.md` の「控えから戻した後」の 5 つ）: (1) 入荷分ごとに、残り = 入荷した本数 + 在庫の増減の合計。(2) 在庫の増減の `bundled` の行の受注番号が、すべて結束済みか出荷済みの受注にある。(3) 結束済みと出荷済みの受注で、材料の写しの単品ごとの本数が、結束の行の合計（の絶対値）と一致する。(4) 結束済み、出荷済み、出荷できず、取り消しの受注の使用予定が 0 行。(5) `check-orders` が終了番号 0。加えて、操作の記録の件数が写しのときと同じ、`O000002` が結束済みに戻る（手順 8 の出荷は、戻すと失われる限り） |
| 10 待ち受けの口 | 既存の待ち受けの確かめ（NFR 6.1）が通ること。`docker port` の出力が `127.0.0.1` だけで、口が増えていないこと。版が 3 つに収まる（`unit6base unit7 unit7again`） |

- 成功の数、失敗の数の出し方、記録に仮のパスワードを出さない決まり、自分が作ったものだけを消す決まりは、既存の道具のままにする。パスワード、合言葉、ログインの値は、スクリプトの出力に出さない。
- 画面の送信（結束、出荷、出荷できず）の道具は、Code Generation で決まる入口の名前に合わせて書く。上の確かめ（件数、日付、版、権限、使用予定、在庫の増減、索引）は、入口の名前に依らない。
- 手順 6 の「通常の戻し」と、手順 7 の「完全に戻す」の両方を確かめるのは、前の版が番号 7 を知らなくても起動することと、手順書の 5 手順が実際に通ることを、別々の証拠にするためである（NFR14.10）。U6 の節（手順 5 と 6）と同じ形。
- 手順 5（索引を落とした後の確認）は、完全に戻したときの `check-orders` の遅さの限りと、**結果が正しいこと**を確かめるために置く（`nfr-design/reliability-design.md` の 9.3）。U6 の節にない手順なので、U6 の節より手順が 1 つ増える（全部で 10 手順）。
- つないだテストのほうに置くもの（入れ物の確かめには置かない）: 門と列の埋め込み、`BusyException` の写し、各段への失敗の差し込み、同時の結束、割り当ての一致、日付の境目、接続の数え方、S2 の 1.5 秒の打ち切り。入れ物の確かめは、実際の `./bouquet` と実際の入れ物でしか確かめられないこと（上げる、戻す、完全に戻す、控えから戻す、索引、権限、待ち受けの口）に絞る。

## 時間の上限

`verify` と `container` は、それぞれ 20 分の上限のままとする（`.github/workflows/verify.yml`。変えない）。

測った値は少ない。U5 と U6 の記録にある `container` の走りは、U1 の push の約 3.6 分（2026-12-19）の 1 件だけで、U2 から U6 の入れ物の時間は未測定である。U7 の入れ物の確かめは、U6 の節より手順が 1 つ増える（索引を落とした後の確認）が、版は 3 つ（`unit6base`、`unit7`、`unit7again`）のままで、U6 と同じ数である。**U7 の節の前に U6 の節までが走る**（節は積み上がる）ので、`container` の時間は、節が増えるたびに伸びる。増える時間は未測定。

- 12 分と 15 分の閾値は、U1 の 1 回の実測（約 3.6 分）を根拠にした仮の値で、U2 から U6 の実測はない。**最初の U7 の push の後、実測値で見直す**。
- 最初の U7 の push で、`container` と `verify` の時間を記録する（GitHub の走りの時間を、この文書か手順書に 1 行足す）。
- 閾値は 12 分。超えたら、テストを減らさず、U6 の版の作成を U5 から U6 の節と共有する（続きから始める）か、版の作成の待ちを並べる。節が積み上がって 12 分を超える場合は、古い節（U1 から U4）の版の作成を共有する案も試す。
- 15 分を超えたら、本人に相談して上限を見直す（暗黙に 20 分を上げない）。20 分に達したら、失敗とする。
- `verify` は、端から端に結束と出荷の流れ（axe と幅 3 つ）が増える。同じ扱いで、最初の U7 の push で測り、閾値は 15 分（仮）とする。
- `verify` の中のつないだテストは、結束の取引の差し込み（P1 から P12）と同時の操作が増える。時間は未測定。
- 速さの段（`perfTest -Punit=u7`）は、GitHub では動かさない（手元で単位の終わりに 1 回）。

## GitHub の動かし方（記述のみ。push はしない）

| 項目 | 内容 |
|---|---|
| ワークフロー | `.github/workflows/verify.yml`。`verify`（整形、検査、全部のテスト、行の割合）、`container`（`docker/test/bouquet-test.sh`）、`security`（秘密の値と外部の部品の探索）の 3 つの job。**U7 では変えない** |
| 履歴の取り出し | `container` は `fetch-depth: 0` で、全履歴を取り出す。`UNIT6=c5589d8` は `pure-aidlc` の履歴にあり、そのまま取り出せる。コミットが別のブランチに移るなどして届かなくなったときは、`git archive` が失敗し、入れ物の確かめが落ちる（その場合は、コミットの名前を直す） |
| 動かすとき | 本人が push したとき。この段階（インフラの設計）では、push しない。push の前に、手元で `./gradlew verify` と `docker/test/bouquet-test.sh` を通す（`team.md`）。通らないものは、次の作業より先に直す |
| 失敗したとき | 失敗した job の報告（`reports`）と画面の写真を残す（既存）。`container` の失敗は、手元で `docker/test/bouquet-test.sh` を動かして再現する |
| 禁止（`project.md`） | 明示の許可なしに `pure-aidlc` 以外のブランチへ push すること、および force push することは、しない |

## 版を上げる、戻す

| 項目 | 内容 |
|---|---|
| 方式 | U1 から U6 のまま。本人が `./bouquet upgrade` を動かす。自動では配置しない |
| 上げる前 | 表の変更（番号 7。索引だけ）があるため、命令が写しを取る。写しに失敗したら上げない。**アプリを止めて上げる**（索引の作成の間、結束と入荷の書き込みを受けない） |
| U6 の版に戻す | `./bouquet rollback <版>`。表も索引も戻さない。U6 の版は、番号 7 の履歴があっても起動する（`*:future`）。U6 の版は、Git の履歴にある U6 のコミット `c5589d8` から、捨てる場所に取り出して作る |
| 戻したときに変わること | 結束と出荷の画面、S2 の U7 の知らせが無くなる。結束で減らした入荷分の残り、在庫の増減、結束済み・出荷済み・出荷できずの状態は残る（U6 の版でも読める） |
| 完全に戻す | 手順書の 5 手順（先に写し、止める、索引を 2 つ落とす、版 7 の行を消す、U6 の版を起動する）。データは失われない |
| 写しから戻す | `pg_restore` の後、`./bouquet rollback <写しを取ったときの版>`（U1 の手順書のまま）。写しの後の結束と出荷は失われる。戻した後に、不変条件の 5 つを確かめる |
| 秘密の値 | 足さない。`.env` の項目も変えない |
