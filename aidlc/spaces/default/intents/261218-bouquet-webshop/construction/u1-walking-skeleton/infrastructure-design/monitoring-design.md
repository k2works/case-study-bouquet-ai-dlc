# 様子の見方 - U1 最初に通す版

U1 は開発者のパソコンと CI だけで動くので、数値を集める仕組みや知らせる仕組みは入れません。`/health` と標準出力のログで見ます。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 使えるか | `/health` の答え（200 か 503） | 200 以外は使えない | データベースとのつながりが分かる |
| 故障の数 | ログの「故障」の件数 | 1 件でも調べる | 想定外の故障に気づく |
| 故障の割合 | ログの「呼び出し」のうち、結果の番号が 500 番台の割合 | 開発中は決めない | 本番で目標を決めるときの元にする |
| かかった時間 | ログの「呼び出し」の時間 | 95% が 1 秒以内（`performance-design.md` の測り方で測る） | NFR1.1、NFR1.2 |

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| CI の失敗 | `main` への Pull Request か、`main` に入ったときの確認が失敗した | 高 | GitHub の通知で、変更を出した人 |
| 動いているアプリの知らせ | なし | なし | 本番の環境を決めるときに決める |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| 使える時間の割合 | U1 では決めない。本番の環境を決めるときに、数値と期間を決める | 同左 |
| 呼び出しが成功した割合 | 同上 | 同左 |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 出す先 | 標準出力。ファイルには残さない |
| 残す期間 | 開発者のパソコンでは、画面を閉じるまで。CI では、GitHub の実行の記録として残る |
| 追い方 | 失敗の画面の問い合わせ番号で、ログを探す。プログラムは 1 つなので、分散の追跡は入れない |
| 表示の板 | なし |
| 個人情報 | CI の記録は、リポジトリを見られる人なら誰でも読める。`observability-design.md` の項目だけを残し、テストには例用の値だけを使う |

## Sources

- `nfr-design/observability-design.md`、`nfr-design/reliability-design.md`、`nfr-design/performance-design.md`、`nfr-design/security-design.md`
- `infrastructure-design-questions.md`（Q1）
