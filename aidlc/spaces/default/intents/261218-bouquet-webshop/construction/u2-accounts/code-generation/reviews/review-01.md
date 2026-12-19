## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T16:18:15Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | apps/bouquet/src/test/java/com/bouquet/PermissionTableTest.java > ログインできる人の行を確かめる分岐（`doesNotContain("login?return", "notice=expired")`） | U1 では、使える人の行き先に「login」が含まれないことを確かめていました。今は「login?return」と「notice=expired」だけを除いているので、使える人が付け値のない `/login` や `/staff/login` へ送られても、この行は通ります。ログアウトの行き先 `?notice=logged-out` に合わせるために緩めた形です。 | 緩めるのはログアウトの 2 行だけにして、ほかの使える行は「login」を含まないことの確認に戻してください。 | New |
| R-02 | Minor | apps/bouquet/src/e2eTest/java/com/bouquet/AccessTest.java > 役割が違うスタッフには使えないと出し…（フローリストの S-04 の確認） | フローリストが S-04 のメニューを押して S-13 が出ることの確認を、`/staff/items` を直接開く確認に替え、「この画面は使えません。」の句点も外しています。メニューから使えない行を隠す決まり（BR12.1）に合わせた変更で、確かめる内容は同じです。ただし、`rules.md` の「U1 から改めるもの」の表にもコードのまとめにも、この変更の記録がありません。 | code-summary.md の「計画との違い」に、AccessTest の変更と、メニューから消えたので直接開く確認に替えた理由を足してください。 | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/bouquet/accounts/internal/LoginSessionStore.java > `findOperator` | 本番のコードから呼ばれず、U1 のテストだけが使っています（コードのまとめにも書かれています）。使われないコードが残ります。 | テストを `SessionGuard` か `AccountsScreen.currentOperator` 経由に替えて消すか、残す理由を javadoc に書いてください。 | New |
| R-04 | Minor | apps/bouquet/src/main/java/com/bouquet/accounts/internal/LoginSteps.java > `login`、`attempt`（先に数える流れ） | 4 回失敗した後に、正しいログインが同時に 2 つ届くと、後の方は「止めています」になります（コードのまとめにも「残ること」として書かれています）。先の方は成功して記録を消すので、止めた状態は残りません。画面の送信ボタンは送信中に押せなくなるので、普通の操作ではまず起きませんが、5 回目の正しい入力が保存の失敗（`open` の保存）で故障になると、本人が 15 分止まります。 | 受け入れる弱点として `rules.md` の「知っておくこと」にも 1 行足してください。直す場合は、正しいパスワードのときだけ停止を飛ばして数え直す案がありますが、数え落とさないという条件（NFR4.8）と引き換えになるため、オーナーの判断に任せます。 | New |
| R-05 | Minor | apps/bouquet/src/test/java/com/bouquet/LocalSettingsTest.java > ビルドの定義を写す | テストの中から Gradle のラッパーを動かします。GitHub の CI では動かしておらず（コードのまとめにも書かれています）、ネットワークと Gradle の取得に頼る経路です。ここで詰まると全体のテストが止まります。 | CI に載せるときに、この 1 つの動きだけを先に動かして確かめてください。時間の上限を付けることも検討してください。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
| :--- | :--- | :--- |
| aidlc engine sensor-traceability --stage code-generation | PASS（gaps 0、orphans 0、invalid 0） | traceability.json の ID と対応先に抜けや余りはありません。 |
| gradlew test（全体） | 529 件、失敗 0、スキップ 0 | コードのまとめの件数と一致しました。 |
| gradlew test（LoginProtectionTest、SessionEndpointTest、ReturnAddressesTest、StepLimitsTest、LoginFailureStoreTest、RefusalRecordsTest、LocalSettingsTest） | BUILD SUCCESSFUL | 安全、保存のまとまり、時間の上限、戻り先、設定の足し方の中心のテストが通りました。 |
| git diff 86c7dd8 HEAD の名前一覧と source-manifest.json | 一致（108 件、作成 53、変更 55、削除 0） | 範囲の外のファイルや、足されたライブラリ（libs.versions.toml、lockfile の変更）はありません。 |

### Summary

Critical と Major はありませんでした。先に数える 1 つの SQL（停止中は何も変えない、停止後と 24 時間後は 1 回目に戻す、5 回目で停止）、計算の間は接続を持たないこと、段ごとの時間の上限と接続を返した後の元戻し、戻り先を表の型から作り直すこと、`/session` と `/session/extend` の 401 の答えとキャッシュなし、CSRF、V4 の制約と U1 のデータが使えること、`setupDev` が今の設定を 1 文字も変えずに足すことは、コードとテストで確かめられました。部品とデータベースのテスト 529 件（失敗 0、スキップ 0）を自分でも動かし、コードのまとめの数と一致しました。指摘は 5 件とも Minor で、テストの緩め、使われないコード、記録の不足、受け入れる弱点、CI の経路です。画面からの通しのテスト 48 件、行カバレッジの値、実際の `setupDev`、読み上げソフトと Safari での動作は、確かめていません。
