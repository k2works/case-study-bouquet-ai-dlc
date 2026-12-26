# 様子の見方 - U9 在庫推移のグラフ

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 開いた数 | U1 の呼び出しごとの記録（S-07 の操作） | 決めない | グラフは S-07 の一部なので、開いた数は S-07 と同じ。グラフ専用の数は足さない |
| グラフを作れなかった数 | 想定外のエラーの記録（操作の名前は S-07 のもの） | 決めない | グラフだけが出ない故障を知る（NFR8.71） |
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
| U9 のログ | 想定外のエラーだけ、U1 の故障の記録のとおり（日時、操作の名前、起きた場所、問い合わせ番号）。グラフの値、日付、単品の名前は出さない |
| 速さ | 手元の `measureSpeed` と Build and Test の負荷テストで確かめる（NFR1.44、NFR1.45、NFR1.46）。動かしている間の測定は、本番の環境を決めるときに決める |
| 個人情報 | U9 は個人情報を持たない |

## Sources

- `nfr-design/security-design.md`、`nfr-design/logical-components.md`
- `construction/u8-phone-order/infrastructure-design/monitoring-design.md`
