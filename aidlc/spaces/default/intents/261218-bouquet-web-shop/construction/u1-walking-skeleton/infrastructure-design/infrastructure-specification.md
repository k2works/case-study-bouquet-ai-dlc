# 動かす環境：U1 細く通す

アプリを、この PC の中だけで動かすための決めごとです。U1 で作り、9 つの単位すべてで使います。

もとにしたのは、[logical-components](../nfr-design/logical-components.md)、[security-design](../nfr-design/security-design.md)、[reliability-design](../nfr-design/reliability-design.md)、[performance-design](../nfr-design/performance-design.md)、[scalability-design](../nfr-design/scalability-design.md)、[observability-design](../nfr-design/observability-design.md)、[components](../../../inception/domain-design/components.md)、[functional-spec](../functional-design/functional-spec.md)、[contract-summary](../../../inception/contract-design/contract-summary.md) です。

## Deployment

| Facet | Choice | Rationale |
| :--- | :--- | :--- |
| compute model | PC の中の Java のプログラム 1 つ。組み立てた 1 つの jar を動かす | クラウドには置かない（project.md）。コンテナも使わない |
| networking topology | `127.0.0.1:8080` だけで待ち受ける（Q3） | PC の外からつながらない（NFR6.1） |
| storage strategy | `apps/bouquet/var/` の中のファイル（Q2） | すぐに見つかり、作り直せる |
| environments | ふだん使う環境と、試験用の環境の 2 つ。ステージングと本番はない | 試験は、毎回別の空のフォルダーと空いている番号を使い、ふだんのデータに触れない |
| IaC approach | なし。フォルダーと表は、アプリが起動のときに作る | 作るべき設備がない |
| resource sizing | Java のメモリーの上限は 512 MB | 8 人、受注 1,000 件には足りる見込み。PD5 と SC3 の測定で確かめる |

## Infrastructure Services

| Service | Role | Configuration | Notes |
| :--- | :--- | :--- | :--- |
| H2 2.5 | database | アプリの中から開く 1 つのファイル。`WRITE_DELAY=0`、`DB_CLOSE_ON_EXIT=FALSE`、番号の行や同じ行を待つ時間 3 秒、つなぎ 10 本（待つ時間 3 秒） | 複製なし。接続の口と管理画面は開かない |
| 動作の記録 | ファイル | 10 MB ごとに分け、合わせて 100 MB まで | [monitoring-design.md](monitoring-design.md) |
| 控え、順番待ち、検索、CDN、DNS、負荷を分けるもの | なし | なし | 使わない理由は PD と SC にある |

## Shared Infrastructure

| Shared Resource | Owner Unit | Consumer Units | Access Boundary |
| :--- | :--- | :--- | :--- |
| H2 のファイル | U1 | U2 から U9 | 表は部品ごとに持つ。ほかの部品の表を SQL で読まない（LC4） |
| `bouquet:*` のタスク | U1 | U2 から U9 | 検査を足すときは Maven の側に足し、タスクの名前は変えない |
| 待ち受ける番号 8080 | U1 | U2 から U9 | 1 つのアプリだけが使う |

## ファイルの置き場所

| 場所 | 中身 | git |
| :--- | :--- | :--- |
| `apps/bouquet/` | アプリのコード、試験、Maven の設定 | 入れる |
| `apps/bouquet/var/data/` | H2 のファイル | 入れない |
| `apps/bouquet/var/log/` | 動作の記録 | 入れない |
| `apps/bouquet/var/perf/` | 速さを測るためのデータと結果 | 入れない。結果のまとめは構築の記録に書く |
| `apps/bouquet/target/` | Maven が作るもの | 入れない |
| `ops/scripts/bouquet.js` | Gulp のタスク | 入れる |
| `docs/operation/bouquet/` | 使い方の手順書 | 入れる |

`.gitignore` に `apps/bouquet/var/` と `apps/bouquet/target/` を足します。

## タスク（Q1）

| タスク | すること | 中で動かすもの |
| :--- | :--- | :--- |
| `bouquet:start` | 組み立てて起動し、開くアドレスを示す。Ctrl+C で止める | Maven の組み立て（試験は省く）、Java |
| `bouquet:staff` | スタッフを登録する（W1） | 同じ jar を、登録の動かし方で動かす |
| `bouquet:reset` | 対象を示して確かめ、作り直す（W9、RD6） | 同じ jar を、作り直しの動かし方で動かす |
| `bouquet:verify` | 検査をまとめて動かす（LC5） | 1 つの Maven のコマンド |
| `bouquet:perf` | 速さと同時利用（PD5、SC3）、強制で終わらせる試験の繰り返し（RD4）を動かす | Maven の別の設定 |

- タスクは、Maven と Java を呼び、その成功と失敗をそのまま返すだけにする。業務の決まりを書かない
- 登録のパスワードは、アプリが端末から直接受け取る。タスクは、端末の入力をアプリに渡すだけで、中身を読まず、残さない
- 手順書には、Gulp を使わずに Maven と Java だけで動かす方法も書く

**前提とリスク**: Gulp を動かすには Node.js が要ります。PC には 22.23.4 があり、今の Gulp のタスクの一覧が出ることを確かめました。一方、`package.json` は 26 以上を求めているため、将来、道具を新しくしたときに 22 で動かなくなるおそれがあります。そのときも、Maven と Java で直接動かせます。

## 設定

環境変数で変えられるものです。決めていなければ、右の値を使います。

| 環境変数 | 意味 | ふだんの値 |
| :--- | :--- | :--- |
| `BOUQUET_PORT` | 待ち受ける番号 | 8080 |
| `BOUQUET_VAR_DIR` | データと記録の置き場所 | `apps/bouquet/var` |
| `BOUQUET_SHOP_CONTACT` | 画面に示す店の連絡先 | 架空の電話番号を、アプリの設定ファイルに書く |

- 秘密の値は 1 つもない
- 番号がほかのソフトに使われていれば、番号と、`BOUQUET_PORT` で変えられることを示して止まる
- 待ち受ける場所（127.0.0.1）は、環境変数で変えられるようにしない
- 店の連絡先が空なら、足りない設定の名前を示して止まる

## 保存のひとまとまりの決めごと

非機能の設計の見直しで、足りないと分かったものです。RD1 から RD3、PD2 とあわせて守ります。

| 操作 | 読み方（分離の水準） | 始める部品 | 理由 |
| :--- | :--- | :--- | :--- |
| 注文の確定 | READ COMMITTED | Ordering | 番号の行を待ったあとに、先にできた受注を読む（RD2） |
| 在庫の保存 | READ COMMITTED | Inventory | 待ったあとの版の番号と比べる（RD3） |
| 在庫推移を開く | SERIALIZABLE、読み取り専用 | InventoryProjection の手順の層 | 3 つの部品の読み取りを、始めた時点の内容にそろえる（PD2）。REPEATABLE READ では、あとから初めて読む表に途中の変更が混ざった。はじめに 2.5.252 で見つけ、依頼者が変更を決めた。固定した 2.2.224 でも、20 回中 20 回混ざり、SERIALIZABLE では 0 回だった（2026-12-19）。H2 の版を上げるときは、`DatabasePremiseTest` で確かめ直す |
| ほかの保存と読み取り | READ COMMITTED | データを持つ部品 | H2 のふだんの水準 |

- 在庫推移は、RD1 の「データを持つ部品が決める」の例外とする。呼ばれる 3 つの部品は、そのひとまとまりに加わる
- 試験: 在庫推移の読み取りの途中で、別のつなぎから在庫と受注を保存し、結果がすべて前の内容になることを確かめる。H2 で成り立つかは、コードの計画の Step 3 で、最初に確かめる

## 入り口の決めごと

これも見直しの指摘を受けたものです。

- `gateway` は、`checkSession` に渡すために時計を読む。時計を読めるのは、画面の部品、`gateway`、`bootstrap` の 3 か所とする（LC2 の 5、RD7）
- LC1 の図の矢印に、`gateway` から StaffAccess への呼び出しを加えて読む
- 誤りの画面を作る内部の転送は、ログインの確かめの対象にしない。得意先の画面で失敗したときは、得意先用の誤りの画面を示し、S1 に移さない。外から誤りの画面のアドレスを直接開いても、中身のない誤りの画面だけを示す
- 試験: 得意先の画面で、量の超過（413）と故障（500）を起こし、S1 に移らず、SD5 の設定が付いていることを確かめる

## 安全への影響

| 変えること | 影響 |
| :--- | :--- |
| 8080 で待ち受ける | 同じ PC を使うほかの利用者からは開ける。スタッフ用の画面はログインで守る |
| ファイルを作る | PC の利用者の権限で守る。暗号化はしない。架空のデータだけを置く |
| 公開の置き場からライブラリを取り寄せる | 版を 1 つに決めて書く。Maven が取り寄せたものの照合の値を確かめ、合わなければ失敗させる |

費用は 0 円です。有料のサービスは使いません。
