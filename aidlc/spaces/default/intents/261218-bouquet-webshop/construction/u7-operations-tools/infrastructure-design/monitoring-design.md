# 様子の見方 - U7 手順書の道具

道具は 1 回で終わるので、動いている間の測定の仕組みは足しません。U1 と同じく、標準エラーのログで見ます。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 操作の数 | 道具の 1 行のログ（操作の名前、結果。NFR10.26） | 決めない | どの操作が、どれだけ動いたかを知る |
| 断りの数 | ログの結果が「断り」の行を、理由別に数える（NOT_FOUND、INVALID_INPUT、OPEN_ORDER_EXISTS、LAST_ACTIVE_STAFF。NFR10.28） | 決めない | 手順の間違いと、消去が止められた件を知る |
| 故障の数 | ログの結果が「故障」の行 | 0 を期待する | 表の形が古い、データベースに届かない、ロックの待ちを知る |
| かかった時間 | 手元の測定（`measureSpeed`）。道具のログには時間を足さない | NFR1.37 の目標 | 重い消去が遅くなっていないかを知る |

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
| 出す先 | 標準エラー（結果の行は標準出力）。ログは、操作の名前、結果、断りの理由、会員の番号、注文番号、日時だけ。操作者の名前も個人情報も入れない（NFR6.20） |
| 想定外の故障 | 例外の種類、場所、処理の番号だけ。例外の文面と SQL の引数は残さない（NFR6.21） |
| 残す期間、追い方 | U1 と同じ。本番の環境を決めるときに決める。1 回の操作は処理の番号で追う |

## Sources

- `nfr-design/observability-design.md`、`nfr-requirements/observability-requirements.md`
- `construction/u6-stock-projection/infrastructure-design/monitoring-design.md`
