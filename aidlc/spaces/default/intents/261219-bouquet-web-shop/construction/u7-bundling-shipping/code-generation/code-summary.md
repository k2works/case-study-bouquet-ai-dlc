# コードの要約 (Unit ⑦ 結束と出荷)

状態: 実装は完了し、`./gradlew verify` は成功した (結果は下の「実物の確かめ」)。測定 (手順 32 から 36) は、手順 34、35 が目標内。手順 32 (暦の門を埋めている間の結束指示。503 が残る)、手順 33 (上限 50 件の取引の中の時間が、負荷の平均 20 の回で 1.67 秒と、目標の 1.5 秒を超えた)、手順 36 (共通の門と通しの負荷。範囲 C の 3 回は目標内だが、範囲 B の 6 回のうち 1 回は `lock-timeout` 1 件と列の待ち 5.07 秒) は `[ ]` のままにした (値は `tdd-evidence.md`)。手順 17 は、押さえる順の記録を作らない決めのため `[ ]` のまま。手順 38 は、32、33、36 が未達のため `[ ]`。範囲 C (レビュー 1 回目への対応) で、得意先の見え方と不足のテスト、通しの負荷の操作の混ぜ方の数での決め方、暦の門 4 席の試し (効果なし。6 席に戻した)、結束の取引の前の読み取りの 1 回化を行った。

## 作ったもの

- 計算 (記憶域にも画面にも時計にも頼らない): `stockplanning.calculation.LotAllocator` (注文番号の順に入荷分を 1 本の流れで割り当て、足りない受注は何も使わず飛ばす)、`ordering.calculation.BundlingRules` (結束の上限 50 件、出荷の上限 100 件、日付の判定、月の範囲)、`BundlingInstructionRules`、`MonthlyCounts`。
- 業務: `Bundling` (専用の門 `BundlingLane` 1 席、共通の門、単品を押さえてから受注を番号順に押さえる)、`Shipping`、`CouldNotShipping`、`BundlingReader`、`StaffReadGate` (2 席)、`SingleFlight` (S2 の読み取りを 2 秒共有)、`Ordering` の入口 9 つ。
- 記憶域: `OrderStore` と `StockStore` の問い合わせ、`StockPlanning.planLotAllocation` と `consumeLotsForBundling`、`StockChange.BUNDLED`、移行 V7 (索引 2 つ)。
- 画面: `BundlingController`、テンプレート 6 つ、`ShipmentNotices` (S2 の知らせと今日の件数、メニュー)、`SafeLocation` の名前、`SecurityHeaders` (`/bundling` は no-referrer)。
- 命令: `check-orders` の結束の 4 つの確認 (接続は 1 から 3 本)。
- 運用: `docs/operations.md` の節 (V7 を上げる時間の実測を 1 行)、`docker/test/bouquet-test.sh` (U6 の節の固定と U7 の節)。
- 測定: `BundlingPerformance` (perfTest、`u7`)、`BundlingLoadPerformance` (同。社内 10 人と得意先 50 人の負荷 3 件)。

## 設計からの差

1. **担当者の確認は、停止済みの担当者を確かめない** (目立たせる差)。計画の `Accounts.identifyStaff(actor)` ではなく、U6 の `Ordering.requireStaff(actor)` の型 (`actor.isStaff()` だけを見る) にした (調整役の決定)。そのため、停止された担当者のログインが残っていても、その `Actor` で結束、出荷、出荷できずの入口は通る。ログインの側が、停止した担当者のセッションを無効にする前提 (U2 の動作) に頼っており、U7 では停止済みの担当者の入口の拒みを確かめるテストがない。設計の側の差として残し、必要なら U8 以降で `identifyStaff` 相当の確認を入れる (要判断)。
2. 全部かゼロのテストは、計画の差し込みの口 (P1 から P12) を本番コードに足さず、持ち主の権限で作る DB のトリガーで失敗を差し込んだ。取引の段ごとで、全 12 箇所は網羅していない。受注の `FOR UPDATE`、日付の判断、Java 側の取引の途中の例外は再現できない。
3. 操作の記録を足してよい受注のクラスの例外を 3 つ足した (ArchUnit。`Bundling`、`Shipping`、`CouldNotShipping`)。
4. `calculationTargetsExist` の対象を、クラス本体の名前だけにした。カバレッジのクラス単位 95% の規則は変えていない。
5. 期限の当日は使えるものとし、到着日が今日より後の入荷分は使わない (割り当ての前提)。
6. 結束の 1 回の上限 `MAX_TARGETS` は、測定の後に 100 から **50** にした (取引の中の時間の 95% が 1.5 秒以内に毎回収まった最大の件数)。負荷の平均が高い PC での値で、静かな PC ではもっと大きい件数が収まる可能性があるが、測っていない。
7. **出荷の上限 `MAX_SHIP_TARGETS = 100` を足した** (`BundlingRules.checkShipTargets`)。`Shipping.ship` が結束と同じ 50 件の上限を使っていて、NFR1.42 の「出荷 100 件」の測定が 422 になり見つけた。赤と緑は `tdd-evidence.md`。
8. 手順 17 の「押さえる順の記録 (初回だけ数える)」は作らない (調整役の指示)。単品が先で受注が後は `BundlingConcurrencyTest.itemsAreLockedBeforeOrdersAndWaitTimesOut` で、混ぜた同時実行は `mixedOperationsDoNotDeadlock`、`mixedWithConfirmationAndChanges` で確かめた。注文番号の順に押さえることの個別の確かめはない。
9. 計画の公開の型 `CouldNotShipCount` は作らず、出荷できずの月ごとの件数は既存の `MonthCount` を返す。
10. 手順 13 の差し込みは P1 から P12 の番号ではなく、取引の段ごとの DB のトリガー。
11. **手順 29: 退き道 (a) を正式に採った** (調整役の指示)。`ScaleData` 本体と `COUNTS` は変えず、U7 のデータ (受注番号つきの結束の行 247,500 行、出荷日が今日の受付済み、出荷できず) は `BundlingPerformance` の中で足す。U3 から U6 の測定への影響の確かめ (`-Punit=u1` から `u7` の前後比較) は、調整役の指示でしていない。規模のデータで V7 を上げる時間は、この perfTest の中で測った (0.5 から 1.07 秒、9 回)。
12. 手順 7 の実行の計画の確認は、計画の索引名 `stock_lot_remaining_idx` ではなく、実際に使われる `stock_lot_arrival_remaining_idx` (V3。名前に `remaining_idx` を含み、Seq Scan がないこと) で確かめた。`stock_lot_remaining_idx` は V1 の `(item_code, expiry_date)` の索引で、別のもの。
13. 単品 100 種を押さえる結束 (NFR2.26) は、NFR に時間の目標がないため、取引の中の時間 (2.6 から 3.4 秒) を記録するだけで、判定は 10 種までにした。
14. 結束の門の席の待ち (`StaffReadGate`) は、本番に口を足さず、測定側の差し込み (`BeanPostProcessor` と CGLIB の代理) で測った。結束指示の読み取りを 2 秒遅らせる差し込みも同じ (結束の画面から呼ばれたときだけ遅らせる)。
15. 手順 21、23 の確かめの小窓の操作の順 (取り消しへ移し、Tab で確定へ、Esc で閉じない) は、手順 25 の e2e (`BundlingScreenTest.confirmationScreensKeepTheDocumentedFocusOrder`) に足した (調整役の方針)。手順 28 の接続数は `CommandLineTest.checkOrdersUsesFewConnections`。
17. **結束の取引の前の読み取りを 1 回にした** (範囲 C)。`Bundling.bundle` が、取引の前に選んだ受注を 1 件ずつ `find` していた (最大 50 回)。接続の最悪の見積もり (17 本) に入っていなかったため、`itemsOf` を、出荷日が今日の受付済みの全部を読む 1 回の読み取りだけから単品を集める形に直した (`BundlingReadCountTest`。赤は 20 回、緑は 10 回)。この読み取りは門の外なので、同時に結束を押す人数 (最大 10) 分が最悪の 17 本に足される。測定の接続の使用中が 20 本に届いたことと一致する。範囲 C の 3 回の測定は、この直しの前。
18. 手順 13 と 18 の `[x]` は、計画の赤の全部を確かめたものではない (確かめたもの、確かめていないものは `tdd-evidence.md` の「手順 13 と 18 の `[x]` の根拠」)。
20. **接続予算表への反映 (R-08。要。design 文書は変えない)**: `infrastructure-design/infrastructure-specification.md` の「同時の門と接続」の表は、結束の確定を「書き込みの 8 本の中。追加 0 本」とし、**取引の前の読み取り (門の外。結束の列の前)** を数えていない。この読み取りは差 17 で 1 回の `listByShipDate` にまとまり、要求 1 つにつき接続 1 本を短く使うが、門の外なので、同時に結束を押す人数 (最大 10) 分が最悪の 17 本に足される (追加 0 本ではない)。表の「結束の確定」の行は、「取引の前の読み取りで、門の外に 1 本 (短い)」と直す必要がある (調整役の判断で design を直す)。
19. docker の U7 の節は、計画の 10 手順の通りに揃っている (結果は下の「実物の確かめ」)。

## 実物の確かめ

- `./gradlew verify --rerun-tasks` (範囲 C の最後。`logs/u7-verify9.log`): `:test` 259、`:integrationTest` 683、`:e2eTest` 197、失敗 0、成功 (20 分 36 秒)。整形、検査、型の検査に未解決なし。
- `docker/test/bouquet-test.sh` (範囲 C の最後。`logs/u7-docker6.log`): 成功 404、失敗 0 (U6 の節までも通ったまま。U7 の節は 10 手順)。
- `HealthProbe` の権限の確認: `SeventhMigrationTest.appUserCanReadTheHistory` で、`bouquet_app` が `flyway_schema_history` を読めること (版 7 が成功)、削除は `permission denied` になることを確かめた。
- `container` と `verify` の走りの時間: 未測定 (push していない。ユーザーの指示があるまで push しない)。

## 測定の結果 (3 回。値と負荷の平均は `tdd-evidence.md`)

- 目標内 (6 回とも): V7 を上げる時間 (NFR14.10)、結束 n=20 (NFR1.39)、結束の最中の変更と確定の遅れ (NFR1.41)、出荷、出荷できず、月ごとの件数、S2 の 2 つの読み込み (NFR1.42 から NFR1.45)、結束の同時実行の `lock-timeout` 0、索引の使用 (NFR2.24、NFR2.25)。
- 未達 (手順 32): 暦の門を埋めている間の結束指示で、待ちきれて断られた (503) が、範囲 B の 3 回で 6、3、4 件、範囲 C の 3 回で 3、11、4 件 (NFR1.38、NFR7.36)。
- 未達 (手順 33): 上限 50 件の取引の中の時間 (95%) は、範囲 B の 3 回 (負荷の平均 8 から 13) は 0.76 から 1.09 秒だったが、範囲 C の回 2 (負荷 37) は 1.46 秒、回 3 (負荷 20) は 1.67 秒で目標 1.5 秒を超えた。上限 50 件は静かな PC の値。見直し (例 40 件) の判断を調整役にお願いする。
- 手順 36: 範囲 C の 3 回 (操作の混ぜ方を数で決めた後) は、確定専用の門を埋めた状態で `lock-timeout` 0、結束の列の待ち最大 2.0、3.2、3.4 秒 (5 秒以内)、通しの負荷で `lock-timeout` 0、`StaffReadGate` の席の待ち 95% 25、76、70 ms、接続 20 本以内で全部通った。範囲 B の 3 回のうち回 3 は、`lock-timeout` 1 件と列の待ち 5.07 秒だった (同じアプリのコード)。6 回のうち 1 回が目標外のため、`[x]` にしない。
- 退き道 (reliability-design 5.4): (1) 暦の門 6 から 4 は試して効果なし (503 は 5、6、4 件、95% の値は悪化)、6 席に戻した。(3) は接続の予算が 17 から 19 本になるため、調整役の指示でしない。(2) `StaffReadGate` の 3 席は、指示の範囲外のため試していない。目標の値は緩めていない。**調整役に相談**。

## 未了の手順と理由

- 手順 17: 押さえる順の記録を作らない決め (差 8)。
- 手順 32、33、36: 上の未達。手順 38: 32、33、36 が未達のため。
- 手順 1 から 16、18 から 31、34、35、37 は済み (`[x]`)。計 33 / 38。

## 事業責任者への確認

結束の上限 50 件 (差 6) は、1 日 100 件の規模では 2 回に分けて結束する。この運用でよいかの確認が要る。

## U8 への引き継ぎ

- 結束の行 (種類 `bundled`、受注番号つき) と出荷の記録がある受注の整合は `check-orders` の 4 つの確認で見る。
- 共通の門の席の取り合い (U3、U4、U6、U7 の書き込み) は、手順 36 の未達が残る。U8 以降で書き込みを足す前に、調整役の決めを待つ。
