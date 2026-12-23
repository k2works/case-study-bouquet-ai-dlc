# U2 の見守りの作り

もと: `observability-design.md`、`reliability-design.md`、`infrastructure-specification.md`、`contract-summary.md`（K1）。U1 の見守りをそのまま使い、足すことだけを書く。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 写真の失敗（1 日） | `logs/` の `photo.store-failed` | 3 件未満 | 置き場所の空きか権限の問題 |
| 片付けで消せなかった枚数 | `photo.cleanup-finished` | 0 枚。2 日続いたら調べる | 写真がたまり続ける |
| 管理者でない人の試み（1 日） | `request.completed` の断った理由 `admin-only` | 3 件未満 | 権限の誤りか、いたずら |
| 写真の置き場所の大きさ | `photos/` の合計 | 5 GB | PC の空きを使い切らない |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 写真を置けない | 1 件ごと | ふつう | 使っている人の画面（BR9.3 の文） |
| 起動のときに写真の場所へ書けない | `photo.storage-unavailable` | ふつう | `logs/`。起動は続ける |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U2 の画面も含めて数える | U1 と同じ |
| 写真を選んだ保存のうち、仕組みの失敗でないもの | 99% 以上 | 続く 30 日 |

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB） |
| 足す出来事 | `observability-design.md` の 4 つと、`admin-only` の警告 |
| 探し方 | 手順書の数え方の例に、上の 4 つの数を足す |
| 処理を追う道具 | 入れない |
