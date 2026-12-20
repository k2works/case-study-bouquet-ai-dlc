## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/observability-design.md > 表の変更で止まったとき（NFR10.12） | 「手順が止まると、データベースが返した文章がログに残り、当たった決まりの名前が入る」と書いてあるが、今のログの設定（`apps/bouquet/src/main/resources/logback-spring.xml`）は `%nopex` で、例外の文章と足跡をどのログにも付けない。U1 の observability-design.md（18 行目）も、例外の文章と足跡はどのログにも付けないと決めている。Flyway の失敗の文章（SQL State と決まりの名前）は例外の中にあるので、この作りのままでは決まりの名前（`item_name_key` など）がログに出ない。NFR10.12 を守る手立てがない。Flyway が別に出す ERROR の行に名前が入るかは、確かめていない（推測）。 | 起動時の失敗を、決まりの名前と SQL State だけを出す形で残す作りを決めて書く。たとえば、既存の `SetupFailureAnalyzer` と同じ形の FailureAnalyzer で、例外の連なりから制約の名前だけを取り出して出す。値と例外の文章は出さない。NFR10.12 の自動テストが何をログの中に見るかも、その作りに合わせて書く。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 修正の順番（`@Version`） | 更新の回数を `@Version` にすると書いてあるが、型を決めていない。手元の spring-data-jdbc 4.2.1 では、版の型が基本型（`int` や `long`）なら新しい行の最初の値は 1、`Long` のような包みの型なら 0 になる（`JdbcAggregateTemplate` の `isPrimitive` の分岐を読んで確かめた）。包みの型にすると、最初の登録が `revision >= 1` の決まりに当たる。既存の `Item` と `Bouquet` は `Long itemId` など包みの型を使っているので、取り違えやすい。 | `revision` は基本型で持つこと、新しい値は 0（保存すると 1）、読んだ行からは読んだ値を入れることを書く。登録の最初の値が 1 になることを確かめるテストを足す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 修正の順番（`select revision … for update`）、待つ長さ（`set local lock_timeout`） | (1) 単品の行を `for update` で押さえると、同じ単品を指す構成の行を入れる花束の保存（外部キーの確かめが行にかける、キーを共有する弱いロック）が、単品の保存の終わりまで待たされる。名前などの修正だけなら、キーを変えない弱い押さえ方（`for no key update`）で足りる。(2) PostgreSQL の `SET` は値を `?` で渡せないので、`set local lock_timeout = ?` はそのままでは動かない。 | (1) 押さえ方を `for no key update` にするか、`for update` のままにする理由を書く。(2) 書き方を `select set_config('lock_timeout', '2000', true)` にするなど、動く形を書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 販売状態の切り替え | 「更新の命令の条件は待つ前の内容で選ばれるので、待たずに「もう販売停止」と判断する」という理由は、PostgreSQL の READ COMMITTED では当たらない。待った後に、更新された行で条件を調べ直すため。行を先に押さえる作り自体は、「変わらなかった」と NOT_FOUND を 1 つの流れで見分けるのに役立つので、結論は変えなくてよい。理由の文章が事実と違う（PostgreSQL の既知の動きによる。この環境では動かして確かめていない）。 | 理由を、「更新の命令の行数だけでは、行がない場合と、同じ状態で何も変わらない場合を見分けられない。押さえてから読めば 1 つの流れで決められる」に直す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/performance-design.md > 欄と行の誤り（行の誤りの `id`） | 行の誤りの `id` を「行の中身と一緒に動く値」で付けると書いてあるが、その値が何か（行ごとに隠れた欄で持つ番号か、単品の番号か）を決めていない。JavaScript が動かないときは、送るたびに行の番号が付け直される。単品の番号は、空の行や同じ単品の行で一意にならない。コードの計画で迷う所。 | 行の識別の値と、その作り方を 1 つ決めて書く（たとえば、画面が行ごとに持つ隠れた欄の番号）。空の行と、JavaScript を使わない送信の場合の扱いも書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 確かめ方 | 確かめ方の表に NFR8.19（確定を断る）、NFR8.20（受注が変わらない）、NFR8.23（データベース停止）の行がない。また、「名前の重なりで断った後に最後の操作の日時が延びている」を確かめるには、ログインの記録の日時の更新が、`LoginSessionStore` の条件（前回から一定時間たった後だけ書く）で動くため、先に古くしておく必要がある。この前提が書かれていない。 | 3 つの条件の行を足し、日時の確かめでは、先にログインの記録を古くすることを書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/logical-components.md > まとまりごとに足すもの（accounts、shared） | 今ある U1 と U2 のテストが、同じ名前の単品や花束を同じテストの中で作っていないかを、設計が確かめていない（推測。全件は見ていない）。`Item` と `Bouquet` に項目が増えるため、`new Item(null, …)` を使う既存のテストの呼び出しも直す必要がある。制約の名前の取り出しを shared へ移すと、shared が PostgreSQL のドライバーの型（`PSQLException`）を使うことも書かれていない。 | コードの計画の入力として、直すテストの範囲と、shared がドライバーの型を使うことを、短く書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design | pass: true、gaps・orphans・invalid は 0 件 | 35 個の条件の番号がすべて対応している。中身の誤りは見つけない（上の指摘は手で確かめた） |
| spring-jdbc 7.0.11 `JdbcTransactionObjectSupport.rollbackToSavepoint` を javap で確認 | `resetRollbackOnly` を呼ぶ | 目印まで戻すと「取り消すしかない」の印が外れる、という設計の説明は正しい |
| spring-data-jdbc 4.2.1 `JdbcAggregateTemplate` を javap で確認 | 版の型が基本型なら最初の値 1、包みの型なら 0 | 上の Minor（`@Version` の型）の根拠 |

### Summary

NFR のほとんどは、今のコードと PostgreSQL、Spring Data JDBC の動きに合っている。行を押さえてから比べる作り、savepoint で例外を断りに変える入口、一意の制約、1 回の問い合わせでの読み取りは、確かめた範囲で成り立つ。ただし NFR10.12 は、今のログの設定（例外の文章を出さない）では守れない。Major が 1 件あるので NOT-READY とする。ほかは Minor で、コードの計画の前に直しておくと迷いが減る。確かめた事実は、上の表の根拠の欄にあるコードの読みと javap の結果。推測は「推測」と書いたもの。
