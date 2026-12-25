# タグ一覧

テスト戦略（docs/design/bouquet/test_strategy.md 第 3 章）の規約。

| タグ | 意味 |
| :--- | :--- |
| `@US-nn` / `@AC-n` | ユーザーストーリーと受入条件 |
| `@happy-path` `@variant` `@negative` `@boundary` | 重要度・種類 |
| `@account` `@stock` `@order` `@procurement` `@shipping` `@catalog` `@customer` `@date-change` | Unit |
| `@phase1` `@phase2` `@phase3` | 段階（ADR-0001） |
| `@postgres` | 実 PostgreSQL（Testcontainers）で実行する |
| `@wip` | 作業中。完了時に外す |
| `@pending-<論点>` | 未決の論点（例: `@pending-論点7`）の合意待ち。解消したら外す |
| `@example-n` | ADR-0003 の例 n（確保の判定） |
| `@P1` `@P2` | Bolt 2 の決定（入荷の差異。P1: 受取数量で登録、P2: 差異で不足に転じても拒否しない） |
| `@concurrency` `@performance` `@atomicity` | 排他、性能（NFR-P-03）、原子性 |
| `@NFR-S-nn` | 非機能要件（セキュリティ）の受入条件 |
| `@phone` | 電話注文の代理登録（論点 9） |
