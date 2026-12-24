# U5 の見守りの作り

もと: `nfr-design/observability-design.md`、`reliability-design.md`、`security-design.md`、`infrastructure-specification.md`。U1 から U4 の見守りをそのまま使い、足すことだけを書く。出来事の名前と欄は `observability-design.md` の 1 のとおり。ここでは、数え方、目安、警報、手順書への足しを決める。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 断った理由（1 日、種類ごと） | `logs/` の `order.rejected`（`reason`: `invalid-input`、`changed-by-other`、`duplicate-submission`、`materials-not-available`、`lock-timeout`、`session-expired`、`not-found`、`order-number-exhausted`） | `changed-by-other` が 5 件未満。`materials-not-available` は目安なし（仕入担当が見る） | 材料不足の多さは仕入の手がかり。2 人が同じ受注を触っている印にもなる |
| 待ちきれ（1 日、原因ごと） | `order.rejected` の `reason` が `lock-timeout`（`cause`: `lock`、`connection`、`gate`、`deadlock`、`password-limit`。`waited` つき。実装の欄名に合わせた） | 通常の場合は合わせて 3 件未満。`deadlock` は 0 件 | 確定の門（6 席）、共通の門（8 席）、接続（20 本）、ロック（5 秒）、パスワードの確かめの枠（得意先 6、担当者 2）が足りているか。`gate` は、確定の門か共通の門のどちらかが埋まった印で、`waited` と `waitMillis` で区別する。`password-limit` は、ログインと登録が同時に重なった印 |
| 確定の時間 | `order.confirmed` の `millis`、`txMillis`、`waitMillis` | `txMillis` の平均が 0.1 秒を超える。`waitMillis` が 1 秒を超える（`lock-timeout` の前触れ）。`millis` が 2 秒を超えたものは警告（出来事の水準で出る） | NFR1.25 の 0.5 秒と、門の占有の、未測定の見積もりを、実際の動きから確かめる入口 |
| 二重の送信の印（1 日） | `order.duplicate-submission` | 目安なし | 画面の二重押しの多さ |
| ログインの失敗と締め出し（1 日） | `customer.login-failed`（`kind`: `unregistered`、`wrong-password`、`unusable`）、`customer.account-locked` | 締め出しが 3 件以上で、担当者に聞く。`unregistered` が急に増えたとき、メールアドレスの探り当ての疑い | 得意先の入口が、この PC の中だけでも、別の使い方をされていないか |
| 一括の削除の件数（1 日） | `draft.purged`、`customer-session.purged`、`customer-login-attempt.purged`（`count`、`origin`） | 目安なし。`origin` が `startup` のものが、毎回 100 件の上限に当たっているとき、追いついていない | 期限切れの行が溜まっていないか |
| 表の大きさ（週に 1 回） | 手順書の SQL（`pg_class.reltuples`）または `sweep.backlog` | ログインの試行とログインの状態が 100,000 行、下書きが 10,000 行を超えたら警告 | 一括の削除が追いついていない印（`reliability-design.md` の 7） |
| 受注と使用予定のずれ | `./bouquet check-orders`（読み取りだけ）と `order.reconciliation-gap` | 0 件。週に 1 回と、控えから戻した後に動かす | 確定の取引の整合。ずれは、取引の途中の失敗か、手での変更の印 |
| 注文番号の使用量 | 連番 `order_number_seq` の `last_value`（手順書の SQL の例 1 行）と、`order.number-nearly-exhausted` | 899999 を超えたら見直す（上限 999999 の 90%）。1 日 100 件で約 24 年、通常は先 | 上限に達すると確定できない（BR31.3）。断られた確定も番号を使う（確定の回数の制限は、やらないこと） |
| 今日の作業の「店の連絡先」の読み込みの失敗（1 日） | `todo.source-failed`（種類 `shop-contact`） | 3 件未満 | 問い合わせの遅れ、接続の取り合い。ほかの知らせは出る |
| 暦の混み合い（1 日） | 要求の記録（U1 の `RequestLog`）の、`/shop/products/` への「混み合っています」の応答（`CalendarGate` の待ちきれ）と、遅い要求（2 秒超） | 1 日 3 件未満 | 暦の席（6 席）と取り置き（10 秒）が足りているか。専用の出来事は作らない（`observability-design.md` にない。足りないと分かったら、Code Generation で `calendar.busy` を足す案を本人に相談する） |
| 遅い問い合わせ（1 秒超） | U1 の警告（`ObservedDataSource`） | 受注、得意先、ログインの状態の表の問い合わせが 1 日 3 件未満 | 索引が効いているか。規模が増えたときの早めの印 |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 確定の取引が行き詰まった | `lock-timeout` の原因が `deadlock`。1 件ごと | 高い | `logs/`。手順書の確かめ。押さえる順（得意先、単品のコード順、商品、受注）が崩れていないかを見る（U2 から U4 との逆転） |
| 注文番号が上限に近い、超えた | `order.number-nearly-exhausted`（警告）、`order.number-exhausted`（エラー） | 警告は ふつう、エラーは 高い | `logs/`。本人に相談する（確定を断っている。桁数の見直し） |
| 受注と使用予定がずれた | `order.reconciliation-gap`（エラー）。`./bouquet check-orders` の終了番号 1 | 高い | `logs/` と命令の出力。ずれた注文番号を見て、その受注の材料の写しと使用予定を突き合わせる。直す前に、写しを取る |
| 一括の削除が追いつかない | `sweep.backlog` | ふつう | `logs/`。手順書の削除の SQL を手で動かす（100 件ずつ）。続くときは、1 回の件数と回数を直す（`reliability-design.md` の 7） |
| 動いているかの確かめが失敗した（得意先、受注、連番） | `/health/ready` の失敗。`health.failed` の `probe` が `customer`、`shop_order`、`order_number_seq` | 高い | U1 の「つながらない」の画面と `logs/` の `health.failed`。U5 の表か連番だけの不具合でも、仕組み全体が「つながらない」になる（U4 と同じ。意図した判断。`infrastructure-specification.md` の「確かめの拡張」） |
| 確定が遅い | `order.confirmed` が 2 秒を超える（警告）。`txMillis` の平均が 0.1 秒を超える | ふつう | `logs/`。`waitMillis` が大きければ門か接続、`txMillis` が大きければ取引の中（ロックか文の遅れ）を見る |
| 得意先の締め出しが多い | `customer.account-locked` が 1 日 3 件以上 | ふつう | `logs/`。担当者に聞く。S9 で仮のパスワードを出す |
| 写しを戻した後に、受注と使用予定が合わない | 戻した後の確かめで不一致。確かめは次の 5 つ（NFR9.11）。(1) 得意先の件数が写しのときと同じ。(2) 受注の件数と状態別の本数が同じ。(3) 受注と材料の写し（1 対 多）が同じ。(4) `./bouquet check-orders` が終了番号 0。(5) 連番の値が、受注の最大の注文番号以上 | 高い | `logs/` と手順書の確かめ。U8 が同じ基準で確かめ直す |
| 写しを戻した後の、注文番号の再利用 | 戻した後に確定した注文の番号が、写しの後に確定して失われた受注の番号と同じになりうる（検知はしない。限り） | 情報 | 手順書の限り。事業責任者に確かめる（NFR7.20）。本人に番号の再利用を知らせる |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U5 の画面も含めて数える | U1 と同じ |
| 確定が、確定か、正当な断り（入力の誤り、先に変わっていた、材料不足、二重の送信）で終わった割合（`lock-timeout` と仕組みの失敗で終わらなかった割合） | 99.5% 以上 | 続く 30 日 |
| ログイン、登録、一覧、履歴が、失敗でなく 2 秒以内に返った割合 | 95% 以上（NFR1.27 の 95% が 2 秒以内と同じ） | 続く 30 日 |
| 受注と使用予定のずれが 0 件だった確認の割合（`check-orders` の週 1 回の実行） | 100% | 続く 30 日 |

SLO の目標値は、設計者の見積もりで、測っていない（`reliability-design.md` と同じ扱い）。事業責任者が、Code Generation の前に確かめる。

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB） |
| 足す出来事 | `order.confirmed`、`order.rejected`、`order.duplicate-submission`、`customer.registered`、`customer.login-failed`、`customer.account-locked`、`draft.purged`、`customer-session.purged`、`customer-login-attempt.purged`、`sweep.backlog`、`order.number-nearly-exhausted`、`order.number-exhausted`、`order.reconciliation-gap`（欄は `observability-design.md` の 1 のとおり）。`lock-timeout` は `order.rejected` の理由の 1 つで、原因と待った時間を付ける。取引が途中で失敗して戻ったときは、U1 の `request.failed` に段の名前と例外の種類を付けて出す |
| 記録に出さないもの | 氏名、メールアドレス、届け先の氏名と住所と電話番号、贈り主、メッセージ、パスワード、仮のパスワード、ログインの値、合言葉、送信ごとの番号、メールアドレスの要約。出すのは、注文番号、得意先の番号、結果、時間、断りの種類だけ（`security-design.md` の 6）。要求の記録の操作する人の項目は、社内は `staffId`、得意先は `customerId` |
| 要求の記録の場所の欄 | 問い合わせの文字列は、`SafeLocation` の許可の一覧に合う項目だけを残す。検索の語（S6 の注文番号、氏名、届け先の氏名、S9 の氏名）は、名前も値も残さない（`security-design.md` の 5） |
| 動いているかの確かめ | 更新と、`purchase_order`、`purchase_number_counter`、`customer`、`shop_order`、`order_number_seq` の読み取りを、1 つの文にまとめる。文の時間切れ 1 秒が、そのまま全体の上限になる（3 文に分けない）。読めなければ U1 の失敗の答え。失敗のときだけ、読み取りを 1 つずつ試して、失敗した対象を `health.failed` の `probe` に付ける |
| 確認用の命令 | `./bouquet check-orders`（読み取りだけ）。ずれた注文番号と件数を出し、終了番号 0（ずれなし）か 1（ずれあり）。`CHECK-` の使用予定は対象外 |
| 探し方 | 手順書の数え方の例に、上の出来事と `lock-timeout` の原因の数を足す。下の「手順書に足す数え方」 |
| 処理を追う道具 | 入れない（U1 から U4 と同じ） |
| ダッシュボード | 作らない。`logs/` を数える。注文番号の使用量、表の大きさは、手順書の SQL の例で見る |

## 手順書に足す数え方（`docs/operations.md`）

```sh
week | grep '"event":"order.rejected"' | cut -c10-19 | uniq -c                  # 日ごとの、断った注文（reason、cause を見る）
week | grep '"event":"order.duplicate-submission"' | cut -c10-19 | uniq -c      # 日ごとの、二重の送信
week | grep '"event":"customer.login-failed"' | cut -c10-19 | uniq -c           # 日ごとの、ログインの失敗（kind を見る）
week | grep '"event":"customer.account-locked"' | cut -c10-19 | uniq -c         # 日ごとの、締め出し
week | grep '"event":"order.confirmed"' | cut -c10-19 | uniq -c                 # 日ごとの、確定（txMillis、waitMillis は、行の中を見る）
```

```sh
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT last_value, is_called, 999999 - last_value AS remaining FROM order_number_seq"
docker exec bouquet-pure-db-1 psql -U bouquet_owner -d bouquet -tAc "SELECT relname, reltuples::bigint FROM pg_class WHERE relname IN ('customer_session','customer_login_attempt','order_draft')"
./bouquet check-orders
```

- `999999` を使い切ると、確定できなくなる。残りが 1 万を切ったら、本人に相談する。
- 数え方の `grep` の欄名（`txMillis` など）は、実際の出力の形（U1 の `OperationalLogFormat`）に合わせて、Code Generation で確かめてから手順書に書く。
