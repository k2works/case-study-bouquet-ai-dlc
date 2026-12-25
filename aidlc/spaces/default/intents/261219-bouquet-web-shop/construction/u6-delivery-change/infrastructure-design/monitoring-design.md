# U6 の見守りの作り

もと: `nfr-design/observability-design.md`、`reliability-design.md`、`security-design.md`、`infrastructure-specification.md`、U5 の `monitoring-design.md`。U1 から U5 の見守りをそのまま使い、足すことだけを書く。出来事の名前と欄は `observability-design.md` の 1 のとおり。ここでは、数え方、目安、警報、手順書への足しを決める。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 変更の時間 | `logs/` の `order.delivery-changed` の `millis`、`txMillis`、`waitMillis` | `txMillis` の平均が 0.1 秒を超える。`waitMillis` が 1 秒を超える（`lock-timeout` の前触れ）。`millis` が 2 秒を超えたものは警告（出来事の水準で出る） | NFR1.33 の 0.5 秒と、共通の門の残り 2 席の取り合い（NFR7.30）の未測定の見積もりを、実際の動きから確かめる入口 |
| 取り消しの時間 | `order.cancel-completed` の `millis`、`txMillis`、`waitMillis` | 変更と同じ | NFR1.34 |
| 可否の調べの時間 | `order.delivery-change-checked` の `millis`、`waitMillis`、`outcome`、`nearCount` | `millis` の 95% が 2 秒を超える。`waitMillis` が 1 秒を超える（暦の門の混み）。近い日つきは 3 秒 | NFR1.31、NFR1.32。暦の門を得意先と共有するので、得意先の暦の山で社内の調べが待たされていないかを見る |
| 断った理由（1 日、種類ごと） | `order.change-rejected` の `reason`（`not-found`、`transition-not-allowed`、`out-of-range`、`invalid-input`、`materials-not-available`、`changed-by-other`、`lock-timeout`）と `operation`（`check`、`suggest`、`change-delivery`、`cancel`） | `changed-by-other` が 5 件未満。`materials-not-available` は目安なし（仕入担当が見る） | 材料不足の多さは仕入の手がかり。2 人が同じ受注を触っている印にもなる |
| 待ちきれ（1 日、原因ごと） | `order.change-rejected` の `reason` が `lock-timeout`（`cause`: `lock`、`connection`、`gate`、`deadlock`。`waitedMillis` つき） | 通常の場合は合わせて 3 件未満。`deadlock` は 0 件。`gate` は `operation` で区別する（`check`、`suggest` は暦の門。`change-delivery`、`cancel` は共通の門） | 共通の門の残り 2 席（NFR7.30）、暦の門（NFR7.29）、接続、ロックが足りているか |
| 変更と取り消しの回数（1 日） | `order.delivery-changed`、`order.cancel-completed` の日ごとの件数 | 1 日 10 件前後（NFR2.19 の仮置き）を大きく超えたら、事業責任者に確かめる | 規模の仮置きの確認 |
| 受注と使用予定、履歴のずれ | `./bouquet check-orders`（読み取りだけ）と `order.reconciliation-gap`（U5 の種類に `history-mismatch`、`history-chain-broken` を足す） | 0 件。週に 1 回と、控えから戻した後に動かす | 変更と取り消しの取引の整合。ずれは、取引の途中の失敗か、手での変更の印 |
| 履歴の件数（週に 1 回） | 手順書の SQL（`count(*)`、`pg_class.reltuples`） | 100,000 行を超えたら、保存期間を本人に相談する | 履歴は消さない（未決の問い）。年に約 11,000 行の見積もり（未測定） |
| 遅い問い合わせ（1 秒超） | U1 の警告（`ObservedDataSource`） | 履歴、使用予定の取り外しの問い合わせが 1 日 3 件未満 | 索引（主キー）が効いているか |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 変更か取り消しの取引が行き詰まった | `order.change-rejected` の `cause` が `deadlock`。1 件ごと | 高い | `logs/`。手順書の確かめ。押さえる順（単品のコード順、受注）が崩れていないかを見る（U5 の確定、U7 の結束との逆転） |
| 受注と使用予定、履歴がずれた | `order.reconciliation-gap`（エラー）。`./bouquet check-orders` の終了番号 1 | 高い | `logs/` と命令の出力。ずれた注文番号と種類を見て、その受注の材料の写し、使用予定、履歴を突き合わせる。直す前に、写しを取る |
| 単品の集合の食い違い | `request.failed` に、単品の集合の食い違い（内部の失敗。`nfr-design/reliability-design.md` の 2.5）の印 | 高い | `logs/`。受注の材料の写しと使用予定の対応が壊れている。`check-orders` で受注を特定し、直す前に写しを取る |
| 動いているかの確かめが失敗した（履歴の表） | `/health/ready` の失敗。`health.failed` の `probe` が `order_delivery_change` | 高い | U1 の「つながらない」の画面と `logs/` の `health.failed`。履歴の表だけの不具合でも、仕組み全体が「つながらない」になる（U4、U5 と同じ。意図した判断。`infrastructure-specification.md` の「確かめの拡張」） |
| 変更が遅い | `order.delivery-changed` が 2 秒を超える（警告）。`txMillis` の平均が 0.1 秒を超える | ふつう | `logs/`。`waitMillis` が大きければ共通の門か接続、`txMillis` が大きければ取引の中（ロックか文の遅れ）を見る |
| 可否の調べが遅い、暦の門の待ちきれ | `order.delivery-change-checked` の `millis` が 3 秒を超える、または `order.change-rejected` の `operation` が `check` か `suggest` で `cause` が `gate` | ふつう | `logs/`。得意先の暦の山と重なっていないか。退き道（暦の席を 4 に下げる、得意先 4 + 社内 2 に分ける）は `nfr-design/reliability-design.md` の 3 |
| 共通の門が埋まった | `order.change-rejected` の `operation` が `change-delivery` か `cancel` で `cause` が `gate` | ふつう | `logs/`。確定の山と U3、U4 の変更が重なっていないか。確定専用の席を 6 から 5 に下げる案（`nfr-design/reliability-design.md` の 4）を本人に相談する |
| 写しを戻した後に、履歴と受注が合わない | 戻した後の確かめで不一致。確かめは次の 5 つ（NFR9.12）。(1) 履歴の件数と受注ごとの件数が同じ。(2) 最新の履歴の後の届け日が受注の届け日と一致。(3) 取り消した受注の使用予定が無い。(4) `./bouquet check-orders` が終了番号 0。(5) 操作の記録の件数が同じ | 高い | `logs/` と手順書の確かめ。U8 が同じ基準で確かめ直す |
| 履歴が失われた（完全に戻した後） | 完全に戻した後の上げ直しで、履歴の表が空（検知はしない。限り） | 情報 | 手順書の限り。履歴の確認は、履歴のある受注だけを比べるので、失われたことは分からない |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U6 の画面も含めて数える | U1 と同じ |
| 変更と取り消しが、完了か、正当な断り（入力の誤り、先に変わっていた、材料不足、受付済みでない）で終わった割合（`lock-timeout` と仕組みの失敗で終わらなかった割合） | 99.5% 以上 | 続く 30 日 |
| 可否の調べが、失敗でなく 2 秒以内に返った割合 | 95% 以上（NFR1.31 の 95% が 2 秒以内と同じ。暦の門が混んだ最悪の場合は満たさない恐れがある。未測定） | 続く 30 日 |
| 受注と使用予定、履歴のずれが 0 件だった確認の割合（`check-orders` の週 1 回の実行） | 100% | 続く 30 日 |

SLO の目標値は、設計者の見積もりで、測っていない（`nfr-design/reliability-design.md` と同じ扱い）。事業責任者が、Code Generation の前に確かめる。

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB） |
| 足す出来事 | `order.delivery-change-checked`、`order.delivery-changed`、`order.cancel-completed`、`order.change-rejected`（欄は `observability-design.md` の 1 のとおり）。`order.reconciliation-gap` に種類を足す。`lock-timeout` は `order.change-rejected` の理由の 1 つで、原因と待った時間を付ける。取引が途中で失敗して戻ったときは、U1 の `request.failed` に段の名前と例外の種類を付けて出す。**操作の記録（K3）の種類 `order.delivery-date-changed`、`order.cancelled` は、動作の記録の出来事とは別**（S11 で見る） |
| 記録に出さないもの | 氏名、届け先、電話番号、贈り主、メッセージ、パスワード、ログインの値、合言葉。出すのは、注文番号、担当者の ID、結果、時間、断りの種類だけ（`nfr-design/security-design.md` の 5）。前の日と後の日は、操作の記録（K3）の内容にだけ出る |
| 要求の記録の場所の欄 | 問い合わせの文字列は、`SafeLocation` の許可の一覧に合う項目だけを残す。U6 が足す名前は `newDate`（実在する日付）、`changed`、`cancelled` の 3 つ |
| 動いているかの確かめ | 更新と、`purchase_order`、`purchase_number_counter`、`customer`、`shop_order`、`order_number_seq`、`order_delivery_change` の読み取りを、1 つの文にまとめる。文の時間切れ 1 秒が、そのまま全体の上限になる。失敗のときだけ、読み取りを 1 つずつ試して、失敗した対象を `health.failed` の `probe` に付ける |
| 確認用の命令 | `./bouquet check-orders`（読み取りだけ）。U5 の確認に、履歴の 2 つを足す。終了番号 0（ずれなし）か 1（ずれあり） |
| 処理を追う道具 | 入れない（U1 から U5 と同じ） |
| ダッシュボード | 作らない。`logs/` を数える。履歴の件数は、手順書の SQL の例で見る |

## 手順書に足す数え方（`docs/operations.md`）

```sh
week | grep '"event":"order.delivery-changed"' | cut -c10-19 | uniq -c          # 日ごとの、届け日の変更（txMillis、waitMillis は、行の中を見る）
week | grep '"event":"order.cancel-completed"' | cut -c10-19 | uniq -c          # 日ごとの、取り消し
week | grep '"event":"order.delivery-change-checked"' | cut -c10-19 | uniq -c   # 日ごとの、可否の調べ（outcome、millis を見る）
week | grep '"event":"order.change-rejected"' | cut -c10-19 | uniq -c           # 日ごとの、断り（reason、cause、operation を見る）
```

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT count(*), max(change_no) FROM order_delivery_change"
./bouquet check-orders
```

- 数え方の `grep` の欄名（`txMillis` など）は、実際の出力の形（U1 の `OperationalLogFormat`）に合わせて、Code Generation で確かめてから手順書に書く。
- 履歴の件数が 100,000 行を超えたら、保存期間を本人に相談する。
