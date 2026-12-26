## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/cicd-pipeline.md > 入れ物の確かめ（`docker/test/bouquet-test.sh`） | 実物の `docker/test/bouquet-test.sh` は、最後の節だけが現在のコードを `copy_sources` で取り、前の節は `copy_sources_of "$UNITn"` で版を固定している（U4 は 698 行、U5 は 848 行）。いまの U6 の節は 1057 行で `copy_sources` を使う。U7 の変更を入れた後も 1057 行がそのままだと、U6 の節の `unit6` が V7 入りの作業ツリーから作られる。すると U6 の節の「完全に戻す」（1135 行付近。`DELETE FROM flyway_schema_history WHERE version = '6'`）が、版 7 を残したまま版 6 だけを消す。続く `unit6again` で Flyway が「適用されていない版 6」を検出して検証に失敗する見込みがある（`*:future` は未来の版だけを許す）。設計は「U6 の節は前の節として残す」「UNIT6 を足す」と書くだけで、この切り替えに触れていない | 手順に「U6 の節の `copy_sources`（1057 行）を `copy_sources_of "$UNIT6"` に変える」ことを明記する。U6 の節の以降の確かめ（版の数、写しの数）が、固定した U6 のコードで変わらないことも書く。Code Generation の最初の手順（1）に含める | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/infrastructure-specification.md > 規模のデータ（`ScaleData`）への U7 のデータ（結束の行、結束の連鎖用の入荷分） | 結束の行のデータの作り方が、実物の `ScaleData` と合わない。(1) 「約 12 行 / 受注、約 36 万行」の根拠がない。実物の材料の写しは、過去の受注が 3 行（`planned_use` から作る）、U5 の 4 状態の受注が 1 行で、`LOAD-B-` は単品ごとに 1 入荷分なので、1 受注 1 単品あたり結束の行は 1 行になる。30,000 件で約 8.5 万行にしかならず、「単品が 2 つの入荷分にまたがる」とも食い違う（上流 NFR2.23 は 1 受注 約 10 行、材料 平均 5 行としていて、これとも合わない）。(2) `LOAD-B-` を 90 本としているが、過去の受注の材料は `LOAD-000` から `LOAD-099` の 100 単品に当たる（`ScaleData` の使用予定の式は `% 100`、`LOAD-090` 以降は停止中の単品）。停止中の 10 単品の入荷分がないと、その受注は外部キーで書けないか、`bundle-record-missing` と `bundle-quantity-mismatch` が規模のデータで出る。「ずれ 0 で作る」という完了条件を満たせない | 行数の式を、実際の材料の行数と入荷分の数から決め直す（1 単品 1 入荷分なら約 8.5 万行。約 36 万行にするなら、1 単品あたりの入荷分の数と分け方を書く）。`LOAD-B-` は材料が当たる 100 単品すべてに作る。NFR2.23 との差は、どちらを正とするかを書いて合わせる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/infrastructure-specification.md > 控えから戻した後（NFR9.13）の (1)、規模のデータの「結束の連鎖用の入荷分」 | 不変条件「残り = 入荷した本数 + 在庫の増減の合計」の書き方があいまい。入れ物の確かめの手順 1 は、入荷分 `LOT1` に `received` の増減の行（+1,000）を入れ、入荷した本数も 1,000 としている。すべての行を足すと、結束で 16 本減らした後は 1,000 + (1,000 - 16) = 1,984 で、残り 984 と合わない。入荷した本数に足すのは `received` と `initial` 以外の行でなければならない（`ScaleData` の `LOAD-D-` は 100 + (-10 - 5 + 2) = 87 でこの形） | 確かめの手順と手順書の SQL の例で、足す行の種類（`received` と `initial` を除く）か、「在庫の増減の合計だけで残りと一致する」形のどちらかに統一して書く。規模のデータの `LOAD-B-` の連鎖が、最初の行をどう持つか（`received` の行を持つか）も書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/cicd-pipeline.md > 行の割合（NFR13.9）の「クラス単位の規則」「毎回の検査」 | `build.gradle.kts` の `calculationClasses` に 4 つの名前を足すと、`calculationTargetsExist` は出力先に `.class` がなければ失敗する（実物）。名前を先に足し、クラスを後で作る順だと、その間の `./gradlew verify` が落ちる。最初の手順（1）にはこの足しを含めていないが、IaC の欄は `build.gradle.kts` を変更点に挙げている | 各クラスの名前は、そのクラスを作る手順（計算のテストを先に書く手順）と同じ変更で足す、と順序を書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/infrastructure-specification.md > 規模のデータへの影響の確かめ（退き道） | 退き道が「`ScaleData` を戻し、200 件の追加を測定のテストの中で作る」としか書かれていない。使用予定の削除まで戻すと、規模のデータで `planned-use-left` が大量に出て、「`check-orders` がずれ 0」の完了条件と衝突する。どこまでを戻すか（削除は残して追加だけ移すのか）が決まっていない | 退き道を、(a) 受付済み 100 件の追加だけを U7 の測定のテストに移す、(b) 使用予定の削除は残す、(c) 削除も戻すなら `planned-use-left` を規模のデータの確認から外す理由を書く、のどれかに決める | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/infrastructure-specification.md > 人が使う命令（`check-orders` の 4 つの確認） | `CHECK-` の除外は (1) と (2) にだけ書かれ、(3) `bundle-record-orphan` と (4) `planned-use-left` には書かれていない。入れ物の確かめの U5 までの節は、受注にない使用予定（`CHECK-1`、`LOAD-J-1-1`、`O000007`）を作る。(4) を `shop_order` との結合で書けば拾わないが、`planned_use` だけで書くと拾う。範囲を 400 日に限る退き道と、「出荷日が過去でも見つける」の関係も書かれていない | (3)(4) も `shop_order` と結合する、`CHECK-` を除く、と明記する。400 日に限る案は、(4) の過去の使用予定を見落とすおそれを注記する | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u7-bundling-shipping/infrastructure-design/infrastructure-specification.md > 確かめの拡張（`HealthProbe`）は変えない | 「変えない」の決めは、U5 と U6 の流儀（新しい表を足したときに足す）に沿っており妥当。ただし理由 (3)「`bouquet_app` は `flyway_schema_history` を読めるとは限らない」は確かめていない推測で、`afterMigrate.sql` は `flyway_schema_history` を SELECT している | 理由 (3) は「権限を確かめていない」と書くか、実際の権限を確かめて書く。決め自体は変えなくてよい | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 実物の確かめ（`git cat-file -t c5589d8`） | commit | `UNIT6=c5589d8` は存在する。`fetch-depth: 0` の取り出しは実現できる |
| 実物の確かめ（既存テストの期待値） | `SecondMigrationTest` 5、`ThirdMigrationTest` 4、`FourthMigrationTest` 3、`FifthMigrationTest` 2、`SixthMigrationTest` 1。`DatabaseSchemaTest` は正の数 | 設計の「各 +1」と表が一致。漏れはない。`flyway_schema_history` の版を固定した他のテストも見つからなかった |
| 実物の確かめ（`bouquet upgrade`） | `stop_app` の後に写しを取り、`launch` で Flyway が動く | 「アプリを止めて上げる」「写しが先」「`KEPT_VERSIONS=3` に 3 版」は実物のとおり |
| 実物の確かめ（`build.gradle.kts`、`CheckOrders`、`Fixtures`、`DatabaseMigration`） | `calculationClasses` は `DeliveryChangeRules` 1 つで、規則と対象の確認は一覧から作る。`CheckOrders` は `deliveryChangeGaps()` を同じ形で足している。`clearBusinessData` は `stock_change` を `stock_lot` より先に消す。`*:future` あり | 設計の前提と一致。`perfTest` の `-Punit` と `failOnNoDiscoveredTests` も実物にある |
| 実物の確かめ（`docker/test/bouquet-test.sh`） | U6 の節は 1057 行で `copy_sources` を使う。`UNIT1` から `UNIT5` だけが定義 | 1 件目の Major の根拠 |
| 実物の確かめ（`ScaleData`） | 材料は過去の受注 3 行、U5 の 4 状態 1 行。使用予定の単品は `% 100`。`LOAD-D-` は 100 単品 | 2 件目の Major の根拠 |
| 上流との対応 | NFR の 47 件が `nfr-requirements/traceability.json` と一致。U5 と U6 の引用は「NFR 7.30」の形。見積もりは「未測定」と明記 | 表記と対応表に問題なし |
| 実行できなかったもの | 設計の段のため、テストの実行と `perfTest` は対象外 | 実行の証拠は Code Generation の段で確かめる |

### Summary

動かす場所の設計（V7 は索引だけ、アプリを止めて上げる前提、`HealthProbe` を変えない決め、戻し方、期待値の +1、カバレッジの規則、見積もりと表記、対応表）は、実物と合っていて、実装できる。直す点は 2 つの Major で、U6 の節を `copy_sources_of "$UNIT6"` に固定する記述がないことと、結束の行の規模のデータの行数と入荷分の数が実物の材料の写しと合わないことである。どちらも Code Generation の前に文書で直せる。
