# U4 の見守りの作り

もと: `observability-design.md`、`reliability-design.md`、`infrastructure-specification.md`。U1 から U3 の見守りをそのまま使い、足すことだけを書く。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 断った理由（1 日、操作の種類ごと） | `logs/` の `purchase.rejected`（理由: `invalid-input`、`changed-by-other`、`duplicate-submission`、`lock-timeout`） | `changed-by-other` が 5 件未満 | 2 人が同じ発注を同時に触っている |
| ロック、接続、同時の門の待ちきれ（1 日） | `purchase.rejected` の理由 `lock-timeout`（原因 `lock`、`connection`、`gate`、`deadlock`、待った時間つき） | 合わせて 3 件未満。原因 `deadlock` は 0 件 | 待ち（ロック 5 秒、門 5 秒）と、同時の門 8 件が足りているか。`gate` は、U1 の `BusyException` を U4 の入口が写したもので、U3 の廃棄、修正と門を取り合っている印にもなる。行き詰まりは押さえる順が崩れた印 |
| 二重の送信の印（1 日） | `purchase.duplicate-submission` | 目安なし | 画面の二重押しの多さ |
| 前後の不足を比べられなかった数（1 日） | `purchase.compare-skipped`（理由 `missing`、`invalid`、`read-failed`） | `read-failed` が 3 件未満 | 入荷の後の不足の読み取りの遅れ。`invalid` が出るときは、クエリの作りの不具合 |
| 発注の記録、入荷の記録の件数（1 日） | 操作の記録（4 つの種類。S11 で絞り込める） | 目安なし（仕入担当が見る） | 仕入の流れの手がかり |
| 今日の作業の未入荷、発注の見込みの読み込みの失敗（1 日） | `todo.source-failed`（種類「未入荷」「発注の見込み」） | 3 件未満 | 問い合わせの遅れ、接続の取り合い |
| 遅い問い合わせ（1 秒超） | U1 の警告（`ObservedDataSource`） | 発注の表の問い合わせが 1 日 3 件未満 | 索引が効いているか。規模が増えたときの早めの印 |
| 発注番号の使用量 | 数え場所の `last_number` | 900000 を超えたら見直す（上限 999999 の 90%） | 上限に達すると記録できない（BR21.9）。通常は 1 年およそ 36,500 件で、24 年以上先 |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| 発注、入荷の取引が行き詰まった | `lock-timeout` の原因が `deadlock`。1 件ごと | 高い | `logs/`。手順書の確かめ。押さえる順（単品、仕入先の行、発注、数え場所）が崩れていないかを見る |
| 入荷の前後の比較ができなかった | `purchase.compare-skipped` の理由 `invalid` | ふつう | `logs/`。確定には影響しない |
| 今日の作業の「未入荷」が読めない | 1 件ごと | ふつう | 使っている人の画面（「読み込めませんでした」と読み直し） |
| 発注の表か数え場所が読めない | 動いているかの確かめ（`/health/ready`）の失敗。`health.failed` の `probe` が `purchase_order` か `purchase_number_counter` | 高い | U1 の「つながらない」の画面と `logs/` の `health.failed`。U4 の表だけの不具合でも、仕組み全体が「つながらない」になる（意図した判断。`infrastructure-specification.md` の「確かめの拡張」） |
| 写しを戻した後に、発注と入荷予定が合わない | 戻した後の確かめで不一致。確かめは次の 4 つ（NFR9.10）。(1) 入荷待ちの発注のそれぞれに、同じ番号の入荷予定が 1 つある。(2) 発注の表にある番号（`purchase_order`）の入荷予定は、入荷待ちの発注のものだけで、入荷済み、取り消しの発注の入荷予定はない（発注の表に行がない入荷予定は、範囲の外として数えない）。(3) 入荷済みの発注のそれぞれに、入荷分の番号の入荷分が 1 つある。(4) 数え場所が、発注の表、入荷予定、入荷分の最大の番号以上 | 高い | `logs/`。手順書の確かめ。U8 が同じ基準で確かめ直す |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| U1 の 3 つ（失敗でない操作、2 秒以内、起動し直すまで） | U1 と同じ。U4 の画面も含めて数える | U1 と同じ |
| 発注、入荷、取り消し、日付変更が、確定か、正当な断り（入力の誤り、先に変わっていた、二重の送信）で終わった割合（`lock-timeout` と仕組みの失敗で終わらなかった割合） | 99.5% 以上 | 続く 30 日 |
| 今日の作業の画面が、「未入荷」を含む全部の種類を出せた割合 | 99% 以上（U3 と同じ） | 続く 30 日 |

SLO の目標値は、設計者の見積もりで、測っていない（`reliability-design.md` と同じ扱い）。事業責任者が、Code Generation の前に確かめる。

## Logs & Tracing

| 項目 | 内容 |
|---|---|
| 置き場所、残す期間 | U1 と同じ（`logs/`、30 日、1 GB） |
| 足す出来事 | `purchase.rejected`、`purchase.duplicate-submission`、`purchase.compare-skipped` の 3 つ（欄は `observability-design.md` のとおり。個人の情報は入れない）。`lock-timeout` は `purchase.rejected` の理由の 1 つで、原因と待った時間を付ける。取引が途中で失敗して戻ったときは、段の名前と例外の種類を付けて出す |
| 前の不足のクエリ | 要求の記録に、問い合わせの文字列が残る（U1 の `RequestFacts`）。中身は単品コード、日付、本数だけで、個人の情報ではない。4 KB 以内に絞る |
| 動いているかの確かめ | 更新と、発注の表と数え場所の表の読み取り（1 行ずつ）を、1 つの文にまとめる。文の時間切れ 1 秒が、そのまま全体の上限になる（3 文に分けない）。読めなければ U1 の失敗の答え。失敗のときだけ、読み取りを 1 つずつ試して、失敗した対象を `health.failed` の `probe` に付ける |
| 探し方 | 手順書の数え方の例に、上の 3 つの出来事と `lock-timeout` の数を足す |
| 処理を追う道具 | 入れない（U1 から U3 と同じ） |
| ダッシュボード | 作らない。`logs/` を数える。発注番号の使用量は、手順書の SQL の例 1 行で見る |
