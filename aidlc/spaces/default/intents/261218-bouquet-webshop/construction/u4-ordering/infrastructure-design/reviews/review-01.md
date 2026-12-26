## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/traceability.json > coverage（NFR1.21、NFR8.31、NFR8.32、NFR10.17、NFR5.29、NFR11.12、NFR11.10） | 対応先として書いた節やテストが、実在しません。NFR1.21 の「問い合わせの回数を数えるテスト」、NFR8.31 の「日付の境目のテスト」、NFR8.32 の「範囲が空のテスト」は、cicd-pipeline.md の「部品とデータベースのテスト」の行に載っていません（載っているのは、確定の確かめ順、同時の再送、番号の期限、同時の取り消し、3 つの断り、出庫予定の両端など）。NFR10.17 の「monitoring-design.md：Metrics：削除のログ」は、Metrics の表にありません。NFR5.29、NFR11.12、NFR11.10 の「境目の検査」は、cicd-pipeline.md では「U4 では足さない」となっています。NFR8.37（データベース停止）と NFR8.38（写した内容と価格）、NFR9.5 も、「部品とデータベースのテスト」と書くだけで、行の中に対応するテストがありません | 上のテストを cicd-pipeline.md の「部品とデータベースのテスト」の行に名前で足します（問い合わせの回数、日付の境目、範囲が空、データベース停止、写した内容と価格）。または、traceability.json の対応先を、実在するテストや節に直します。削除のログは Metrics の表に行を足します。境目の検査は、U1 から続く既存の検査が U4 の入口にも効くことを、対応先に書きます | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/traceability.json > upstream_ids | NFR 設計の traceability.json にある NFR1.20、NFR8.22、NFR10.3、NFR10.13、NFR10.14、NFR10.15、NFR10.16、NFR10.18 が、upstream_ids にも coverage にもありません。monitoring-design.md は、NFR10.13〜NFR10.15（受注、取り消し、再送の数）と NFR10.18（V6 が止まった案内）に当たる行をすでに持つので、対応が書けるのに抜けています。NFR1.20（20 人の負荷）は、どの文書にも触れられていません | 抜けた ID を coverage に足します。NFR10.13〜NFR10.16 と NFR10.18 は monitoring-design.md の行に結びます。NFR1.20、NFR8.22、NFR10.3 は、対応先を書くか、N/A とその理由（Build and Test の担当など）を書きます | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/infrastructure-specification.md > 表の変更 V6 | V6 に足す制約と索引の名前、取り消しの 3 列の型が書かれていません。手順 1 は「制約の名前を出して止まる」としていますが、確定用の番号の一意の制約の名前が未定です。U3 の V5 は `item_name_key` のように名前を決め、MigrationFailureAnalyzer がその名前を出しています。型と名前は、V3 の命名（`customer_order_...`）と合わせて決める必要があります。今ある表との矛盾は見つかりませんでした（V3 に取り消しの 3 列はなく、状態の値 `ACCEPTED` と `CANCELLED` は V3 の制約と一致します） | 一意の制約と整合の制約の名前（例：`customer_order_submission_key_key`、`customer_order_cancel_consistent`）、3 列の型（timestamptz、bigint、varchar(100)）、索引 3 つの名前と列を、表で書きます。整合の制約は、受注済のとき 3 項目がすべて空であることも含むと明記します | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/infrastructure-specification.md > 止まったときの操作（決まりの表） | 付け替える操作の作りが、U3 の同種の操作（`CatalogTables.holdOthers` は `share row exclusive` で読み取りを許しつつ書き込みを待たせ、V5 が当たったかを `flyway_schema_history` の version で判定）ほど決まっていません。「表の押さえ方」の強さ、V6 が当たったかの判定方法、組の番号の決め方（並び順）、新しい確定用の番号の作り方（64 文字以内、既存の値と重ならない）が、書かれていません。組の番号の並びが探す操作と付け替える操作で食い違うと、別の組の受注を直すおそれがあります | 押さえ方を「U3 と同じ強さ（読み取りは止めず、ほかの書き込みを待たせる）」のように書きます。V6 の判定を `flyway_schema_history` の version 6 の成功で行うこと、組の番号を「最小の注文番号の順」のように決めること、新しい番号の作り方と、指定した受注が指定した組に今も入っているかの確かめを書きます | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/cicd-pipeline.md > デプロイと、元に戻す方法（コードを戻す） | 「V6 の列と制約が残っていても U3 の版は動く」という主張は、Flyway の既定（適用済みで手元にない新しい番号の手順を、警告だけで無視する）に頼っています。application.yml に上書きはなく、今は成り立つ見込みですが、前提が書かれていません。また、V6 の後は、取り消された受注（`CANCELLED`）を U3 の版が扱えるかも確かめる範囲に入っていません | 前提（Flyway の既定が変わっていないこと）を 1 行書きます。コードを書くときの確かめに、「取り消された受注が入った状態で U3 の版を起動し、一覧と注文が動くこと」を足します | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/infrastructure-specification.md > Deployment（速さの測り方）と 表の変更 V6 | 「構成の行の索引は、測って超えたときだけ V6 に足す」とありますが、測るのはコードを書く段階です。V6 を手元で当てた後に足すなら、V6 は書き換えられないので V7 になります。「V6 は書き換えず、新しい番号で戻す」との関係が書かれていません | 索引を足す場合は、V6 がまだ誰にも当たっていないうちは V6 に、当たった後は新しい番号に足す、と書きます | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u4-ordering/infrastructure-design/infrastructure-specification.md > 表の変更 V6（今ある受注の扱い） | 「今ある受注は ACCEPTED で取り消しの項目が空」と断定していますが、V3 の制約は `CANCELLED` の行も許します。そのような行が手元にあると、整合の制約で V6 が止まります。手順 1 の調べは確定用の番号の重なりだけなので、この止まり方には探す操作も直す操作も効きません（案内は制約の名前までは出ます） | 手順書に、`CANCELLED` の行が手元にあって整合の制約で止まったときの直し方（`dbReset` など）を 1 行足します。または、手順 1 の調べにこの確かめも含めます | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の対応先の突き合わせ（NFR 設計の traceability.json の ID と照合） | 8 件の ID が抜け、7 件の対応先が実在しない | Major 2 件のとおり。構造の誤りで、設計の方向の誤りではない |
| V3 との突き合わせ（`V3__ordering.sql`、`V5__catalog_revision.sql`、`MigrationFailureAnalyzer`、`CatalogTables`） | 状態の値、取り消しの 3 列がまだないこと、確定用の番号に索引がないこと、はすべて設計の記述と一致 | V6 の方向は V3 と矛盾しない。名前と型だけが未決（Minor） |
| 個人情報の確認（monitoring-design.md、infrastructure-specification.md） | 操作の出力は注文番号、受付日時、状態、決まりの名前、SQL State だけ。ログに氏名、住所、電話、確定用の番号は出ない | 抜けは見つからなかった |
| 実装コードの混入の確認 | コードは入っていない | 問題なし |

### Summary

動かす環境は U1 から U3 のままで、V6、2 つの操作、CI の足し方は、今の V3 の表と U3 の同種の作りと矛盾しません。壊れていたのは traceability.json の対応先と、足りない ID で、Major 2 件（READY の上限）です。操作の細部（押さえ方、組の番号、制約の名前）は Minor として、コードを書く前に決めてください。
