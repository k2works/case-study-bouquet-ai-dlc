## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/observability-design.md > 表の変更で止まったとき（NFR10.12） | 「手順が止まると、データベースが返した文章がログに残り、当たった決まりの名前が入る」と書いてあるが、今のログの設定（`apps/bouquet/src/main/resources/logback-spring.xml`）は `%nopex` で、例外の文章と足跡をどのログにも付けない。U1 の observability-design.md（18 行目）も、例外の文章と足跡はどのログにも付けないと決めている。Flyway の失敗の文章（SQL State と決まりの名前）は例外の中にあるので、この作りのままでは決まりの名前（`item_name_key` など）がログに出ない。NFR10.12 を守る手立てがない。Flyway が別に出す ERROR の行に名前が入るかは、確かめていない（推測）。 | 起動時の失敗を、決まりの名前と SQL State だけを出す形で残す作りを決めて書く。たとえば、既存の `SetupFailureAnalyzer` と同じ形の FailureAnalyzer で、例外の連なりから制約の名前だけを取り出して出す。値と例外の文章は出さない。NFR10.12 の自動テストが何をログの中に見るかも、その作りに合わせて書く。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 修正の順番（`@Version`） | 更新の回数を `@Version` にすると書いてあるが、型を決めていない。手元の spring-data-jdbc 4.2.1 では、版の型が基本型（`int` や `long`）なら新しい行の最初の値は 1、`Long` のような包みの型なら 0 になる（`JdbcAggregateTemplate` の `isPrimitive` の分岐を読んで確かめた）。包みの型にすると、最初の登録が `revision >= 1` の決まりに当たる。既存の `Item` と `Bouquet` は `Long itemId` など包みの型を使っているので、取り違えやすい。 | `revision` は基本型で持つこと、新しい値は 0（保存すると 1）、読んだ行からは読んだ値を入れることを書く。登録の最初の値が 1 になることを確かめるテストを足す。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 修正の順番（`select revision … for update`）、待つ長さ（`set local lock_timeout`） | (1) 単品の行を `for update` で押さえると、同じ単品を指す構成の行を入れる花束の保存（外部キーの確かめが行にかける、キーを共有する弱いロック）が、単品の保存の終わりまで待たされる。名前などの修正だけなら、キーを変えない弱い押さえ方（`for no key update`）で足りる。(2) PostgreSQL の `SET` は値を `?` で渡せないので、`set local lock_timeout = ?` はそのままでは動かない。 | (1) 押さえ方を `for no key update` にするか、`for update` のままにする理由を書く。(2) 書き方を `select set_config('lock_timeout', '2000', true)` にするなど、動く形を書く。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 販売状態の切り替え | 「更新の命令の条件は待つ前の内容で選ばれるので、待たずに「もう販売停止」と判断する」という理由は、PostgreSQL の READ COMMITTED では当たらない。待った後に、更新された行で条件を調べ直すため。行を先に押さえる作り自体は、「変わらなかった」と NOT_FOUND を 1 つの流れで見分けるのに役立つので、結論は変えなくてよい。理由の文章が事実と違う（PostgreSQL の既知の動きによる。この環境では動かして確かめていない）。 | 理由を、「更新の命令の行数だけでは、行がない場合と、同じ状態で何も変わらない場合を見分けられない。押さえてから読めば 1 つの流れで決められる」に直す。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/performance-design.md > 欄と行の誤り（行の誤りの `id`） | 行の誤りの `id` を「行の中身と一緒に動く値」で付けると書いてあるが、その値が何か（行ごとに隠れた欄で持つ番号か、単品の番号か）を決めていない。JavaScript が動かないときは、送るたびに行の番号が付け直される。単品の番号は、空の行や同じ単品の行で一意にならない。コードの計画で迷う所。 | 行の識別の値と、その作り方を 1 つ決めて書く（たとえば、画面が行ごとに持つ隠れた欄の番号）。空の行と、JavaScript を使わない送信の場合の扱いも書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/reliability-design.md > 確かめ方 | 確かめ方の表に NFR8.19（確定を断る）、NFR8.20（受注が変わらない）、NFR8.23（データベース停止）の行がない。また、「名前の重なりで断った後に最後の操作の日時が延びている」を確かめるには、ログインの記録の日時の更新が、`LoginSessionStore` の条件（前回から一定時間たった後だけ書く）で動くため、先に古くしておく必要がある。この前提が書かれていない。 | 3 つの条件の行を足し、日時の確かめでは、先にログインの記録を古くすることを書く。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/logical-components.md > まとまりごとに足すもの（accounts、shared） | 今ある U1 と U2 のテストが、同じ名前の単品や花束を同じテストの中で作っていないかを、設計が確かめていない（推測。全件は見ていない）。`Item` と `Bouquet` に項目が増えるため、`new Item(null, …)` を使う既存のテストの呼び出しも直す必要がある。制約の名前の取り出しを shared へ移すと、shared が PostgreSQL のドライバーの型（`PSQLException`）を使うことも書かれていない。 | コードの計画の入力として、直すテストの範囲と、shared がドライバーの型を使うことを、短く書く。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/nfr-design/logical-components.md > まとまりごとに足すもの（web の行） | `MigrationFailureAnalyzer` は、今ある `SetupFailureAnalyzer` と同じく、`src/main/resources/META-INF/spring.factories` の `FailureAnalyzer` の一覧に書かないと呼ばれない。設計にその登録が書かれていない。登録がなくても、NFR10.12 のテスト（出力に決まりの名前がある）が失敗するので、見落としはすぐ分かる | コードの計画に、`spring.factories` への登録を 1 行足す | New |

> R-01 Reviewer note: observability-design.md に、表の手順の失敗を受け取る `MigrationFailureAnalyzer` を足し、決まりの名前と SQL State だけを出す形にした。logical-components.md の web の行にも入っている。既存の `SetupFailureAnalyzer` と同じ仕組みで、ログの `%nopex` と食い違わない。出す項目と、5 つの決まりそれぞれのテストも書いてある。止まる理由の 5 つは reliability-design.md の表と合う（`revision` の範囲の 2 つは決まった値が入るので当たらない）。残る小さな抜けは、下の新しい指摘 1 件

> R-02 Reviewer note: `revision` を `int` にし、新しい商品は 0 を入れて保存すると 1 になると書いた。`Integer` と `Long` を使わない理由と、登録直後が 1 であることのテストも書いてある。手元の spring-data-jdbc 4.2.1 の動き（基本型なら 1、包みの型なら 0）と合う

> R-03 Reviewer note: 押さえ方を `for no key update` にし、`set_config('lock_timeout', …, true)` にした。名前を変える更新は、名前に一意の制約があるので、花束の保存を待たせるという但し書きも付いた。これは PostgreSQL の動きと合う（一意の索引の列を変える更新は、キーを変える強い押さえ方になる）。待ち合いの輪はできない（単品の修正は花束の行を待たない）という説明にも誤りは見つからなかった

> R-04 Reviewer note: 前回の指摘が誤りだった。命令を始めた時点で条件に合わない行は、待たずに飛ばされる。待った後に条件を調べ直すのは、初めに条件に合った行だけである。そのため、販売停止の行を別の接続が販売中に変えている途中で「販売停止にする」更新を送ると、待たずに 0 行で終わる。この説明は、設計の新しい文章と、依頼にある postgres:18.7 の確かめの結果と合う。元の理由を残す判断は正しい。前回の指摘は取り下げる（設計は変えなくてよい）

> R-05 Reviewer note: 行の誤りの `id` を、サーバーが画面を作ったときの行の番号から付け（例：`line-2-quantity-error`）、`app.js` は `aria-label` だけを付け直し、`id` と `aria-describedby` には触らないと決めた。行の中にあるので結び付きは動かない。ひな形から足した行と、JavaScript が動かないときの扱いも書いてある

> R-06 Reviewer note: 確かめ方の表に NFR8.19、NFR8.20、NFR8.23 と、待つ長さの上限の行を足した。日時の確かめでは、時計を 2 秒進めると書いた。`LoginSessionStore.recordActivity` の「1 秒未満の操作では書かない」と合う

> R-07 Reviewer note: logical-components.md に「今あるテストの直し」を足した（`Item` と `Bouquet` の呼び出し、同じ名前を作るテスト、S-05 への行き先、`UpgradeTest`）。shared が `PSQLException` を使うことも書いた

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability（1 回目） | pass: true、gaps・orphans・invalid は 0 件 | 35 個の条件の番号がすべて対応している。2 回目では、対応表（traceability.json）の中身を読み直しておらず、再実行もしていない。今回の直しは、既存の条件の作り方の追記なので、番号の増減はない（見た範囲の推測） |
| 既存の設定の読み直し | `META-INF/spring.factories` に `MissingSettingFailureAnalyzer` と `SetupFailureAnalyzer` の 2 件 | 新しい部品の登録が要る。上の Minor の根拠 |

### Summary

前回の Major（NFR10.12 がログの設定と食い違う）は、`MigrationFailureAnalyzer` で解消した。Minor 6 件も、文書の上では直っている。R-04 は、前回の指摘が誤りで、設計の説明のほうが正しい（取り下げ）。直したことで新しい食い違いは見つからず、残るのは登録の 1 行だけ。Critical と Major はないので READY とする。確かめた事実は、文書とコードの読み、`spring.factories`、PostgreSQL の保存の動き。推測は「推測」と書いたもの。
