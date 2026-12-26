# 動かす環境 - U6 在庫推移

U1 から U5 の環境をそのまま使います（Q1、Q2）。U6 は表を足さず、表の変更の手順も作りません。足すのは、速さを測る操作への S-07 の測定だけです。

## Deployment

| Facet | Choice | Rationale |
| :--- | :--- | :--- |
| 動かす形 | U1 と同じ。アプリは Gradle から直接、データベースだけを Docker で動かす | 新しいサーバーや部品は要らない |
| 通信 | U1 と同じ。`127.0.0.1` だけで待ち受ける。足すアドレス（`/staff/projection`）も同じ入口を使う | 外へ開くものは増えない |
| 保存 | U1 と同じボリューム。表も手順も足さない（V1〜V7 のまま） | 今あるデータに触れない（NFR8.57） |
| 環境 | 開発とテストの 2 つ | 最初のバージョンの範囲 |
| 環境の定義 | Compose、GitHub Actions、`.env.example` は変えない | 足すものがない |
| 大きさ | アプリのメモリーの上限 1 GiB、接続の数 10 のまま（待つ時間 3 秒） | S-07 の入口は取引の外で読むので、1 回の操作が同時に握る接続は 1 本まで。C6 の新しい取引も 1 本目になる（NFR8.53） |
| 負荷 | 20 人、90 日分の負荷テストは、U6 では行わず、Build and Test で行う | NFR1.33。U6 だけの負荷テストは行わない（U4、U5 と同じ） |
| 速さの測り方 | U1 の「速さを測る」（`measureSpeed`）に、次を足す。① 受注 9,000 件・単品 200 件で、数えた日が今日から 14 日前の単品の S-07 を開く、単品を切り替える ② 受注 36,500 件で、数えた日が 1 年前の単品の S-07 を開く、単品を切り替える ③ 計算だけの時間（数えた日が 14 日前、1 年前、2 年前） ④ C6 を外側の取引の中から呼んだ形（4 並列。ほかに接続を握る処理がない前提） | NFR1.31、NFR1.32、NFR1.35、NFR1.36。手元で測り、CI には含めない |

## Infrastructure Services

| Service | Role | Configuration | Notes |
| :--- | :--- | :--- | :--- |
| PostgreSQL 18（開発用、テスト用） | database | 版、ポート、設定は U1 と同じ | U6 は読むだけ。受注の出荷日の索引（V6 の `(出荷日, 状態)`）と、構成の行の主キー（注文番号）を、C5 が使う（NFR1.36）。C6 は新しい取引（読み取り専用、`repeatable read`）で読む（NFR8.53） |
| キャッシュ、待ち行列、検索の部品 | なし | 使わない | 結果は保存せず、開くたびに計算する（FR9.9） |

## 出庫予定の索引（NFR1.36、Q1）

- 今ある索引で足りる見込みです。受注は `(出荷日, 状態)` で範囲を絞り、構成の行は主キー `(注文番号, 行番号)` の注文番号で結ぶ。単品で引く索引は足さない。
- 表の手順（V8）は作りません。速さの測定で、数えた日が 1 年前（受注 36,500 件）の S-07 を開く操作が 2 秒を超えたときだけ、承認を得てから、新しい番号の手順で索引を足し、36,500 件で測り直します。
- この条件が起きたら、Code Generation の報告に、測った秒数と、足す索引の案を書いて、オーナーに伝えます。

## 手順書

`docs/operation/bouquet/` に、速さを測る節へ S-07 の測定（① 〜 ④）を足します。表の変更の節は、V8 を作らないので変えません。手順書はコードと同じ変更で直します。

## 安全の確認

| 変更 | 危なさ | 守り方 |
| :--- | :--- | :--- |
| S-07 は読むだけ | 使えない人が見る | 画面の入口で仕入スタッフと受注スタッフだけに許す（NFR5.35）。表への書き込みはない |
| C6 の読み取りの取引を直す（inventory） | U5 の保存と読み取りの振る舞いが変わる | U5 のテストの期待値は変えず、外側の取引の中から呼ぶテストと、保存と同時に読むテストを足して確かめる（NFR8.53） |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
| :--- | :--- | :--- | :--- |
| PostgreSQL、`.env.local`、Gradle の操作、CI | U1 | U2〜U8 | U1 の決まりのまま。U6 は何も足さない |
| inventory の表、ordering の表 | U5、U4 | U6 | U6 は、契約 C6、C5 の入口からだけ読む。表を直接読まない（NFR11.17） |
| catalog の単品の決まり | U3 | U6 | C3 の入口からだけ読む |

## Sources

- `nfr-design/` の 6 つの文書、`infrastructure-design-questions.md`（Q1、Q2）
- `functional-design/functional-spec.md`、`inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`
- `construction/u5-inventory/infrastructure-design/infrastructure-specification.md`
