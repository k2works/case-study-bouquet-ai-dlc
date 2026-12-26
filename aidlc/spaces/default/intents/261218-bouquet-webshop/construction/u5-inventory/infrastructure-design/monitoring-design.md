# 様子の見方 - U5 在庫と入荷予定の入力

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 保存の数 | `inventory.stock.saved` の行の件数 | 決めない | 仕入スタッフが毎朝、在庫を入れているかを知る（NFR10.19） |
| 先に更新されて断った数 | `inventory.stock.conflicted` の行の件数 | 決めない | 同じ単品を同時に直す頻度を知る（NFR10.20） |
| 断りの数 | 断りのログの理由別の件数（`INVALID_INPUT`、`ALREADY_UPDATED` など） | 決めない | 入力の分かりにくさを知る（NFR10.21） |
| 使えるか、故障、かかった時間 | U1 と同じ | U1 と同じ | U1 と同じ |

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| CI の失敗 | U1 と同じ | 高 | GitHub の通知で、変更を出した人 |
| 表の変更が止まった | プログラムが始まらず、案内が出る（決まりの名前と SQL State） | 高 | 動かした人の画面。手順書の「表の変更が止まったとき」へ進む |
| 故障の増加 | なし。本番の環境を決めるときに、件数と期間を決める | なし | 同左 |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| U1 の 2 つ | 本番の環境を決めるときに決める | 同左 |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 出す先、残す期間、追い方 | U1 と同じ。1 回の操作は、問い合わせ番号で追う |
| U5 のログ | 単品の番号、数えた日、行の数、数量の合計、入荷予定の追加・修正・削除の件数、スタッフの番号だけ。スタッフの氏名、単品の名前は出さない（NFR6.15） |
| 表の変更が止まった案内 | 決まりの名前と SQL State だけ（NFR10.22） |
| 個人情報 | U5 は個人情報を持たない。CI の記録は誰でも読めるので、テストのデータに実在の氏名を使わない |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/security-design.md`
- `construction/u4-ordering/infrastructure-design/monitoring-design.md`
