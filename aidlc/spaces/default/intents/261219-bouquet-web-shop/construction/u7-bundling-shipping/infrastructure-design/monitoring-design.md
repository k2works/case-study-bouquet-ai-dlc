# U7 の見守りの作り

もと: `nfr-design/observability-design.md`、`reliability-design.md`、`security-design.md`、`infrastructure-specification.md`、U6 の `monitoring-design.md`。U1 から U6 の見守りをそのまま使い、足すことだけを書く。出来事の名前と欄は `observability-design.md` の 1 のとおり。ここでは、数え方、目安、警報、手順書への足しを決める。

表記について: U5 と U6 の NFR と BR を引くときは、「NFR 7.30」のように空白を入れる（U7 自身の ID と区別し、センサーが上流の引用を孤立 ID と判定しないため。U6 と同じ形式）。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 結束の時間 | `logs/` の `order.bundle-completed` の `millis`、`txMillis`、`waitMillis`（共通の門）、`laneWaitMillis`（結束の列）、`orderCount`、`lockedItemCount` | `txMillis` が 20 件で 1.5 秒を超える（NFR1.39 の基準）。`laneWaitMillis` と `waitMillis` の合計が 3 秒を超える（`lock-timeout` の前触れ）。`millis` が 2 秒を超えたものは警告（出来事の水準で出る） | `T(n) = F + n × c` の見積もりを実際の動きで確かめる入口。結束の件数の上限の定数（測るまで 100）の見直しの手がかり |
| 出荷の時間 | `order.ship-completed` の `millis`、`txMillis`、`waitMillis`（`StaffReadGate`）、`orderCount` | `waitMillis` が 0.5 秒を超える（`StaffReadGate` の混み）。`millis` が 2 秒を超えたものは警告 | NFR1.42 |
| 出荷できずの時間 | `order.could-not-ship-completed` の `millis`、`txMillis`、`waitMillis`、`releasedUseRows` | 結束の `waitMillis` と同じ | NFR1.43 |
| 結束指示の時間 | `order.bundling-instruction-read` の `millis`、`waitMillis`（`StaffReadGate` と `CalendarGate` の合計）、`today`、`orderCount` | `millis` の 95% が 2 秒を超える。`waitMillis` が 1 秒を超える（暦の門の混み） | NFR1.38。暦の門を得意先と共有するので、得意先の暦の山で社内の結束指示が待たされていないかを見る |
| 月ごとの件数の時間 | `order.could-not-ship-counted` の `millis`、`waitMillis`、`monthCount` | `millis` が 0.5 秒を超える（V7 の索引が効いていない兆し） | NFR1.44。索引が落ちたままのとき、全件の読み取りになり遅くなる |
| 断った理由（1 日、種類ごと） | `order.bundle-rejected` の `reason`（`not-found`、`transition-not-allowed`、`invalid-input`、`materials-not-available`、`changed-by-other`、`lock-timeout`）、`operation`（`instruction`、`bundle`、`ship`、`could-not-ship`、`count`、`summary`）、`detail`（`date-passed`、`not-yet`）、`failedOrderCount`、`shortItemCount` | `changed-by-other` が 5 件未満。`materials-not-available` は目安なし（仕入担当が見る）。`date-passed` は 0 時をまたぐ作業の徴候、`not-yet` は画面を通らない送信の徴候（0 件が望ましい） | 材料不足の多さは仕入の手がかり。2 人が同じ受注を触っている印にもなる |
| 待ちきれ（1 日、原因ごと） | `order.bundle-rejected` の `reason` が `lock-timeout`（`cause`: `lock`、`connection`、`gate`、`deadlock`。`waitedMillis` つき） | 通常の場合は合わせて 3 件未満。`deadlock` は 0 件。`gate` は `operation` で区別する（`bundle` は結束の列か共通の門。`could-not-ship` は共通の門。`ship`、`count`、`summary` は `StaffReadGate`。`instruction` は `StaffReadGate` か暦の門） | 結束の列、共通の門の残り 2 席（NFR7.40）、`StaffReadGate`（NFR7.36）、暦の門、接続、ロックが足りているか |
| 結束と出荷の回数（1 日） | `order.bundle-completed`（`orderCount` の合計）、`order.ship-completed`、`order.could-not-ship-completed` の日ごとの件数 | 結束 1 日 10 回前後、出荷できず 1 日 5 件前後（NFR7.40 の仮置き）を大きく超えたら、事業責任者に確かめる | 規模の仮置きの確認 |
| 出荷できずの月ごとの件数 | 画面と `order.could-not-ship-counted` | 事業の目標（0 件に近づける）。増える月があれば、事業責任者へ | 事業の指標 |
| 受注、使用予定、履歴、結束のずれ | `./bouquet check-orders`（読み取りだけ）と `order.reconciliation-gap`（U5 と U6 の種類に `bundle-record-missing`、`bundle-quantity-mismatch`、`bundle-record-orphan`、`planned-use-left` を足す） | 0 件。週に 1 回と、控えから戻した後に動かす | 結束と出荷の取引の整合。ずれは、取引の途中の失敗か、手での変更の印 |
| 入荷分の不変条件（週に 1 回） | 手順書の SQL（残り = 入荷した本数 + 在庫の増減の合計。ただし種類 `received` と `initial` の行を除く（入荷した本数そのものを記す行なので、足すと二重になる）。違う入荷分を出す 1 文） | 違う入荷分 0 件 | 結束で入荷分の残りと在庫の増減を同じ取引で書く。食い違いは取引の整合の崩れ |
| 在庫の増減の大きさ（月に 1 回） | 手順書の SQL（`pg_class.reltuples`、`pg_total_relation_size`） | 2,000,000 行を超えたら、実行の計画と入荷分の読み取りの時間を測り直し、保存期間を本人に相談する | 在庫の増減が U7 で最も増える表（約 36 万行 / 年。約 55 MB / 年。見積もり） |
| 遅い問い合わせ（1 秒超） | U1 の警告（`ObservedDataSource`） | 結束の行、出荷できずの月ごと、使用予定の取り外しの問い合わせが 1 日 3 件未満 | V7 の索引が効いているか |
| S2 の知らせの失敗 | 既存の `todo.source-failed`（種類 `shipment-unrecorded`、`shipping-count`。`cause`: `timeout`、`BusyException`、例外の種類） | 1 日 3 件未満。`timeout` は S2 の 1.5 秒の打ち切り（`StaffReadGate` の待ち 3 秒より短いので、S2 では `lock-timeout` でなくこの形で出る） | NFR1.45。ほかの知らせは出る |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 結束か出荷できずの取引が行き詰まった | `order.bundle-rejected` の `cause` が `deadlock`。1 件ごと | 高い | `logs/`。手順書の確かめ。押さえる順（単品のコード順、受注の注文番号順）が崩れていないかを見る（U5 の確定、U6 の変更と取り消し、U3 と U4 の変更との逆転） |
| 受注、使用予定、履歴、結束がずれた | `order.reconciliation-gap`（エラー）。`./bouquet check-orders` の終了番号 1 | 高い | `logs/` と命令の出力。ずれた注文番号と種類を見て、その受注の材料の写し、結束の行、入荷分を突き合わせる。直す前に、写しを取る |
| 入荷分の不変条件が崩れた | 手順書の SQL が 1 件以上を返す | 高い | 結束の取引の整合の崩れ。直す前に写しを取り、`check-orders` で受注を特定する。入荷分の残りを手で直さない（在庫の増減を追加して合わせる） |
| 取引の戻しの内部の失敗 | `request.failed` に、結束の取引の段の名前（差し込み点の段）と例外の種類。または、押さえた単品の集合と使用予定の単品の食い違い（内部の失敗）の印 | 高い | `logs/`。受注の材料の写しと使用予定の対応が壊れている。`check-orders` で受注を特定し、直す前に写しを取る |
| 動いているかの確かめが失敗した | `/health/ready` の失敗。`health.failed` の `probe` | 高い | U1 の「つながらない」の画面と `logs/` の `health.failed`。U7 は確かめを変えていない（表を足さない）ので、`probe` に U7 に特有の対象は出ない。索引の欠落では失敗しない |
| 結束が遅い | `order.bundle-completed` が 2 秒を超える（警告）。`txMillis` が 20 件で 1.5 秒を超える | ふつう | `logs/`。`laneWaitMillis` と `waitMillis` が大きければ列か共通の門か接続、`txMillis` が大きければ取引の中（ロック、文の遅れ、件数）を見る。上限の定数を下げる案（`nfr-design/performance-design.md` の 3） |
| 結束指示が遅い、門の待ちきれ | `order.bundling-instruction-read` の `millis` が 3 秒を超える、または `order.bundle-rejected` の `operation` が `instruction` で `cause` が `gate` | ふつう | `logs/`。得意先の暦の山と重なっていないか。退き道（暦の席を 4 に下げる、`StaffReadGate` を 3 席にする、結束指示を暦の門から外す）は `nfr-design/reliability-design.md` の 5.4 |
| 結束の列か共通の門が埋まった | `order.bundle-rejected` の `operation` が `bundle` か `could-not-ship` で `cause` が `gate` | ふつう | `logs/`。同じ日の結束が重なっていないか（列の待ち）、確定の山と U3、U4、U6 の変更が重なっていないか。確定専用の席を 6 から 5 に下げる案（`nfr-design/reliability-design.md` の 6）を本人に相談する |
| 月ごとの件数が遅い | `order.could-not-ship-counted` の `millis` が 0.5 秒を超える | ふつう | V7 の `shop_order_could_not_ship_idx` が落ちていないかを `pg_indexes` で見る。落ちていたら、V7 を流し直して索引を作り直す（手順書） |
| S2 の知らせの失敗が続く | `todo.source-failed`（`kind` が `shipment-unrecorded` か `shipping-count`）が 1 日 3 件以上 | ふつう | `logs/`。`cause` が `timeout` なら、S2 の 1.5 秒の打ち切り。出荷日が過ぎた受付済みと結束済みが大量にたまっていないか（索引が使われているか）を見る |
| 写しを戻した後に、結束が合わない | 戻した後の確かめで不一致。確かめは次の 5 つ（NFR9.13）。(1) 入荷分ごとに、残り = 入荷した本数 + 在庫の増減の合計（種類 `received` と `initial` の行を除く）。(2) 在庫の増減の `bundled` の行の受注番号が、すべて結束済みか出荷済みの受注にある。(3) 結束済みと出荷済みの受注で、材料の写しの単品ごとの本数が、結束の行の合計と一致する。(4) 結束済み、出荷済み、出荷できず、取り消しの受注の使用予定が 0 行。(5) `./bouquet check-orders` が終了番号 0 | 高い | `logs/` と手順書の確かめ。U8 が同じ基準で確かめ直す |
| 索引が無い | `pg_indexes` に `shop_order_could_not_ship_idx` か `stock_change_order_idx` が無い（手順書の確認 SQL。上げた後と完全に戻した後に見る） | 情報 | 手順書。完全に戻した限り。索引がなくても結果は変わらない（遅くなる） |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U7 の画面も含めて数える | U1 と同じ |
| 結束、出荷、出荷できずが、完了か、正当な断り（入力の誤り、先に変わっていた、材料不足、日付が過ぎた・来ていない、受付済みでない）で終わった割合（`lock-timeout` と仕組みの失敗で終わらなかった割合） | 99.5% 以上 | 続く 30 日 |
| 結束指示が、失敗でなく 2 秒以内に返った割合 | 95% 以上（NFR1.38 の 95% が 2 秒以内と同じ。暦の門が混んだ最悪の場合は満たさない恐れがある。未測定） | 続く 30 日 |
| 結束の確定が、20 件で 1.5 秒以内に終わった割合（`txMillis`） | 95% 以上（NFR1.39。`T(20)` の見積もり 0.34 から 1.02 秒。未測定） | 続く 30 日 |
| 受注、使用予定、履歴、結束のずれが 0 件だった確認の割合（`check-orders` の週 1 回の実行） | 100% | 続く 30 日 |

SLO の目標値は、設計者の見積もりで、測っていない（`nfr-design/reliability-design.md` と同じ扱い）。事業責任者が、Code Generation の前に確かめる。

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB） |
| 足す出来事 | `order.bundle-completed`、`order.ship-completed`、`order.could-not-ship-completed`、`order.bundling-instruction-read`、`order.could-not-ship-counted`、`order.bundle-rejected`（欄は `observability-design.md` の 1 のとおり）。`order.reconciliation-gap` に種類 4 つを足す。S2 の読み込みの失敗は、既存の `todo.source-failed` に種類 `shipment-unrecorded`、`shipping-count` を足して出す（`notice.failed` という新しい名前は足さない）。`lock-timeout` は `order.bundle-rejected` の理由の 1 つで、原因と待った時間を付ける。取引が途中で失敗して戻ったときは、U1 の `request.failed` に段の名前と例外の種類を付けて出す。**操作の記録（K3）の種類 `order.bundled`、`order.shipped`、`order.could-not-ship` は、動作の記録の出来事とは別**（S11 で見る。受注 1 件ごとに 1 件） |
| 記録に出さないもの | 氏名、届け先、電話番号、贈り主、メッセージ、パスワード、ログインの値、合言葉。出すのは、注文番号、担当者の ID、結果、時間、件数、断りの種類だけ（`nfr-design/security-design.md` の 7）。在庫の増減の中身（入荷分の番号、数量）は動作の記録に出さない |
| 要求の記録の場所の欄 | 問い合わせの文字列は、`SafeLocation` の許可の一覧に合う項目だけを残す。U7 が足す名前は `shipDate`、`fromMonth`、`toMonth`、`month`、`bundledCount`、`shippedCount`、`couldNotShipped` の 7 つで、`target` は残さない名前に足す |
| 動いているかの確かめ | **U7 は変えない**。更新と、`purchase_order`、`purchase_number_counter`、`customer`、`shop_order`、`order_number_seq`、`order_delivery_change` の読み取りを、1 つの文にまとめる（U6 のまま）。文の時間切れ 1 秒が、そのまま全体の上限になる。失敗のときだけ、読み取りを 1 つずつ試して、失敗した対象を `health.failed` の `probe` に付ける。V7 の索引の欠落は、ここでは見ない（遅くなるだけ。`infrastructure-specification.md` の「確かめの拡張」。手順書の確認 SQL と月ごとの件数の `millis` で見る） |
| 確認用の命令 | `./bouquet check-orders`（読み取りだけ）。U5 と U6 の確認に、結束の 4 つを足す。終了番号 0（ずれなし）か 1（ずれあり） |
| 処理を追う道具 | 入れない（U1 から U6 と同じ） |
| ダッシュボード | 作らない。`logs/` を数える。入荷分の不変条件と索引の有無は、手順書の SQL の例で見る |

## 手順書に足す数え方（`docs/operations.md`）

```sh
week | grep '"event":"order.bundle-completed"' | cut -c10-19 | uniq -c          # 日ごとの、結束（txMillis、laneWaitMillis、waitMillis、orderCount は、行の中を見る）
week | grep '"event":"order.ship-completed"' | cut -c10-19 | uniq -c            # 日ごとの、出荷
week | grep '"event":"order.could-not-ship-completed"' | cut -c10-19 | uniq -c  # 日ごとの、出荷できず
week | grep '"event":"order.bundling-instruction-read"' | cut -c10-19 | uniq -c # 日ごとの、結束指示（millis、waitMillis を見る）
week | grep '"event":"order.bundle-rejected"' | cut -c10-19 | uniq -c           # 日ごとの、断り（reason、cause、operation、detail を見る）
week | grep '"event":"todo.source-failed"' | grep 'shipment-unrecorded\|shipping-count' | cut -c10-19 | uniq -c  # S2 の U7 の知らせの失敗
```

```sh
# 入荷分の不変条件（違う入荷分を出す。0 行が正しい）
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT l.lot_id FROM stock_lot l LEFT JOIN (SELECT lot_id, sum(quantity) AS total FROM stock_change WHERE kind NOT IN ('received', 'initial') GROUP BY lot_id) c ON c.lot_id = l.lot_id WHERE l.remaining_quantity <> l.received_quantity + coalesce(c.total, 0) LIMIT 20"
# V7 の索引の有無（2 行が正しい）と有効かどうか
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT c.relname, i.indisvalid FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid WHERE c.relname IN ('shop_order_could_not_ship_idx', 'stock_change_order_idx')"
# 在庫の増減の大きさ
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT count(*), pg_size_pretty(pg_total_relation_size('stock_change')) FROM stock_change"
./bouquet check-orders
```

- 数え方の `grep` の欄名（`txMillis`、`laneWaitMillis` など）は、実際の出力の形（U1 の `OperationalLogFormat`）に合わせて、Code Generation で確かめてから手順書に書く。
- 入荷分の不変条件の SQL は、規模のデータと入れ物の確かめ（手順 9）で、0 行を返すことを確かめてから手順書に書く。足す行から `received` と `initial` を除く定義は、実物の `ScaleData`（`LOAD-` と `LOAD-D-` の入荷分）と入れ物の確かめの `LOT1` が、入荷した本数と同じ値の `received` の行を持つ形に合わせたもの。起源が `initial` の入荷分の扱いは、U1 の不変条件の定義に合わせて、Code Generation で確かめる。
- 在庫の増減が 2,000,000 行を超えたら、保存期間を本人に相談する。
