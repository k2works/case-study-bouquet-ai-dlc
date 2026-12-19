## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T03:40:23Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | .github/workflows/bouquet-ci.yml > 「すべて確かめる」の手順、apps/bouquet/build.gradle.kts > installTestBrowser | 画面からの通しのテストの Chromium を `install --only-shell chromium` だけで入れています。Linux の実行環境に必要な OS 側のライブラリーを入れる指定（`--with-deps` など）がなく、CI は GitHub で一度も動いていません。最初の Pull Request で、Linux 上の通しのテストが起動できずに失敗するおそれがあります（コードのまとめにも未確認と書かれています）。 | 最初の Pull Request で CI を動かして確かめます。起動に失敗したら、OS 側のライブラリーを入れる手順を CI に足します。確かめた結果をコードのまとめに記録します。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/code-generation/source-manifest.json > writes の `apps/bouquet/.gitkeep` | 作ったファイルの一覧に `apps/bouquet/.gitkeep` が入っていますが、このファイルは削除されていて存在しません。一覧の実在するパスは 214 件で、1 件だけ合いません。 | 削除したファイルは書き込みの一覧から外すか、削除したことが分かるように分けて書きます。 | New |
| R-03 | Minor | apps/bouquet/src/main/java/com/bouquet/ordering/internal/OrderingScreenService.java > placeWebOrder と issuedTo、apps/bouquet/src/main/resources/db/migration/V3__ordering.sql > customer_order.submission_key | 確定用の番号は使っても消えず、`customer_order.submission_key` に重なりなしの決まりがありません。同じ番号で確定を 2 回送ると受注が 2 件できます。これは U1 の設計の「U4 に渡すこと」として記録されており、U1 の欠陥ではありません。ただし U4 は、すでにある行に重なりがあっても付けられる形で重なりなしの決まりを足す必要があります。 | U4 の計画に、重なりなしの決まりの追加（開発用のデータを消すか、重なりを直す手順を含む）と、発行の記録を消す扱いを入れます。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `apps/bouquet/gradlew -p apps/bouquet test -Punit=u1`（リポジトリのいちばん上から） | BUILD SUCCESSFUL、1 分 38 秒。結果の XML の合計で 287 件、失敗 0、エラー 0、スキップ 0 | コードのまとめの「部品とデータベースのテスト 287 件、失敗 0」と一致します。 |
| 許可の表のテスト（PermissionTableTest）の読み取り | 画面用の入口の操作と画面のアドレスを、5 種類の呼び出し人ごとの表で確かめ、入口かアドレスを足して表に足さないと失敗する作りです | 許可の確認が、業務の入口ごとに実際に効いていることを確かめるテストです。 |
| source-manifest.json の実在確認 | 215 件のうち 214 件が実在。実在しないのは `.gitkeep` の 1 件 | 上の Minor の 2 件目です。 |
| traceability.json | 123 件の ID すべてに行があり、OK 83 件の対象ファイルはすべて実在、N/A 40 件は後続の Unit（u2、u3、u4）を指す | 主張は成り立っています。 |
| CI の Action の固定番号 | checkout、setup-java、setup-node、upload-artifact の 4 つとも、書かれた版のタグの番号と一致 | 公式の Action だけを番号で固定する方針どおりです。 |
| 画面からの通しのテスト、全体のカバレッジ（98.1%）、静的検査 | 今回は動かしていません（指示のコマンドは部品とデータベースのテストだけ） | コードのまとめの値は、この確認では裏づけていません。 |

### Summary

設計の決まりは、コードでおおむね守られています。確認した点は次のとおりです。画面用の入口が 2 段で、内側が 1 つの保存のまとまりで動き、外側が故障を結果に変えてログを 1 回だけ残します（`Entrance`）。業務の入口ごとに `OperatorCheck` で許可を確かめています。許可されたアドレスだけを通し、CSRF の印と Cookie の設定（HttpOnly、SameSite=Lax、本番は Secure）があります。ログインの番号は SHA-256 に変えて保存しています。ログにはアドレスの型と理由の名前だけを残し、例外の文章は出しません。待つ時間は設計どおりの値です。パスワードは Argon2id で、存在しない人にも同じ計算をします。CI は、権限を読み取りだけにし、秘密の値を使わず、Action を番号で固定しているので、公開のリポジトリでも安全です。手順書にも秘密の値は含まれません。Critical と Major はなく、Minor が 3 件です（CI の Linux での未確認、一覧の実在しない行、U4 へ渡す重なりなしの決まり）。部品とデータベースのテストは 287 件、失敗 0 でした。後続の Unit を止めるものはありません。ログインの期限とログアウトは、U2 が足すと記録されています。
