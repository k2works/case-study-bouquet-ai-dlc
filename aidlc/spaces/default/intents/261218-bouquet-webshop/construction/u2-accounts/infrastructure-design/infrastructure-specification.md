# 動かす環境 - U2 アカウントと役割

U1 の環境をそのまま使います（Q1）。ここには、足すものと、変わらないことの確認だけを書きます。

## Deployment

| Facet | Choice | Rationale |
| :--- | :--- | :--- |
| 動かす形 | U1 と同じ。アプリは Gradle から直接、データベースだけを Docker で動かす | 新しいサーバーや部品は要らない |
| 通信 | U1 と同じ。`127.0.0.1` だけで待ち受ける。足す 4 つのアドレスも、同じ入口を使う | 外へ開くものは増えない |
| 保存 | U1 と同じボリューム。表は番号 4 の手順（V4）で足す | 今ある受注や会員を残す（NFR8.14） |
| 環境 | 開発とテストの 2 つ | 最初のバージョンの範囲 |
| 環境の定義 | Compose と GitHub Actions の設定ファイルは変えない | 足すものがない |
| 大きさ | アプリのメモリーの上限は 1 GiB のまま | 同時の計算を 8 回までにするので、計算に使う量は約 150 MiB まで |

## Infrastructure Services

| Service | Role | Configuration | Notes |
| :--- | :--- | :--- | :--- |
| PostgreSQL 18（開発用、テスト用） | database | 版、ポート、設定は U1 と同じ | 失敗の回数と期限も、ここに置く。接続の数は 10 のまま |
| キャッシュ（Redis など）、待ち行列、時刻の決まった処理 | なし | 使わない | 回数と期限はデータベース、掃除はログインのついでに行う |

## 設定

`apps/bouquet/.env.local` に 1 つ足します（Q2）。

| 項目 | 値の作り方 | 使うところ |
| :--- | :--- | :--- |
| `BOUQUET_LOGIN_FAILURE_KEY` | `setupDev` が、32 バイトの乱数から標準の Base64 で作る | アプリ、初期データの操作 |

- `setupDev` は、ファイルがあれば、足りない項目だけを末尾に足します。今ある値、並び、注意書きは変えません。足した項目の名前だけを画面に出します。
- 別のファイルに全部書いてから入れ替えます。本人だけが読める権限は保ちます。
- `.env.example` には、項目の名前と説明だけを書きます。
- アプリは `.env.local` を今と同じ読み方で読みます。Compose の設定は変えません。
- 自動テストは `.env.local` を読まず、動かすたびに鍵を作ります。CI にも鍵を登録しません。
- 鍵をなくしたときは、行を消して `setupDev` を動かすと、新しい鍵ができます。失敗の回数が 0 に戻るだけで、会員とログインには影響しません。

## 操作と手順書

操作は増やしません。`docs/operation/bouquet/` の「アプリケーション開発環境セットアップ手順書」に、次を足します。

| 足すこと | 内容 |
| :--- | :--- |
| U1 から使っている人の準備 | U2 の版を初めて動かす前に、`setupDev` を 1 回動かす |
| 起動しないとき | 鍵がないという案内が出たら、`setupDev` を動かす |
| 鍵の替え方 | 上の「鍵をなくしたとき」と同じ |
| 設定の一覧 | 鍵の行 |

ログインの停止を手で解く操作は、U7 で足します。それまでは 15 分待ちます。

## 安全の確認

| 変更 | 危なさ | 守り方 |
| :--- | :--- | :--- |
| 鍵を設定ファイルに置く | 鍵と失敗の記録の両方を見た人は、アドレスの候補を当てられる | `.gitignore`、本人だけの権限。鍵をデータベースに置かない。記録は 24 時間で消す |
| `setupDev` が今あるファイルを書き換える | 途中で止まると、パスワードをなくす | 別のファイルに書いてから入れ替える。足すだけで、今ある行が 1 文字も変わらないことを自動テストで確かめる |
| 表を足す | 今あるデータを壊す | 足すだけの手順にし、V3 までのデータで確かめる |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
| :--- | :--- | :--- | :--- |
| PostgreSQL、`.env.local`、Gradle の操作、CI | U1 | U2〜U8 | U1 の決まりのまま。U2 は項目と表を足すだけ |
| `setupDev` の「足りない項目を足す」働き | U2 | U3〜U8 | 以降のユニットは、`.env.example` に項目を足せば使える。乱数の作り方が違う項目は、作り方も足す |

## Sources

- `nfr-design/` の `performance-design.md`、`security-design.md`、`scalability-design.md`、`reliability-design.md`、`observability-design.md`、`logical-components.md`
- `functional-design/functional-spec.md`、`inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`
- `construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md`、`infrastructure-design-questions.md`（Q1、Q2）
