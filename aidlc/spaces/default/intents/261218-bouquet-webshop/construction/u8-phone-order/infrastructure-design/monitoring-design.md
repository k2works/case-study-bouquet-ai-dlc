# 様子の見方 - U8 電話注文の代行登録

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 電話注文の登録の数 | 登録の記録（受付方法「電話」、スタッフの番号。NFR10.29） | 決めない | 電話注文が使われているかと、誰が登録したかを知る |
| 同じ番号の 2 回目の数 | 2 回目の記録（NFR10.30） | 決めない | 押し直しや戻って送り直す人が多いかを知る。多ければ画面を直す |
| 断りの数 | 断りのログの理由別の件数（範囲の外、`NO_WINDOW`、販売停止、期限切れ、役割が合わない。NFR10.31） | 決めない | 花材の入荷が遅い花束や、許可の間違いを知る |
| 使えるか、故障、かかった時間 | U1 と同じ | U1 と同じ | U1 と同じ |

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| CI の失敗 | U1 と同じ | 高 | GitHub の通知で、変更を出した人 |
| 故障の増加 | なし。本番の環境を決めるときに、件数と期間を決める | なし | 同左 |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| U1 の 2 つ | 本番の環境を決めるときに決める | 同左 |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 出す先、残す期間、追い方 | U1 と同じ。1 回の操作は、問い合わせ番号で追う。残す期間は、本番の環境を決めるときに決める（それまで電話注文は本番に出さない） |
| U8 のログ | 登録の記録と断りの記録は、`nfr-design/observability-design.md` のとおり。氏名、電話番号、住所、メッセージ、確定用の番号は出さない（NFR6.23） |
| 速さ | Build and Test の負荷テストと、手元の `measureSpeed` で確かめる（NFR1.40、NFR1.41）。動かしている間の測定は、本番の環境を決めるときに決める |
| 個人情報 | CI の記録は誰でも読めるので、テストのデータに実在の氏名と電話番号を使わない |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/security-design.md`
- `construction/u6-stock-projection/infrastructure-design/monitoring-design.md`
