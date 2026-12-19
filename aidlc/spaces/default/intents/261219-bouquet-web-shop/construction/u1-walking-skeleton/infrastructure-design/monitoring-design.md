# U1 の見守りの作り

もと: `observability-design.md`、`reliability-design.md`、`infrastructure-specification.md`。手元の PC で人が動かすため、見守りの仕組みを別に立てない。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 仕組みの失敗の割合（7 日） | `logs/` の `request.failed` と `request.completed` | 0.5% 未満 | 操作が失われている印 |
| 2 秒を超えた操作の割合（7 日） | `request.completed` の時間 | 5% 未満 | NFR1 を守れているか |
| 締め出しの数（1 日） | `login.locked` | 3 件未満 | 覚え違いか、いたずら |
| 1 秒を超えた問い合わせ | 遅い問い合わせの警告 | 1 日 10 件未満 | 索引の不足 |
| 記録の大きさ | `logs/` の合計 | 1 GB | PC の空きを使い切らない |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 起動できない | 60 秒以内に `/health/ready` が成功しない | 高い | `./bouquet start` の画面 |
| 入れ物が動いていない、保存場所を使えない | Docker の確かめが 3 回続けて失敗 | 高い | `./bouquet status` の画面 |
| 操作に失敗 | 1 件ごと | ふつう | 使っている人の画面（問い合わせ番号） |
| 自動の確認に失敗 | GitHub Actions が失敗 | 高い | push した人への GitHub の知らせ |

人を呼び出す知らせは作らない。使っている人が、その場で画面で気づけるためである。

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| 仕組みの失敗でない操作の割合 | 99.5% 以上 | 続く 7 日 |
| 2 秒以内に終わった操作の割合 | 95% 以上 | 続く 7 日 |
| 止まってから起動し直すまで | 10 分以内 | 起きるたび |

動いている時間の割合は、人が止めたり動かしたりするため、目標にしない。

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所 | `logs/bouquet.日付.json`。この PC の `logs/` を、仕組みの入れ物から書けるようにつなぐ |
| 残す期間 | 30 日、全体で 1 GB |
| 入れ物の標準出力 | Docker が持つ分は、10 MB を 3 つまで |
| 保存場所の記録 | 失敗と、1 秒を超えた待ち合いだけ。SQL の値は出さない |
| 探し方 | 問い合わせ番号で `logs/` を探す。手順書に例を書く |
| 処理を追う道具 | 入れない。仕組みは 1 つだけである |

動いているかの確かめは、Docker が 10 秒ごとに `/health/ready` を呼ぶ。数を並べた画面は作らず、手順書に 4 つの数を数える例を書く。
