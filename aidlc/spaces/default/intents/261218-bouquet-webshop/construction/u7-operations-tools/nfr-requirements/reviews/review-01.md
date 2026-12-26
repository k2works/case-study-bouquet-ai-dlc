## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/security-requirements.md > NFR4.15、tech-stack-decisions.md > 「動かし方」「パスワードの読み方」 | 手順書が使う唯一の入口は Gradle のタスク（Q1 の A）です。Gradle のタスクが起こす子のプロセスの標準入力は、端末ではなくパイプになるのがふつうで、`System.console()` は null を返します。このため「端末のときはエコーなしで読む」は、手順書の道を通ると働かず、操作者が打つパスワードが画面に出ます。エコーなしの読み方が働くのは、手順書に書かない jar の道だけです。確かめ方の「自動テスト」にも、端末で動かす条件がありません。 | 手順書の道（Gradle のタスク）でパスワードを画面に出さずに読む方法を決めます。たとえば、手順書は端末では入力をパイプで渡す書き方にする、またはエコーなしの入力のために jar の道を手順書に載せる、のどちらかです。そのうえで、NFR4.15 の「端末のとき」を、手順書の道で本当に満たせる条件に書き直します。確かめ方に、手順書の道で動かして確かめる手順（AC5.3.1 の実機の確かめ）を足します。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/reliability-requirements.md > NFR8.60、observability-requirements.md > NFR10.28、tech-stack-decisions.md > 「動かし方」 | 終了の状態 0、1、2 の区別を、手順書の道（Gradle のタスク）で受け取れる保証がありません。Gradle は、子のプロセスが 0 以外で終われば、一律に失敗（終了の状態 1）として返すのがふつうです。断り（1）と故障（2）は、手順書の道では終了の状態で見分けられず、出力の先頭の言葉に頼ることになります。しかし、確かめ方の「操作ごと、断り方ごとの自動テスト」は、入口を直接呼ぶ想定に読めて、Gradle を通した道の確かめがありません。 | 手順書の道で、成功、断り、故障を何で見分けるかを決めます（出力の先頭の言葉を正とするなど）。NFR8.60 に、その見分け方と、Gradle を通したときの終了の状態の扱いを書きます。確かめ方に、手順書の道で動かして見分けられることを足します。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/security-requirements.md > NFR4.16、scalability-requirements.md > NFR8.58 | NFR4.16 は、パスワードの再設定の直後に、前のパスワードで作られたログインの状態が残らないことを、ログインの処理と同時に動かす自動テストで確かめる、としています。しかし、守る仕組みとして書かれているのは「ログインの状態を使うたびに、スタッフの有効と会員の存在を確かめる」だけです。これは停止と消去には効きますが、再設定には効きません。再設定の前に照合が済み、再設定の後で作られたログインの状態は、有効なスタッフ、存在する会員のままなので、確かめを通ります。また NFR8.58 は「それ以外の操作は、データベースの制約で守る」としていますが、会員の消去と、同じ会員のパスワードの再設定が重なる場合、再設定が消去済みの固定の値を上書きしても、一意の制約は働きません（NFR4.17 の固定の値と NFR7.4 に反します）。 | 再設定と、ログインの処理の競合を防ぐ仕組み（行のロック、または版の番号を使った確かめなど）を、条件に書きます。再設定が、消去と同じ会員の行をロックし、消去済みなら NOT_FOUND とすることも書きます。NFR8.58 の「制約で守る」の対象から、これらを外し、確かめの自動テストに、再設定と消去、再設定とログインが同時の場合を足します。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/reliability-requirements.md > NFR8.60、observability-requirements.md > NFR10.28 | 断りの理由の一覧が、機能設計 BR37.1 と食い違っています。BR37.1 の断りは NOT_FOUND、INVALID_INPUT、OPEN_ORDER_EXISTS、LAST_ACTIVE_STAFF の 4 つで、DUPLICATE は INVALID_INPUT の中の欄ごとの理由です（BR31.1）。NFR8.60 と NFR10.28 は DUPLICATE を同列に挙げ、OPEN_ORDER_EXISTS を挙げていません。「断り方ごとの自動テスト」の表が、実装者によって変わります。 | 一覧を BR37.1 に合わせます（OPEN_ORDER_EXISTS を足し、DUPLICATE は INVALID_INPUT の理由として書く）。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/reliability-requirements.md > NFR8.61、performance-requirements.md > NFR1.38 | NFR8.61 の「10 秒以内に結果が出る」が、起動を含むのか、含まないのかが書かれていません。接続の待ちの上限 3 秒を、どの設定で効かせるかもありません（Spring Boot の起動での接続の確かめと、Flyway の実行も、データベースに届かないと待ちます）。NFR1.38 は起動を含めて 30 秒を目安にしていて、10 秒との関係が測れません。 | 10 秒の測りはじめと終わり（プロセスの開始から出力まで、など）と、3 秒を効かせる接続の設定を書きます。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/reliability-requirements.md > NFR8.63、functional-design/rules.md > BR35.1 | NFR8.63 の「注文番号と会員の番号のどちらかが分かれば動き」は、BR35.1（注文番号の一覧を受け取り、会員の番号は任意。一覧が空のときの扱いが書かれていない）と合っているか、読み取れません。会員の番号だけを渡して、注文番号の一覧が空のときに動くのかが曖昧です。 | NFR8.63 を、BR35.1 の入力の決まりのとおりに書き、一覧が空で会員の番号だけの場合の扱いを、確かめの条件に含めます。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/performance-requirements.md > NFR1.37 と「速さ」の注記 | 「パスワードの保存用の値を作る時間は、この目標に含まれます」とありますが、NFR1.37 の測る操作は、会員の消去と確かめだけで、パスワードを扱う操作（スタッフの追加、再設定）は測りません。含まれる、と書いた条件の確かめがありません。 | 再設定とスタッフの追加も 1 回ずつ測る操作に足すか、「含まれる」の文を削除します。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-requirements/traceability.json | traceability.json は、NFR の上位の番号（NFR1〜NFR11）だけを対応させていて、FR10.4 と契約 C8、機能設計の BR30〜BR37 への対応がありません。各 NFR の条件が、どの決まりを守るためのものかを、機械で追えません。 | upstream_ids に FR10.4、C8、BR30〜BR37 を足し、各条件との対応を書きます。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 番号の重なりの確認（U6 の nfr-requirements の最大番号と U7 の番号を照合） | U6 の最大は NFR1.36、NFR5.38、NFR6.19、NFR8.57、NFR9.7、NFR10.25、NFR11.18。U7 の NFR1.37 から 1.39、NFR5.39 から 5.42、NFR6.20 から 6.22、NFR8.58 から 8.64、NFR9.8、NFR10.26 から 10.28、NFR11.19 から 11.21 は、すべて続きで、重なりなし | NFR4.15 から 4.17 と NFR7.4 から 7.6 の続きは、U6 の文書に出てこないので、U1 から U5 の最大を確かめていません（ほかのユニットの探索をしない決まり）。 |
| traceability.json の ID と条件の突き合わせ | 文書にある NFR の条件の番号は、すべて JSON に載っている | 抜けは N8 の上位の対応のみ |

### Summary

機能設計の決まり（ロック、値を出さないログ、NOT_FOUND、BR33.3）と NFR の条件は、おおむね合っています。ただし、手順書の唯一の道（Gradle のタスク）では、エコーなしの入力と、終了の状態 0、1、2 の区別が成り立たず、再設定とログインの競合を守る仕組みもないので、Major が 3 件あり NOT-READY です。Q1 から Q3 の答え自体と、条件の食い違いは、この 3 件のほかにはありません。

**確かめたこと**

- 7 つの NFR の文書、tech-stack-decisions.md、traceability.json、質問と答えを読み、機能設計の BR30、BR31、BR33、BR35、BR37 と照らした。
- BR33.2 の消去後の NOT_FOUND は NFR8.59、NFR8.62 と合っている。BR33.3 は NFR5.41 と合っている。BR30.2 は NFR6.20、NFR6.21 と合っている。
- Q1 の A は N1 と N2 に、Q2 の A は NFR1.37 と NFR1.38 に、Q3 の A は NFR10.26 に反映されていて、食い違いは N1、N2 以外にない。
