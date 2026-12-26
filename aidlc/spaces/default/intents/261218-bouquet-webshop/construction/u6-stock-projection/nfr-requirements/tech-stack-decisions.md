# 技術の選択 - U6 在庫推移

U1 から U5 で承認された技術を、そのまま使います。新しい外部ライブラリも、新しい設定の項目も足しません。

## U6 で使うもの

| 用途 | 使うもの | 理由 |
| :--- | :--- | :--- |
| 計算 | 普通の Java のクラス（レコードと、状態を持たない関数）。フレームワークにも、データベースにも、時計にも頼らない | データベースなしで受入条件の数値をそのままテストにできる（ADR-001、NFR8.50） |
| 値の集め | C3、C6、C5 の入口を呼ぶ 1 つの部品。U5 の C6 は、同じ時点の内容で返す | 計算を読み取りから切り離す。読み取りの回数を一定にする（NFR1.34） |
| 出庫予定 | U4 の C5。単品の番号と出荷日の索引（U4 の索引。足りなければ新しい番号の手順で足す） | 受注の数が増えても読み飛ばせる（NFR1.36） |
| 使える最後の日 | U3 の Catalog の部品（C3）。日数の足し算は Catalog のみ | 日数の足し算を 1 か所に保つ（ADR-005） |
| 日付の扱い | 日本時間の日付を求める 1 か所の部品（U4、U5 と同じ） | 操作の初めに 1 回だけ「今日」を求める（NFR9.7） |
| 画面 | Thymeleaf と、U1 の `app.js`（なくても動く） | U1 の画面を直して使える。単品の選択は、JavaScript がなくても、選んで「表示する」を押せる |
| 表の変更 | 新しい表は足さない。索引が要るときだけ、Flyway の新しい番号の手順 | U1 から U5 の手順は書き換えない（NFR8.57） |

## 選ばなかったもの

| 分野 | 候補 | 選ばなかった理由 |
| :--- | :--- | :--- |
| 結果の扱い | 結果の表を作って保存する | FR9.9 に反し、保存した結果が古くなる（ADR-001） |
| 読み取り | 取っておく仕組み（キャッシュ） | 受注と在庫の変更が、すぐに表示へ効かなくなる |
| 計算 | データベースの集計（SQL）で計算する | 受入条件の数値をデータベースなしで確かめられず、ADR-001 に反する |
| 最初の単品 | 足りない日がある単品を探して出す | 開くたびにすべての単品を計算し、単品が増えると遅くなる（機能設計 Q1） |

## 保守の条件

| ID | 条件 | 確かめ方 |
| :--- | :--- | :--- |
| NFR11.16 | U1 の条件（行カバレッジ 80% 以上、警告 0 件、循環的複雑度 10 以下、部品の境目の検査）を、U6 を足した後も守る。計算の部分は、行カバレッジ 90% を目標にする | U1 と同じ「すべて確かめる」操作 |
| NFR11.17 | 計算の部分は、データベース、Spring、ほかの部品を import しない。C3、C6、C5 は入口の部品だけが呼ぶ。StockProjection は、在庫の表、入荷予定の表、受注の表を直接読まない | 部品の境目の検査（import の検査を含む） |
| NFR11.18 | 1 日の計算は、1 つの小さな関数に分け、循環的複雑度 10 以下を保つ | 静的検査（循環的複雑度） |

## Sources

- `construction/u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md`、`construction/u5-inventory/nfr-requirements/tech-stack-decisions.md`、`codekb/case-study-bouquet-ai-dlc/technology-stack.md`
- `inception/requirements-analysis/requirements.md`（NFR11）、`inception/contract-design/contract-summary.md`、`inception/domain-design/decisions.md`（ADR-001、ADR-005）
- `functional-design/functional-spec.md`、`functional-design/rules.md`、`nfr-requirements-questions.md`（Q1、Q2）
