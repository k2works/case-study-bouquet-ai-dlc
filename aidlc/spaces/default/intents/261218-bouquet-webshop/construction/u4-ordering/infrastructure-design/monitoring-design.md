# 様子の見方 - U4 注文と受注

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 受注の数 | `ordering.order.placed` の行の件数 | 決めない | 1 日の注文の数を知る（NFR10.13） |
| 取り消しの数 | `ordering.order.cancelled` の行の件数 | 決めない | 取り消しの多さを見る（NFR10.14） |
| 再送の数 | `ordering.order.replayed` の行の件数 | 決めない | 二重の送信が起きている頻度を知る（NFR10.15） |
| 断りの数 | 断りのログの理由別の件数（`TOO_EARLY`、`BOUQUET_STOPPED`、`ALREADY_UPDATED`、`CANCEL_TOO_LATE` など） | 決めない | 入力の分かりにくさや、販売停止の影響を知る |
| 範囲が空の断り | `TOO_EARLY` の `empty-window` の印の件数 | 決めない | 花材の入荷がずれていないかを見る |
| 古い確定用の番号の削除の数 | `ordering.submission.purged` の行の件数（1 件以上のときだけ出る。NFR10.17） | 決めない | 確定用の番号の記録が増え続けていないかを見る |
| 使えるか、故障、かかった時間 | U1 と同じ | U1 と同じ | U1 と同じ |

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| CI の失敗 | U1 と同じ | 高 | GitHub の通知で、変更を出した人 |
| 表の変更が止まった | プログラムが始まらず、案内が出る（制約の名前と重なった番号の数） | 高 | 動かした人の画面。手順書の「表の変更が止まったとき」へ進む |
| 故障の増加 | なし。本番の環境を決めるときに、件数と期間を決める | なし | 同左 |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| U1 の 2 つ | 本番の環境を決めるときに決める | 同左 |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 出す先、残す期間、追い方 | U1 と同じ。1 回の操作は、問い合わせ番号で追う |
| U4 のログ | 注文番号、受付方法、操作した種類と番号、消した件数だけ。氏名、住所、電話番号、メッセージ、確定用の番号、花束の名前と価格は出さない（NFR6.12） |
| 表の変更が止まった案内 | 決まりの名前と SQL State、重なった番号の数だけ。番号の値は出さない |
| 探す操作と直す操作 | 結果を画面に出すだけで、ファイルには残さない。確定用の番号の値は出さない |
| 個人情報 | CI の記録は、リポジトリが公開なので誰でも読める。テストのデータに実在の個人情報を使わない |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/security-design.md`
- `construction/u3-catalog/infrastructure-design/monitoring-design.md`
