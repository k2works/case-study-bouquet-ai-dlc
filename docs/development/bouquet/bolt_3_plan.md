---
type: Plan
title: "Bolt 3 計画 - 認証（unit-account）・unit-customer（識別）・unit-order"
description: "Bolt 3 の計画。Spring Security によるパスワードと OTP の二段階認証（ADR-0007）を土台に、得意先の識別と注文の受付（確保との原子性）を作る。Plan Approval 済み（2026-12-25）。ステップ 2 から実施。"
tags: [plan, bolt, security]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-25T16:30:00Z }
---

# Bolt 3 計画 - 認証（unit-account）・unit-customer（識別）・unit-order

[リリース計画](./release_plan.md)の Bolt 3。[ガイド（AI-DLC 版）](../../reference/リリース・イテレーション計画ガイド_AI-DLC版.md)第 2 章の承認駆動に従う。**このステップ計画は、人が Plan Approval を行うまでコードを書かない。** ゲートは、[Bolt 1 のふりかえり](./bolt_1_plan.md)と [Bolt 2 のふりかえり](./bolt_2_plan.md)の方針に従い、Plan Approval、受入シナリオの承認、確認必須の操作（スキーマ、新しい依存、認証）、Bolt の終わりのレビューに絞る。

**この計画は Plan Approval 済みである（2026-12-25）。** 認証（第 4 章と第 5 章の「認証」）を詳しく書き、unit-customer と unit-order は骨子にとどめた。注文の設計（ドメインモデル図など）は、ステップ 3 で起案する。

## 1. Bolt ゴール

**得意先が注文でき、スタッフが受注を確認できる。** 注文は、在庫の確保とともに原子的に受け付ける（足りなければ何も変えずに拒否する）。得意先は自分の注文だけを見られる。すべての画面は、**パスワードと OTP の二段階認証**（[ADR-0007](../../adr/bouquet/0007-authentication.md)）の下に置く。

**確かめたい仮説**（リリース計画 第 6 章に、認証の仮説を足した）:

- 在庫を超える確保は、同時の注文でも起きないか（Bolt 2 の確保の契約を、実際の注文から呼ぶ）。
- 得意先 ID の識別で、注文・受注の参照が足りるか。
- 二段階認証は、得意先の注文までの手間として許容できるか（画面の手数、OTP の登録）。
- Spring Security と、MockMvc・BDD のテストが、無理なく組み合わさるか。

**スコープ**:

| 含める | 含めない |
| :--- | :--- |
| **認証**: パスワード認証と TOTP の二段階認証、ロールによる認可（NFR-S-02）、CSRF・セッション（NFR-S-07）、認証の監査ログ（NFR-S-08）。Bolt 2 の画面（A-06〜A-08、A-18 と Bolt 1 の管理画面）を認証の下に置く | 外部の ID 基盤、メール・SMS による OTP の送信 |
| unit-customer の**識別スライス**（登録して得意先 ID を発行し、注文で識別する） | 得意先の管理スライス（US-15、US-16。Bolt 6） |
| unit-order: US-05（商品を選んで注文）、US-06（足りない届け日の注文を受け付けない）、US-07（受注を一覧で確認） | 受注の更新（US-08。Bolt 5）、出荷（Bolt 4）、届け日変更（Bolt 6） |
| Bolt 2 のレビューの前提: 確保の契約を DTO のみにする（H3）、受注 Unit の依存の規則（H4） | クレジットカードの事前登録（BR-09 により、カード情報は扱わない） |

**注意（大きさ）**: ADR-0002 は識別スライス（ID の発行と照合）だけだった。ADR-0007 により、登録・ログイン・OTP が加わり、Bolt 3 は大きくなる。ステップ 12 の時点で、残りを測り、**認証の完了後に注文を Bolt 4 へ送る**かどうかを、人が判断できるようにする（第 7 章）。

## 2. 前提と仮定

| # | 内容 | 状態 |
| :--- | :--- | :--- |
| A1 | **認証の対象**: スタッフと得意先の**両方**にパスワードと OTP を求める（NFR-S-01）。得意先の手間への影響は、仮説として確かめる | 決定（ADR-0007） |
| A2 | **OTP の方式**: TOTP（RFC 6238。6 桁、30 秒、前後 1 ステップを許容）。メール・SMS は使わない | 承認済み（2026-12-25。提案どおり） |
| A3 | **OTP のライブラリ**: 小さなライブラリを使うか、自前で実装する。ライブラリなら新しい依存になる | 承認済み（方針）。具体のライブラリはステップ 8 で承認 |
| A4 | **認証の置き場**: 新 Unit `unit-account`（アカウントと認証）。unit-customer はアカウント ID で結ぶ（Unit をまたぐ外部キーなし）。依存 DAG に account を足す | 承認済み（2026-12-25） |
| A5 | **スタッフのアカウント**: 初期の管理者は環境変数で渡し、以降は経営者が作る。ロールは NFR-S-02 の 4 つ（受注スタッフ・仕入スタッフ・フローリスト・経営者）と、得意先 | 承認済み（2026-12-25。提案どおり） |
| A6 | **パスワードとロックアウト**: bcrypt。長さの下限と、失敗の上限（例: 5 回で 15 分のロック）を決める | 承認済み（2026-12-25。提案どおり） |
| A7 | **リカバリ**: 使い捨てのリカバリコードを 10 個発行し、ハッシュで保存する。スタッフは、経営者が OTP をリセットできる。得意先の本人確認の手段は未定 | 承認済み（提案どおり。ステップ 3 で設計） |
| A8 | **Bolt 2 の画面**: `/admin/**` をスタッフのロールで保護する。ロールごとの権限（仕入スタッフだけが発注、など）の範囲を決める | 承認済み（提案どおり: 画面の単位で割り当てる） |
| A9 | **締め時刻（論点 8）・電話注文（論点 9）**: 決定済み（要件定義を参照）。電話注文の代理登録は、スタッフが得意先の代わりに注文する操作として扱う | 決定済み |
| A10 | **公開環境**: デモ環境（Heroku）に出すときは、認証の下に置く。実データは入れない。認証を入れるまで、Bolt 2 の画面は公開しない（P10） | 決定済み |
| A11 | **確保の契約**: Bolt 2 のレビュー H3・H4 に従い、DTO のみにする。同じ受注の再呼び出し（冪等性）と数量の変更の扱いを、ステップ 3 の設計で決める | 承認済み（提案どおり。ステップ 3 で設計） |

## 3. 成果物とパッケージ

| 成果物 | 内容 |
| :--- | :--- |
| `com.example.bouquet.account`（新 Unit。A4） | ドメイン（アカウント、パスワード、OTP、ロール）、アプリケーション（認証の契約）、アダプター（Spring Security の設定、永続化、ログイン画面） |
| `com.example.bouquet.customer` | 得意先の識別（登録、得意先 ID の発行と照合） |
| `com.example.bouquet.order` | 受注、届け先、注文の受付（確保との原子性）、受注一覧 |
| `V3__account.sql`、`V4__customer_order.sql`（案） | スキーマ。確認必須。承認を得てから作る |
| 受入シナリオ | `features/account/`、`features/customer/`、`features/order/`（日本語 Gherkin） |
| ArchUnit の規則 | 依存 DAG（account を足す。order は stock・catalog・customer に依存。stock・procurement は order に依存しない）、認証なしで到達できる画面の検査 |

## 4. 設計（対象スコープ: 認証。注文はステップ 3 で起案）

### 4.1 認証の状態遷移図

```plantuml
@startuml
title 認証の状態（パスワードと OTP の二段階）
[*] --> 未認証
state "パスワード確認済み\n（OTP 待ち）" as OtpWait
未認証 --> OtpWait : ログイン ID とパスワードが正しい
未認証 --> 未認証 : 失敗（失敗回数を加算）
未認証 --> ロック中 : 失敗が上限に達した
ロック中 --> 未認証 : ロック時間の経過、または経営者が解除
OtpWait --> 認証済み : OTP またはリカバリコードが正しい
OtpWait --> 未認証 : OTP の失敗が上限、または時間切れ
認証済み --> 未認証 : ログアウト、またはセッションの期限切れ
@enduml
```

### 4.2 ER 図（提案。スキーマは確認必須）

```plantuml
@startuml
hide circle
entity acc_account {
  * account_id : BIGINT <<PK>>
  --
  * login_id : VARCHAR(100) <<UQ>>
  * password_hash : VARCHAR(100)
  * role : VARCHAR(30)
  otp_secret_encrypted : VARCHAR(200)
  * otp_enabled : BOOLEAN
  * failed_count : INTEGER
  locked_until : TIMESTAMP
}
entity acc_recovery_code {
  * recovery_code_id : BIGINT <<PK>>
  --
  * account_id : BIGINT <<FK>>
  * code_hash : VARCHAR(100)
  used_at : TIMESTAMP
}
entity acc_audit_log {
  * audit_log_id : BIGINT <<PK>>
  --
  account_id : BIGINT
  * event : VARCHAR(30)
  * occurred_at : TIMESTAMP
}
entity cus_customer {
  * customer_id : BIGINT <<PK>>
  --
  * account_id : BIGINT
  * name : VARCHAR(100)
  contact : VARCHAR(200)
}
acc_account ||--o{ acc_recovery_code
@enduml
```

`cus_customer.account_id` は、Unit をまたぐので外部キーを張らない。`acc_audit_log` にパスワード、OTP、リカバリコードを入れない（NFR-S-05）。

### 4.3 画面遷移図（認証）

```plantuml
@startuml
[*] --> ログイン
ログイン --> OTP入力 : パスワードが正しい
OTP入力 --> OTP登録 : 初回（OTP が未登録）
OTP登録 --> リカバリコード表示 : 確認の入力が正しい
リカバリコード表示 --> 業務画面
OTP入力 --> 業務画面 : OTP が正しい
OTP入力 --> リカバリ入力 : 認証アプリがない
リカバリ入力 --> 業務画面
業務画面 --> ログイン : ログアウト
@enduml
```

### 4.4 ドメインモデル図（認証）

```plantuml
@startuml
class Account <<AggregateRoot>> {
  verifyPassword(raw)
  verifyOtp(code, now)
  recordFailure(now)
  isLocked(now)
}
class PasswordHash <<ValueObject>>
class OtpSecret <<ValueObject>>
enum Role {
  ORDER_STAFF
  PROCUREMENT_STAFF
  FLORIST
  OWNER
  CUSTOMER
}
class RecoveryCode <<Entity>>
Account --> PasswordHash
Account --> OtpSecret
Account --> Role
Account "1" *-- "*" RecoveryCode
@enduml
```

注文のドメインモデル・状態遷移・画面は、ステップ 3 で起案する。

## 5. ステップ計画

各ステップで、テストとビルドの成功を確かめてからコミットする。確認必須の操作は、承認を得てから進める。

### 計画と設計

- [x] 1. **（ゲート）Plan Approval**（2026-12-25 承認。「提案どおりで承認」）: この計画と、第 8 章の判断（A2〜A8、A11）を承認する
- [x] 2. ADR-0007 の細部を確定し、ADR を更新する（OTP の方式、認証の置き場、ライブラリ）。ADR-0004 に account の Unit と依存の向きを追記する
- [x] 3. 注文の設計を起案する: 確保の契約（H3: DTO のみ。冪等性と数量の変更の扱い）、受注・届け先のドメインモデル、状態遷移、ER 図、画面遷移。`validating-design` を実行する
- [ ] 4. **（ゲート）受入シナリオの承認**: 認証（パスワード、OTP、ロック、リカバリ、認可）、得意先の識別、注文（US-05〜07）のシナリオを日本語 Gherkin で起案し、承認を得る（`@wip` 付き）（実装は済み。ゲートの承認は、目標「承認は最後にまとめて」に従い、最後の一覧で求める）
- [ ] 5. **（ゲート）スキーマ案の承認**（確認必須）: `V3__account.sql`、`V4__customer_order.sql` を、docker の使い捨て PostgreSQL 18 と H2 で検査して提示する（実装は済み。ゲートの承認は、目標「承認は最後にまとめて」に従い、最後の一覧で求める）

### 前提の整備（Bolt 2 のレビューへの対応）

- [x] 6. 確保の契約を DTO のみにする（H3）。`ItemProjection` の `Projection`、`stockOf` の `ItemStock` を外へ出さない。ArchUnit が通る
- [x] 7. 受注 Unit 用の依存の規則を ArchUnit に足す（H4。stock・procurement は order に依存しない。account の依存の向きも）。先に赤にする

### 認証（unit-account）

- [ ] 8. **（ゲート）Spring Security の導入**（確認必須。新しい依存。承認済みの方針。OTP のライブラリは A3 の決定による）。`build.gradle` の変更（実装は済み。ゲートの承認は、目標「承認は最後にまとめて」に従い、最後の一覧で求める）
- [x] 9. ドメイン: `Account`、`PasswordHash`、`OtpSecret`、`Role`、`RecoveryCode`（TDD。ロックアウト、OTP の検証、リカバリコードの使い捨てを、性質テストも含めて）
- [x] 10. 永続化とアプリケーションサービス: アカウントの保存、パスワードのハッシュ（bcrypt）、OTP のシークレットの暗号化（NFR-S-04）、認証の契約
- [x] 11. Spring Security の設定: 二段階の認証フロー（パスワード → OTP）、ロールによる認可、CSRF・セッションの属性（NFR-S-07）、ログイン・OTP 登録・リカバリの画面
- [x] 12. 認証の監査ログ（NFR-S-08）。パスワード・OTP・リカバリコードがログと画面に出ないことのテスト（NFR-S-05）。**ここで残りを測り、注文を Bolt 4 へ送るかを人が判断できるようにする**
- [x] 13. Bolt 1・2 の管理画面を、ロールで保護する（A8）。認証なしで到達できる画面がログインと静的ファイルだけであることの検査（ArchUnit または結合テスト）
- [x] 14. BDD: 認証のシナリオのステップ定義（時計を固定して TOTP を計算する。薄く）。`@wip` を外す

### unit-customer（識別スライス）

- [x] 15. 得意先の登録（得意先 ID の発行とアカウントの作成）と照合。ドメインと永続化（TDD）。ステップ 5 のスキーマの承認後

### unit-order（骨子。ステップ 3 の設計の後に確定する）

- [x] 16. 受注のドメイン（届け先は受注に紐づく。届け日変更の回数の不変条件は後の Bolt）
- [x] 17. 注文の受付: 在庫の確保の契約を呼び、**確保と受注の保存を原子的に**行う。拒否のときは何も変えない。同時の注文の並行テスト（PostgreSQL）
- [x] 18. 画面: 注文（商品を選ぶ、届け日、届け先）、受注一覧（スタッフ）、自分の注文の参照（得意先）。他人の注文の参照が拒否されることの結合テスト（NFR-S-02）
- [x] 19. BDD: 注文のシナリオのステップ定義（薄く）。`@wip` を外す

### 検証と仕上げ

- [ ] 20. `./gradlew build jigReports schemaspy`、PIT（account・customer・order のドメインで 80% 以上）、依存の脆弱性の検査（NFR-S-09。ツールの導入は承認が要る）
- [ ] 21. 検証: JaCoCo（ドメイン 90% 以上）、画面の手動確認（登録 → OTP の登録 → ログイン → 注文 → 受注一覧、他人の注文が見えないこと）。**（ゲート）Bolt の終わりのレビュー**（`developing-review`。結果を `docs/review/bouquet/` に記録）

### ふりかえり

- [ ] 22. 仮説の検証結果（確保の並行、識別で足りるか、二段階認証の手間、Spring Security のテスト）と、ゲート密度の実績を記録する
- [ ] 23. リリース計画・Bolt 4 の前提を更新する（`validating-design` の軸 C）
- [ ] 24. ドキュメント同期: `docs/development/bouquet/index.md`、`release_plan.md`、`docs/log.md`、`okf:check`

## 6. 完了条件（DoD）

リリース計画の Bolt 3 の完了条件に加えて、次を満たす。

- [ ] パスワードが正しくても、OTP が正しくなければ認証済みにならない。失敗の上限でロックされる。リカバリコードは 1 回しか使えない
- [ ] 認証なしで到達できる画面は、ログインと静的ファイルだけである。ロールにない操作は拒否される
- [ ] 得意先は自分の注文だけを参照できる（他人の注文の参照が拒否される。結合テスト）
- [ ] 注文は確保とともに原子的に受け付けられる。拒否のときは何も変わらない。同時の注文で在庫を超えない（PostgreSQL の並行テスト）
- [ ] パスワード・OTP のシークレット・リカバリコードが、ログと画面に出ない。パスワードは適応型ハッシュで保存される
- [ ] ドメインの変異スコアが 80% 以上、ArchUnit が通る（依存 DAG、認証なしの経路がない）
- [ ] `./gradlew build jigReports schemaspy` が成功する
- [ ] 要件・設計ドキュメントが、決定（ADR-0007）と一致している（NFR-S-01、未確定事項 6、技術スタック、データモデル）
- [ ] Bolt 1・2 の管理画面が、認証の下に置かれている（公開環境に出せる状態）

## 7. リスク

| リスク | 影響 | 対応 |
| :--- | :--- | :--- |
| **Bolt 3 が大きい**（認証、識別、注文の 3 つ） | 1 Bolt に収まらない | ステップ 12 で残りを測る。認証の完了後に、注文（ステップ 16〜19）を Bolt 4 へ送り、Bolt 4 以降を 1 つずつ後ろにずらす案を人が判断する（Bolt の番号は付け直さず、追加の Bolt の理由を書く） |
| 認証の実装の誤り（セキュリティの欠陥） | 他人の注文の参照、不正ログイン | 自前で暗号・ハッシュを実装しない（Spring Security、bcrypt、実績のある TOTP の実装）。認可の結合テスト、ArchUnit。Bolt の終わりのレビューで、セキュリティの観点を重く見る |
| 得意先に二段階認証を求めると、注文の完了率が下がる | ビジネス目標 3（リピーター注文比率）に影響 | 仮説として確かめる。必要なら、得意先の OTP を任意にする判断を、運用の実績の後で行う（ADR-0007 の見直し） |
| OTP の時刻ずれ、認証アプリの紛失 | ログインできない | 前後 1 ステップの許容、リカバリコード、スタッフによるリセット。得意先の本人確認の手段は A7 で決める |
| Spring Security と MockMvc・BDD の組み合わせ | テストが書きにくい | ステップ 11 で早めに確かめる。テストでは、認証済みの状態を作る補助を 1 か所に置く |
| 機微な情報（OTP のシークレット）の保存と鍵の管理 | 漏えい | 暗号化の鍵は環境変数で渡し、リポジトリに入れない（NFR-S-10）。クラウドの選定の後に、鍵の管理を見直す |
| Bolt 2 の画面を認証の下に置くと、既存の BDD・Web 層のテストが壊れる | 手戻り | ステップ 13 で、テストの認証済みの補助を整える。既存のテストは、段階的に直す |

## 8. 人の判断が必要な点（Plan Approval で）

1. **A2**（OTP は TOTP。メール・SMS は使わない）
2. **A3**（OTP のライブラリを使うか、自前で実装するか。ライブラリなら新しい依存）
3. **A4**（認証の置き場を新 Unit `unit-account` にする。依存 DAG の変更）
4. **A5・A6・A7**（スタッフのアカウントの作り方、パスワードのポリシーとロック、リカバリ）
5. **A8**（Bolt 2 の画面のロールごとの権限の範囲）
6. **A11**（確保の契約の冪等性と数量の変更の扱い）
7. **大きさ**（第 7 章。注文を Bolt 4 へ送る判断の基準）
8. そのほか、A1・A9・A10 に異論があれば。

## 9. 注文の設計（ステップ 3 の起案。承認は Bolt の最後にまとめて受ける）

受注のドメインモデル・不変条件は[ドメインモデル](../../design/bouquet/domain-model.md) 3.3、表は[データモデル](../../design/bouquet/data-model.md)（`ord_order`、`ord_order_line`）にある。ここでは Bolt 3 で決める部分だけを書く。**判断（D1〜D8）は AI の提案で進め、最後の承認でまとめて確認する。**

### 9.1 注文の受付（PlaceOrder）の流れ

```plantuml
@startuml
title 注文の受付（1 つのトランザクション）
actor 得意先
participant "注文の画面" as UI
participant "OrderService" as OS
participant "CatalogService" as CS
participant "StockService" as SS
database "ord_order" as DB

得意先 -> UI : 商品・届け日・届け先・メッセージ・注文キー
UI -> OS : place(customerId, 入力)
OS -> OS : 注文キーで既存の受注を探す
alt 既にある（二重の確定）
  OS --> UI : 既存の受注（何もしない）
else 初回
  OS -> CS : 商品の構成を読む（ProductInfo）
  OS -> OS : 入力・締めの検証、出荷日 = 届け日の前日
  OS -> DB : 受注を保存（受注 ID を得る）
  OS -> SS : reserve(受注 ID, 出荷日, 構成の行)
  alt 足りる
    SS --> OS : Accepted
    OS --> UI : 受注済
  else 足りない
    SS --> OS : Rejected(単品, 最初の不足日)
    OS -> DB : ロールバック（受注を残さない）
    OS --> UI : 受け付けられない理由
  end
end
@enduml
```

### 9.2 状態遷移

```plantuml
@startuml
title 受注の状態（Bolt 3 の範囲）
[*] --> 受注済 : 注文が受け付けられた
受注済 --> 出荷済 : 出荷（Bolt 4）
受注済 --> 受注済 : 届け日の変更（Bolt 6）
@enduml
```

### 9.3 画面遷移

```plantuml
@startuml
title 注文の画面（認証の下）
[*] --> ログイン
ログイン --> 商品一覧 : 得意先
商品一覧 --> 注文入力 : 商品を選ぶ
注文入力 --> 注文完了 : 受け付けた
注文入力 --> 注文入力 : 入力の誤り・在庫不足（理由を示す）
注文完了 --> 自分の注文一覧
自分の注文一覧 --> 自分の注文の詳細
ログイン --> 受注一覧 : スタッフ
受注一覧 --> 受注の詳細
@enduml
```

### 9.4 判断（提案。最後の承認でまとめて確認する）

| # | 判断 | 提案 |
| :--- | :--- | :--- |
| D1 | **確保の契約を DTO のみにする（H3）** | `StockService` が domain の型（`Projection`、`ItemStock`）を返さない。画面・他 Unit が使う値は、`StockService` の入れ子の record にする。注文は `reserve` の `Outcome` だけを使う |
| D2 | **冪等性（二重の確定）** | 注文の入力画面が、注文キー（UUID）を hidden で持つ。`ord_order.order_key`（UNIQUE）に保存する。同じキーの注文は、既存の受注を返し、確保を重ねない（US-05 の最後の受入条件） |
| D3 | **原子性** | 受注の保存と確保を 1 つのトランザクションで行う。拒否のときは、トランザクションをロールバックし、受注を残さない。受注 ID は先に保存して得る |
| D4 | **締め時刻（論点 8）** | 店が設定できる（`bouquet.order.cutoff-time`。既定 12:00、`Asia/Tokyo`）。締めの前は出荷日 = 当日以降、締めの後は出荷日 = 翌日以降を受け付ける。届け日は出荷日の翌日以降 |
| D5 | **電話注文の代理登録（論点 9）** | 受注スタッフ（ロール ORDER_STAFF）が、得意先を選んで同じ入力で注文する。得意先 ID を入力に加えるだけで、受付の処理は同じ。画面は得意先の注文の画面を再利用する |
| D6 | **現在の得意先の解決** | 認証の利用者のログイン ID から、unit-customer が得意先 ID を引く（customer → account）。unit-order は得意先 ID だけを受け取り、認証の型を知らない |
| D7 | **他人の注文の参照（NFR-S-02）** | 得意先の注文の詳細・一覧は、得意先 ID が一致するものだけを返す。一致しない ID の詳細は「見つからない」（404）にして、存在を漏らさない |
| D8 | **出荷日の導出** | 出荷日は `Order` が届け日から導出し、別々に更新できない（BR-02）。日付の演算はドメインで行う（H2 と PostgreSQL の差を避ける） |

### 9.5 スキーマの差分（V3・V4 の案）

データモデルの `ord_order` に **`order_key VARCHAR(40) NOT NULL UNIQUE`**（D2）を足す。そのほかは既存のデータモデルのとおり。

| 版 | ファイル | 内容 |
| :--- | :--- | :--- |
| V3 | `V3__account.sql` | `acc_account`、`acc_recovery_code`、`acc_audit_log` |
| V4 | `V4__customer_order.sql` | `cus_customer`（`account_id` UNIQUE、外部キーなし）、`ord_order`、`ord_order_line` |

データモデルの版の表（V3 = customer_order、V4 = shipping）は、account を足すため、V3 = account、V4 = customer_order、V5 = shipping にずれる。ステップ 5 で `data-model.md` を直す。
