# 様子の見方 - U2 アカウントと役割

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| ログインの停止の数 | 注意のログ `LOGIN_LOCKED` の件数 | 開発中は決めない | 続けて増えたら、でたらめな試しを疑う |
| 停止されたスタッフの断り | 注意のログ `STAFF_INACTIVE` の件数 | 1 件でも、心当たりを確かめる | 停止した人の利用に気づく |
| 掃除の失敗 | 注意のログ `CLEANUP_FAILED` の件数 | 1 件でも調べる | 古い記録がたまるのを防ぐ（NFR6.9） |
| 期限切れ | 断りのログ `SESSION_EXPIRED` の件数 | 決めない | 期限の 2 時間が短すぎないかを見る |
| 使えるか、故障、かかった時間 | U1 と同じ | U1 と同じ | U1 と同じ |

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| CI の失敗 | U1 と同じ | 高 | GitHub の通知で、変更を出した人 |
| ログインの停止が続く | なし。本番の環境を決めるときに、件数と期間を決める | なし | 同左 |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| U1 の 2 つ | 本番の環境を決めるときに決める | 同左 |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 出す先、残す期間、追い方 | U1 と同じ |
| 注意のログ | U1 の 3 種類と同じ書き方で、種類を `notice` とする |
| 個人情報 | メールアドレス、変えた値、鍵、スタッフの ID は残さない。CI の記録は、リポジトリが公開なので誰でも読める |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/security-design.md`、`nfr-design/scalability-design.md`
- `construction/u1-walking-skeleton/infrastructure-design/monitoring-design.md`、`infrastructure-design-questions.md`（Q1）
