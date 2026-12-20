# 様子の見方 - U3 商品の管理

U1 と同じく、`/health` と標準出力のログで見ます。数値を集める仕組みは足しません。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 商品の変更の数 | 変更のログ（`kind=change`）の件数 | 決めない | だれが、いつ、どの商品を変えたかを追う（NFR10.9） |
| 先に更新されていた断り | 断りのログ `ALREADY_UPDATED` の件数 | 決めない | 続けて増えたら、同じ商品を何人かで直していないかを見る |
| 販売停止で断った確定 | 断りのログ `BOUQUET_STOPPED` の件数 | 決めない | 販売を止めるときの、得意先への影響を知る |
| 行を待つ上限を超えた故障 | 故障のログのうち、操作が商品の修正か切り替えのもの | 1 件でも調べる | 長く押さえている保存がないかを見る |
| 使えるか、故障、かかった時間 | U1 と同じ | U1 と同じ | U1 と同じ |

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| CI の失敗 | U1 と同じ | 高 | GitHub の通知で、変更を出した人 |
| 表の変更が止まった | プログラムが始まらず、案内が出る | 高 | 動かした人の画面。手順書の「表の変更が止まったとき」へ進む |
| 故障の増加 | なし。本番の環境を決めるときに、件数と期間を決める | なし | 同左 |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| U1 の 2 つ | 本番の環境を決めるときに決める | 同左 |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 出す先、残す期間、追い方 | U1 と同じ。1 回の操作は、問い合わせ番号で追う |
| 変更のログ | 標準出力だけに出す。アプリを止めた後は残らないので、変更の履歴の代わりにはならない |
| 表の変更が止まった案内 | 決まりの名前と SQL State だけ。商品の名前は出さない。探す操作で調べる |
| 探す操作と直す操作 | 結果を画面に出すだけで、ファイルには残さない。商品の名前が出るので、公開の場所に貼る前に確かめることを手順書に書く |
| 個人情報 | 変更のログのスタッフは番号だけ。CI の記録は、リポジトリが公開なので誰でも読める |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/security-design.md`、`nfr-design/reliability-design.md`
- `construction/u2-accounts/infrastructure-design/monitoring-design.md`、`infrastructure-design-questions.md`（Q1、Q2）
