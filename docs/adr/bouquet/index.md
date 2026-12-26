# bouquet — ADR

bouquet プロジェクトの ADR ドキュメントです。

## ドキュメント一覧

| ADR | 決定内容 | ステータス |
| :--- | :--- | :--- |
| [ADR-0001](./0001-mvp-vertical-slice.md) | MVP を在庫が一周する最小の縦切りに組み直す | 承認済み |
| [ADR-0002](./0002-customer-identification.md) | 得意先の識別を MVP の最小スライスとして前倒しする | 承認済み（認証方式は ADR-0007） |
| [ADR-0003](./0003-stock-availability-rule.md) | 在庫の「足りる」の判定式と在庫推移の計算 | 承認済み |
| [ADR-0004](./0004-modular-monolith-and-ports-adapters.md) | モジュラーモノリスとポートとアダプターを採用する | 承認済み |
| [ADR-0005](./0005-tech-stack.md) | Java・Spring Boot・MyBatis・Thymeleaf を採用し、JIG と SchemaSpy を導入する | 承認済み |
| [ADR-0006](./0006-jmolecules-annotations.md) | 設計の役割の宣言に jMolecules のアノテーションを採用する | 承認済み |
| [ADR-0007](./0007-authentication.md) | 認証に Spring Security を使い、パスワードと OTP の二段階認証とする | 承認済み（方針。細部は Bolt 3 の Plan Approval で確認） |
| [ADR-0008](./0008-master-update-policy.md) | マスタ（単品・商品）の更新は現在値だけを変え、確定したものは変えない。同時の更新は後勝ち | 承認済み |
| [ADR-0009](./0009-customer-without-login-and-destinations.md) | 電話の客はアカウントを持たない得意先として登録し、届け先は得意先ごとの履歴にして注文の成立で保存する | 承認済み |
| [ADR-0010](./0010-delivery-date-change.md) | 届け日の変更は申込と判断の 2 段。確定は申込 → 在庫 → 受注の条件つき更新を 1 トランザクションで行い、不可は変更回数に数えない | 承認済み |

## 補足

- 実ドキュメントを追加したら、この一覧を更新します。
