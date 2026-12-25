# タグ一覧

テスト戦略（docs/design/bouquet/test_strategy.md 第 3 章）の規約。

| タグ | 意味 |
| :--- | :--- |
| `@US-nn` / `@AC-n` | ユーザーストーリーと受入条件 |
| `@happy-path` `@variant` `@negative` `@boundary` | 重要度・種類 |
| `@stock` `@order` `@procurement` `@shipping` `@catalog` `@customer` `@date-change` | Unit |
| `@phase1` `@phase2` `@phase3` | 段階（ADR-0001） |
| `@postgres` | 実 PostgreSQL（Testcontainers）で実行する |
| `@wip` | 作業中。完了時に外す |
| `@pending-<論点>` | 未決の論点（例: `@pending-論点7`）の合意待ち。解消したら外す |
