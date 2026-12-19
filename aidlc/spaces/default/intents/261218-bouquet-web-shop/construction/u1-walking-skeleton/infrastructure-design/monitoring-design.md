# 見守りの設計：U1 細く通す

[observability-design](../nfr-design/observability-design.md) の決めごとを、この PC でどう実現するかです。常時の見守りと知らせは置きません。使うときだけ起動し、使う人がその場で気づくためです。

## Metrics & KPIs

ふだんは集めません。次の数字を、`bouquet:perf` を動かしたときだけ測ります。

| Metric | Source | Threshold | Why it matters |
| :--- | :--- | :--- | :--- |
| 画面を開く時間（画面ごとに 20 回） | Chrome | 19 回以上が 2 秒以内 | NFR1.1、NFR1.3 |
| 確定、在庫の保存、ログインの時間（20 回） | Chrome | 19 回以上が 2 秒以内 | NFR1.2 |
| 8 人の同時利用での時間と失敗の数 | HTTP の試験（1 分間） | 操作ごとに 95% 以上が 2 秒以内、失敗 0 件 | NFR2.1 |
| 強制で終わらせたあとに残った保存 | 別のプログラムとして動かす試験 | 受注と在庫で、それぞれ 10 回中 10 回 | NFR3.3 |
| ログインの名前の有無による時間の差 | HTTP の試験（20 回ずつ） | 真ん中の値の差が、短いほうの 20% 以内 | NFR5.4 |

結果は、日付、PC の CPU とメモリー、ブラウザーの版と一緒に残します。

## Alerts

| Alert | Condition | Severity | Routes to |
| :--- | :--- | :--- | :--- |
| 起動できない | 番号が使われている、ファイルを開けない、表の形が違う、設定が足りない | 止まる | 起動した人の端末に、理由と直し方を示す |
| 操作の故障 | 業務の操作が例外で終わる | ERROR | 使った人の画面に、次にすることと問い合わせの番号を示す |

自動で知らせる先は置きません。

## SLIs / SLOs

| SLI | SLO target | Measurement window |
| :--- | :--- | :--- |
| なし | 置かない | 稼働率の目標を決めていないため（[functional-spec](../functional-design/functional-spec.md) のもとの要件） |

## Logs & Tracing

| 項目 | 決めたこと |
| :--- | :--- |
| 場所 | `apps/bouquet/var/log/bouquet.log`。分けた古いファイルも同じ場所に置く |
| 大きさ | 1 つ 10 MB、合わせて 100 MB まで。超えたら古いものから消す |
| 形 | 1 行に 1 つのできごと（OD2）。日時は日本時間 |
| 端末 | 同じ内容を出す |
| 入れないもの | 個人情報、パスワード、ログイン中の印、例外の文、アドレスの `?` から後ろ |
| 追跡 | 操作ごとの番号（OD1）だけ |

### 故障を調べる手順

1. 画面の「問い合わせの番号」を控える
2. `bouquet.log` を、その番号で検索する
3. `op`（操作の名前）、`cause`（例外の型）、`at`（起きた場所）を見る
4. 直せないときは、アプリを止め、`bouquet:reset` でデータを作り直す

この手順は、`docs/operation/bouquet/` の手順書にも書きます。

部品の一覧（[components](../../../inception/domain-design/components.md)）のどの部品も、記録は共通の部品を通して書きます。そのため、単位が増えても、この文書の決めごとは変わりません。受け渡し（[contract-summary](../../../inception/contract-design/contract-summary.md)）の CT1 の故障の知らせが、ERROR の行と 1 対 1 で対応します。
