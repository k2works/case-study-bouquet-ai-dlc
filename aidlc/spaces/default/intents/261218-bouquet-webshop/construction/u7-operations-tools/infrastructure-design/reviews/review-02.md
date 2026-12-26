## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/infrastructure-specification.md > Deployment の「Gradle のタスク」の行 | 7 つのタスクの名前は書いてあるが、どのタスクがどの `-P` の名前で何を受け取り、標準入力の何行目に何を読むかの一覧がない。機能設計と NFR 設計のどこにも `-P` の名前は決まっていない（`entities.md` に「メールアドレス（引数）」などの言葉があるだけ）。決まっていない例は次のとおり。(1) `addStaff` の役割は 1 つ以上で、`-P` に複数をどう書くか（区切り、許す値）。(2) `resetPassword` の「得意先かスタッフか」の種類（BR32.1）をどの `-P` で渡すか。(3) `eraseOrder` の対象（recipient、orderer、both。BR34.1）と注文番号の渡し方。(4) `checkErased` の注文番号の一覧（複数）、会員の番号（任意）、対象（任意。BR35.1）の渡し方。手順書の「引数」の節、入口のテスト（内訳 B ①③）、Gradle の定義の 3 つが、この一覧を共通の土台にするので、実装者の推測になる。既存の運用タスクは `-P` の名前を `build.gradle.kts` と手順書の表に書いている（`renameProduct -Pproduct -Pid -PnewName` など） | `infrastructure-specification.md` に、7 つのタスクごとに、`-P` の名前（必須か任意か、複数の値の書き方）、標準入力の行の順（パスワード、確認、氏名、電話番号）、使わない値（標準入力のないタスクは、読まない）を表にして足す。`index.md` に足す運用コマンドの表も、同じ書き方で書く。引数の形の検査（BR30.3、NFR5.41）の入力と合わせる | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/infrastructure-specification.md > 手順書（Q2）の節の表 | 機能設計 BR36.1 は「手順書 2 つ」（アカウントの手順書と、個人情報の消去の手順書）と書くが、Q2 は 1 つの手順書に節を並べる。1 つにすること自体は AC5.3.1、AC5.4.1 を妨げないが、機能設計の決まりと食い違ったままである。また BR36.1 が求める次が節の内容に見当たらない。(1) 停止は元に戻せない、戻る人は別のメールアドレスで追加する。(2) 消す対象の説明（会員、届け先、会員でない電話注文の人）。(3) 出荷日を過ぎていない受注があるときは、取り消した後で消す。(4) パスワードと個人情報を、手順の記録に書き残さない。「会員の消去」の節は、出たら消さないことまでしか書いていない | 1 つの手順書にする判断を、BR36.1 の読み替えとして書き残す（機能設計の追記か、この文書の注記）。節の表に (1)〜(4) を足す。確かめの記録の欄の中身（日付、結果、誰が）も一言で示す | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/infrastructure-specification.md > 速さの測り方。traceability.json > NFR1.37、NFR1.39 | NFR1.37 は「操作ごとに 100 回測り、95% が 3 秒以内」だが、この文書は「スタッフの追加と、パスワードの再設定を 1 回ずつ」と書く。1 回では 95% 値が出ない。NFR1.39 の検証は「受注 1,000 件の消去を 1 回動かして時間を記録し、消し残しがないことを確かめる」だが、どの文書にもない。それなのに traceability.json は NFR1.39 を OK とし、対応先を「会員の番号の索引」だけにしている | 測り方を NFR1.37 に合わせて、繰り返しの回数（温める 30 回、測る 100 回）を書く。受注 1,000 件の消去の測定を足し、traceability.json の NFR1.39 の対応先を測定の行に直す | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/infrastructure-specification.md > Deployment の「タスクの起動の設定」。cicd-pipeline.md > 内訳 C | 接続先と起動の設定の渡し方が実現できる形で決まっていない。(1) 動かすプロファイルは `dev`（`application-dev.yml` が接続先と `BOUQUET_DB_PASSWORD` を持つ）だが、タスクに `SPRING_PROFILES_ACTIVE=dev` をどう渡すかが書かれていない。既存の `useLocalSettings()` は `.env.local` の全項目を渡すので、「パスワードだけを環境変数で渡す」と食い違う。(2) 今の `logback-spring.xml` は標準出力に出しているので、標準エラーに替える `springProfile name="tool"` の足し込みが必要だが、これは `nfr-design` にだけあり、この文書の足すものの一覧にない。`tool` を `spring.profiles.include` で足す形が、logback のプロファイル判定に間に合うかも、内訳 C がログの出先を直接確かめないと見落とす。(3) 内訳 C の別のプロセスは、`dev` の固定の接続先（127.0.0.1:55432）ではなく、テストのデータベースの接続先（Testcontainers）で動かすはずだが、接続先の渡し方が書かれていない | タスクの設定を「`SPRING_PROFILES_ACTIVE=dev` と `BOUQUET_DB_PASSWORD` だけを渡す」と明記する。足すファイルに `logback-spring.xml`（tool の節）を書く。内訳 C に、接続先の渡し方（環境変数での上書きなど）と、標準エラーにログが出て標準出力にはないことの確かめを足す | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/infrastructure-specification.md > 手順書（Q2）の「前提」の節 | BR30.3 は「端末から打つときは、入力した文字を画面に出さない」とするが、Gradle の JavaExec の子プロセスは端末を持たないので（標準入力は転送されたパイプ）、パスワードを隠して読むことができない。タスクに直接打つと、パスワードが画面に出る。この文書は `read -rs` とパイプを前提に書いているが、この制限と、直接打ってはいけないことを明示していない | 手順書の前提に「Gradle のタスクには、パスワードを直接打たず、必ず `read -rs` で受けた値をパイプで渡す」と、直接打ったときに画面に出ることを書く。BR30.3 の端末の読み方は、jar からの動かし方のときだけ有効だと注記する | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/cicd-pipeline.md > ビルド、検査、速さと手順書の確かめ | 「Gradle のタスク 7 つの定義の検査（group があること）」を、どの段階の何で行うかが書かれていない（CI の設定ファイルは変えない）。また、設計の中心の仕組み（`standardInput = System.in`、`--quiet`、結果の行が標準出力に出ること）は、手での確かめ（AC5.3.1）だけで、自動のテストがない。タスクの書き間違い（`mainClass`、標準入力のつなぎ忘れ）は、オーナーに見せるときまで見つからない | 定義の検査の実体を決める（ビルドスクリプトの検査、またはテスト）。可能なら、データベースつきのテストから `gradlew --quiet checkErased` を 1 回動かす確かめを足す。足さないなら、手でしか確かめないことを、受け入れた危険として書く | Unresolved |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/infrastructure-design/infrastructure-specification.md > Deployment の「タスクの起動の設定」 | `tool` を `ToolMain` が `spring.profiles.include` で足すと書くが、logback のプロファイル判定（`springProfile`）にその時点で間に合うかは、設計では確かめていない。内訳 C が標準エラーへの出力を確かめるので見落としは防げるが、間に合わなかったときの代わりの形（起動の引数で `spring.profiles.active=dev,tool` を渡すなど）が書かれていない | 内訳 C で `tool` の節が効かなかった場合の代わりの渡し方を一言足す。足さない場合は、実装のときに内訳 C で分かることとして記録する | New |

> R-01 Reviewer note: infrastructure-specification.md に「Gradle のタスクの入力」の表が足され、7 つのタスクごとに `-P` の名前（必須、任意、コンマ区切り）と標準入力の行の順、読まないものが決まった。手順書、入口のテスト、Gradle の定義の共通の土台になる

> R-02 Reviewer note: 手順書を 1 つにする判断を BR36.1 の読み替えとして記録した。停止は戻せないこと、消す対象の説明、記録に残さないもの、確かめの記録の中身（日付、結果、誰が）が節の表に入った。出荷日を過ぎていない受注を取り消してから消すことも「会員の消去」の節にある

> R-03 Reviewer note: 測り方を温める 30 回、測る 100 回に合わせ、受注 1,000 件の消去の測定（③）を足した。traceability.json の NFR1.39 の対応先も測定の行に直った

> R-04 Reviewer note: タスクが渡す環境変数を 2 つに限り、`logback-spring.xml` の `tool` の節を足すファイルに入れた。内訳 C に接続先の上書きと、標準エラーにログが出て標準出力に結果の行だけが出ることの確かめが入った

> R-05 Reviewer note: 手順書の前提に、Gradle の子プロセスは端末を持たないこと、`read -rs` とパイプで渡すこと、BR30.3 の端末の読み方は jar からのときだけ有効なことを書いた

> R-06 Reviewer note: 自動のテストがないことは「受け入れた危険」として書かれたので、その半分は直った。一方、「Gradle のタスク 7 つの定義の検査（`group` があること）」は、ビルド、検査の段階に名前があるだけで、何がどう検査するか（ビルドスクリプトの検査か、テストか）が決まっていない

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability.json の NFR1.37 と NFR1.39 の対応先 | 測定の行（①、③）を指している | R-03 は直っている |
| `-P` と標準入力の表と、cicd-pipeline.md 内訳 B の照合 | 標準入力の 2 行（パスワードと確認、氏名と電話番号）、引数の数の誤りが INVALID_INPUT（NFR5.41）で一致する | 土台がそろった |

### Summary

前回の Major（R-01）を含め 5 件が直り、`-P` と標準入力の表で手順書、テスト、Gradle の定義の土台がそろった。残るのは、タスクの定義の検査の実体が未決であること（R-06）と、`tool` のプロファイルがログの設定に間に合うかの備え（N1）で、どちらも Minor のため READY とする。
