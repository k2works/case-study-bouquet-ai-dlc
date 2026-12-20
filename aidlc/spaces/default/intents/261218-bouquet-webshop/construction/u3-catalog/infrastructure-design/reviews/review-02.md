## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-20
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/infrastructure-design/infrastructure-specification.md > 直す操作の決まり（行の外し方）、探す操作が出すもの（行の番号） | 「後ろの行の番号は詰め」とあるだけで、詰め方が決まっていません。花束の構成の主キーは (bouquet_id, line_no) で、延期できない制約です（apps/bouquet/src/main/resources/db/migration/V2__catalog.sql の bouquet_component_pkey）。PostgreSQL は、行を 1 つ更新するたびに一意かどうかを調べます。そのため `update … set line_no = line_no - 1 where line_no > 外した行` は、行を処理する順番によっては、まだ詰めていない行の番号とぶつかって失敗します。順番はテーブルの中の並び方で変わります。番号をいったん大きくずらす回避も、line_no を 0〜49 に限る検査制約（bouquet_component_line_no_range）が邪魔をします。失敗すれば全部取り消されるので、データは壊れません。ただし同じ失敗が繰り返され、その花束は直せなくなります。あとは dbReset しか残らず、NFR8.22 の「手順書の直し方の後にもう一度動かせば最後まで進む」が成り立ちません。実際に起きるかどうかはテーブルの中の並び方しだいで、小さなテストデータでは通りやすいという推測です。もう 1 つあります。探す操作の出力と `-Pline` は「1 から」の番号で、データベースの line_no は 0 から始まります。この対応が、この文書のどこにも書かれていません。アプリの Bouquet は `@MappedCollection(keyColumn = "line_no")` のリストなので、番号に隙間があると読めなくなります。詰めること自体は必須です | 外す行を消した後の詰め方を 1 つに決めて書く（例：その花束の行を読み、外す行とそれより後ろの行をすべて消して、詰めた番号で入れ直す。行の更新で番号をずらす方法は使わない）。`-Pline` と出力は 1 から、line_no は 0 から、という対応も書く。3 行以上ある花束の途中の行を外す自動テストを足し、番号が 0 から続くことと並び順が変わらないことを確かめる | Resolved (reviewer) |
| R-02 | Minor | infrastructure-specification.md > 直す操作の決まり、手順 3、探す操作が出すもの | 行を 1 つ外すと、後ろの行の番号が 1 つずつずれます。同じ花束の行を続けて外すとき、前に見た番号のまま `-Pline` に渡すと、別の行が外れます。「同じ単品の行がほかにあるときだけ」の守りは、別の行が外れることを防げません。重なった行の数量が違うときは、残る行の数量も変わります | 手順書に「行を 1 つ外すたびに `findCatalogProblems` をやり直し、新しい番号を使う」と書く。できれば `removeDuplicateLine` に単品の番号も渡させ、行の単品と合わなければ断る | Resolved (reviewer) |
| R-03 | Minor | infrastructure-specification.md > 作り、直す操作の決まり | コードの計画を書くのに足りない決めごとがあります。(1) 直す操作が表を守る強さ（lock の種類）。重なりを調べてから書き換えるので、同時の登録を止める強さが要ります。(2) 接続、行、表を待つ時間の上限。アプリの接続の上限は application.yml の connectTimeout や statement_timeout にあり、Spring を使わない小さなプログラムは引き継ぎません。上限がないと、アプリが表を押さえている間、止まったままになります。(3) 「断る」「何もなし」「調べられなかった」のときに返す終了コード。(4) Flyway の記録の表の場所（既定は public の flyway_schema_history）と、表自体がないときの扱い。(5) 「ほかの商品と同じ名前」を、空白を除いた名前で比べるか、そのままの名前で比べるか。(6) 固定の接続先を持つ入口と、テスト用のデータベースにつなぐ中身を、どう分けるか（「変える方法を用意しない」とテストの両立）。(7) 「登録の画面と同じ検査」の中身。実際は InputCheck の text と Limits の長さだけで、重なりの検査は catalog の Spring の部品にあります | それぞれ 1 行ずつ決めて、作りの節に足す。(5) は空白を除いた名前で、自分自身を除いて比べるのが無難（推測） | Resolved (reviewer) |
| R-04 | Minor | infrastructure-specification.md > 作り（パスワード）、手順書、安全の確認 | `apps/bouquet/build.gradle.kts` の `useLocalSettings()` は、`.env.local` の全項目（スタッフのパスワード、ログインの鍵を含む）を、起動する JVM の環境へ渡します。3 つの操作に要るのはデータベースのパスワードだけです。また、monitoring-design.md には「商品の名前が出るので、公開の場所に貼る前に確かめることを手順書に書く」とありますが、infrastructure-specification.md の「手順書」の表にその項目がありません。`-PnewName` に入れた日本語の名前が、シェルの文字コードの設定しだいで文字化けして保存される恐れもありますが、これは推測です | 3 つの操作には `BOUQUET_DB_PASSWORD` だけを渡す。手順書の表に「貼る前に確かめる」を足す。名前を変えた後は、保存された値を読み直して、実際の名前を画面に出すと決める（「直す前と後」の後を、渡した値でなく読み直した値にする） | Resolved (reviewer) |
| R-05 | Minor | cicd-pipeline.md > 戻した版、infrastructure-specification.md の戻し方に当たる節 | U2 の版に戻したときの説明は、大筋では正しいです。V5 は列と制約を足すだけで、U2 の insert の列には revision がなく既定値の 1 が入ります。Flyway の既定は、知らない新しい番号を無視します（私の知識による。コードを書くときの確かめで押さえる）。ただし「同じ名前の登録が故障になる」しか書いていません。U2 の版は、同じ単品を 2 行入れた花束の登録も受け付けますが、V5 の bouquet_component_item_key で同じように故障になります | 戻したときの違いに、「同じ単品を 2 行にした花束の登録も、故障の画面になる」を足す。戻した版の確かめにも、この場面を入れる | Resolved (reviewer) |
| R-06 | Minor | cicd-pipeline.md > 段階と、足すもの、表の変更のテスト、トレーサビリティ（traceability.json） | NFR8.20（商品を直しても受注は変わらない）の自動テストが、CI の表に載っていません。traceability.json は target を「表の変更のテスト」としていますが、そのテストが確かめるのは V5 の前後だけで、商品を直す画面操作ではありません。infrastructure-specification.md は、3 つの操作についても受注が変わらないことを述べていますが、テストの手順にありません。NFR1.12 と NFR1.13 の target は「U1 の『速さを測る』の操作と、今の大きさの環境をそのまま使う」ですが、infrastructure-specification.md にその文は見つかりません（「大きさ」の行と、cicd-pipeline.md の最後の 1 文にあるだけ）。cicd-pipeline.md の「U2 の後の『すべて確かめる』が手元で約 5〜6 分」は、U2 の cicd-pipeline.md（U1 は約 3 分半、U2 の後に測り直すとだけ書いてある）に根拠がありません | NFR8.20 のテスト（受注を作って、全項目を直し、受注の表を比べる）と、3 つの操作の後に受注が変わらないことの確かめを、CI の表に足す。NFR1.12、NFR1.13 の target を、実際にある文に合わせる。5〜6 分は測った日付と根拠を書くか、測り直すまで書かない | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u3-catalog/infrastructure-design/infrastructure-specification.md > 作り（環境変数、名前の文字） | 「環境変数で渡すのは `BOUQUET_DB_PASSWORD` だけです」と、「新しい名前も UTF-8 の環境変数で渡せるかを確かめる」が並んでいて、食い違います。名前を環境変数で渡すなら、パスワードだけとは言えません。名前をどう渡すか（`-PnewName` の引数か、環境変数か）も決まっていません | 名前の渡し方を 1 つに決め、環境変数の文を「パスワードのほかに、名前を渡す 1 つだけ」のように合わせる。決められなければ、コードの計画で決めると明記する | New |

> R-01 Reviewer note: 「直す操作の決まり」に、行と後ろの行をすべて消して 1 つ前の番号で入れ直す方法が書かれました。番号を更新でずらす方法は使いません。`-Pline` は 1 から、`line_no` は 0 から、1 を引いて使うことも書かれています。cicd-pipeline.md の手順 5 に、50 行の花束の途中の行を外すテストと、表の中の並びを逆にしたデータのテストが加わりました。主キーがぶつかる問題は解けています

> R-02 Reviewer note: `-Pitem` を足し、行の単品と合わなければ断ります。手順 3 に、行を外した後は探す操作をやり直すと書かれました。テストにも、単品の番号が合わないときの断りがあります

> R-03 Reviewer note: 7 つとも決まりました。lock は `share row exclusive` で、V5 の適用と対象は押さえた後に確かめます。待つ時間は 3 秒、2 秒、5 秒です。終わり方の番号は 0 と 1 です。記録の表は `public.flyway_schema_history` で、ないときの扱いも書かれています。名前は空白を除いた形で比べます。入口と中身は 2 段に分かれ、検査は `InputCheck` と `Limits` です

> R-04 Reviewer note: 渡す環境変数を `BOUQUET_DB_PASSWORD` だけにしました。手順書に「貼る前に確かめる」を足しました。後の内容は、保存した後に読み直した値を出します。文字化けは、コードを書くときの確かめに回されています（ただし、下の新しい指摘を参照）

> R-05 Reviewer note: cicd-pipeline.md の「コードを戻す」に、同じ単品を 2 行入れた花束の登録も故障になり、保存されないことが加わりました

> R-06 Reviewer note: NFR8.20 のテストが「部品とデータベースのテスト」の行に載りました。NFR1.12 と NFR1.13 の target は、新しい「速さの測り方」の行に合いました。5〜6 分には、測った時点が書かれました。ただし、測定そのものは文書では確かめられません。traceability の確認は pass で、gaps と invalid_targets は 0 です

### Validation Tool Results

| Tool | Result | Interpretation |
| --- | --- | --- |
| aidlc engine sensor-traceability --stage infrastructure-design（u3-catalog） | pass: true、gaps、orphans、invalid_targets は 0 | 構造は合っています。NFR1.12、NFR1.13 の target は、infrastructure-specification.md の「速さの測り方」の行にあることを確かめました |

### Summary

前回の Major（行を詰めるときの主キー）を含め、6 件とも文書の上で直っています。入れ直しの方法と、逆順のデータのテストで、番号の更新が失敗して直せなくなる恐れは消えました。直したことで出た食い違いは、名前の渡し方の Minor 1 件だけです。コードの計画で決めれば、実装に進めます。
