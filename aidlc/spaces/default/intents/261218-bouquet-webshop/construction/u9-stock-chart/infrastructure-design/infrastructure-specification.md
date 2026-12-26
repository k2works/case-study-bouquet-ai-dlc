# 動かす環境 - U9 在庫推移のグラフ

U1 から U8 の環境をそのまま使います（Q1、Q2）。U9 は表を足さず、表の変更の手順も作りません。足すのは、速さを測る操作への行と、手順書への短い追記だけです。

## Deployment

| Facet | Choice | Rationale |
| :--- | :--- | :--- |
| 動かす形 | U1 と同じ。アプリは Gradle から直接、データベースだけを Docker で動かす | 新しいサーバーや部品は要らない |
| 通信 | U1 と同じ。`127.0.0.1` だけで待ち受ける。S-07 のアドレスは変わらない（グラフは同じ画面の一部） | 外へ開くものは増えない |
| 保存 | U1 と同じボリューム。表も手順も足さない（V1〜V7 のまま。V8 は作らない） | 今あるデータに触れない |
| 環境 | 開発とテストの 2 つ | 最初のバージョンの範囲 |
| 環境の定義 | Compose、GitHub Actions、`.env.example` は変えない | 足すものがない |
| 大きさ | アプリのメモリーの上限 1 GiB、接続の数 10 のまま（待つ時間 3 秒） | グラフはデータベースに触れず、接続を握らない（NFR1.44） |
| 負荷 | 20 人、90 日分の負荷テストは、U9 では行わず、Build and Test で U6 と合わせて 1 回行う | NFR1.46 |
| 速さの測り方 | U1 の「速さを測る」（`measureSpeed`）の S-07 の測定に、グラフ用の値を作る時間と、テンプレートが SVG を書き出す時間の行を足す。U6 の測定（受注 9,000 件と数えた日が 14 日前の単品、受注 36,500 件と数えた日が 1 年前の単品）を、グラフを足した状態で再実行し、95 番目の値を出す。目標は U6 と同じ | 手元で測り、結果をコードの報告に書く。CI には秒数のテストを置かない（NFR1.44、NFR1.45） |

## Infrastructure Services

| Service | Role | Configuration | Notes |
| :--- | :--- | :--- | :--- |
| PostgreSQL 18（開発用、テスト用） | database | 版、ポート、設定は U1 と同じ | U9 は読み書きしない。グラフは U6 の結果の値から描く |
| キャッシュ、待ち行列、検索の部品 | なし | 使わない | グラフは、開くたびに描く |

## 手順書

`docs/operation/bouquet/` のセットアップ手順書の「テストと速さの測定」の節（`measureSpeed` の説明）に、グラフの時間の行が増えたことと、測り方（U6 の測定の再実行と、画面の外での測定）を短く足します（Q2）。`docs/operation/bouquet/index.md` の `measureSpeed` の行に、グラフの行を足したことを書きます。新しい手順書は作りません。所要時間の目安は、測った値に直します。

## 安全の確認

| 変更 | 危なさ | 守り方 |
| :--- | :--- | :--- |
| SVG を HTML に出す | 文字や属性に、実行される内容が混ざる | 文字は日付と整数と固定の文言だけ。許した要素と属性の一覧の外を出さない（NFR5.49、NFR5.50） |
| CSP | `style` 属性が止まり、棒が見えない | `style` を使わず、位置は SVG の属性、色は `app.css` のクラス。ブラウザーを使う画面テストで、CSP 違反 0 件と棒の表示を確かめる |
| S-07 の画面の部品の直し | U6 の表の表示を壊す | U6 の S-07 のテストを変えずに通す（`-Punit=u6` と `verifyAll`） |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
| :--- | :--- | :--- | :--- |
| PostgreSQL、`.env.local`、Gradle の操作、CI | U1 | U2〜U9 | U1 の決まりのまま。U9 は何も足さない |
| S-07 の結果（`ProjectionView`） | U6 | U9 | U9 は、画面の部品から、公開された型だけを読む。U6 の入口と計算は変えない |

## Sources

- `nfr-design/` の 3 つの文書、`infrastructure-design-questions.md`（Q1、Q2）
- `functional-design/functional-spec.md`、`nfr-requirements/` のすべての文書
- `construction/u8-phone-order/infrastructure-design/infrastructure-specification.md`
