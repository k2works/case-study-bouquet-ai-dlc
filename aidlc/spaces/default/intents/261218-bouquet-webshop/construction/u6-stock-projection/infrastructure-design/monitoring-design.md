# 様子の見方 - U6 在庫推移

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 開いた数 | U1 の呼び出しごとの記録（S-07 の操作） | 決めない | 仕入スタッフ、受注スタッフが在庫推移を使っているかを知る。U6 の成功の行は足さない（NFR10.23） |
| 断りの数 | 断りのログの理由別の件数（LOGIN、ROLE、NOT_FOUND） | 決めない | 許可の間違いや、壊れたアドレスを知る（NFR10.25） |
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
| 出す先、残す期間、追い方 | U1 と同じ。1 回の操作は、問い合わせ番号で追う |
| U6 のログ | 想定外のエラーだけ、U1 の故障の記録のとおり（日時、操作の名前、起きた場所、問い合わせ番号）。個人情報、受注の情報、スタッフの氏名は出さない（NFR10.24、NFR6.18） |
| 速さ | Build and Test の負荷テストと、手元の `measureSpeed` で確かめる。動かしている間の測定は、本番の環境を決めるときに決める |
| 個人情報 | U6 は個人情報を持たない。CI の記録は誰でも読めるので、テストのデータに実在の氏名を使わない |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/security-design.md`
- `construction/u5-inventory/infrastructure-design/monitoring-design.md`
