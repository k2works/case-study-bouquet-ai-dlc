# U3 の見守りの作り

もと: `observability-design.md`、`reliability-design.md`、`infrastructure-specification.md`。U1 と U2 の見守りをそのまま使い、足すことだけを書く。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 今日の作業の読み込みの失敗（1 日） | `logs/` の `todo.source-failed`（種類つき） | 3 件未満 | 計算か問い合わせの遅れ、接続の取り合い |
| 廃棄の記録（1 日） | 操作の記録の廃棄 | 目安なし（仕入担当が見る） | 廃棄の多さが仕入の見直しの手がかり |
| 断った理由（1 日） | `stock.rejected`（`invalid-input`、`changed-by-other`） | `changed-by-other` が 5 件未満 | 2 人が同じ入荷分を同時に触っている |
| 二重の送信の印（1 日） | `stock.duplicate-submission` | 目安なし | 画面の二重押しの多さ |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 今日の作業の 1 つの種類が読めない | 1 件ごと | ふつう | 使っている人の画面（「読み込めませんでした」と読み直し） |
| 在庫の合計が合わない | 控えを戻した後の確かめで不一致 | 高い | `logs/`。手順書の確かめ（NFR9.9） |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U3 の画面も含めて数える | U1 と同じ |
| 今日の作業の画面が、全部の種類を出せた割合 | 99% 以上 | 続く 30 日 |

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB） |
| 足す出来事 | `todo.source-failed`、`stock.rejected`、`stock.duplicate-submission` の 3 つ。個人の情報は入れない |
| 探し方 | 手順書の数え方の例に、上の 3 つの数を足す |
| 処理を追う道具 | 入れない |
