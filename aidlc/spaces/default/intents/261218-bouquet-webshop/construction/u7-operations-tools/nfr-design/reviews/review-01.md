## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/reliability-design.md > 1 回の保存、および logical-components.md > 受け持ちと依存の向き | 会員の消去は、会員の行（accounts）、受注の行（ordering）、ログインの状態（accounts）を 1 つの取引で書き換える設計です（NFR8.59、BR33.2）。しかし実際のコードでは `accounts` の `allowedDependencies` は `shared` だけで、`ordering` が `accounts::parts` に依存しています（`apps/bouquet/src/main/java/com/bouquet/accounts/package-info.java`、`ordering/package-info.java`）。そのため accounts の部品から ordering は呼べません。一方、設計は `tool` を「業務ルールを持たず、`parts` の入口を呼ぶだけ」としています。取引を張る場所、会員の行のロックから受注の更新までの順番を持つ場所が、どの部品にも割り当てられていません。ordering の部品が accounts の入口を呼ぶのか、`tool` が取引を張るのかが決まっていません。決まらないと、accounts 側と ordering 側で別々の取引になって途中失敗で消し残しが出るか、accounts から ordering への依存で循環ができます | 会員の消去の取引の持ち主を決めて書く。たとえば、ordering の `parts` に会員の消去の入口を置き、accounts の道具だけの入口（会員の行のロックと置き換え、ログインの状態の削除）を同じ取引で呼ぶ。そのとき、ロックの順（会員、受注）と、消した受注の注文番号の一覧を返す方法（`UPDATE ... RETURNING` など）、`tool` が取引を張らないことを `logical-components.md` と `reliability-design.md` に書く。受注の消去（WF49）と確かめ（WF50）の置き場も同じ表で示す | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/security-design.md > 道具の入口を守る、performance-design.md > 起動、logical-components.md > 動かし方 | 道具の入口を `com.bouquet.tool` に置き、「画面のアプリの起動のクラスは変えない」としています。しかし既存の `BouquetApplication`（`@SpringBootApplication`、`com.bouquet` 直下）は `com.bouquet.tool` 以下も走査するので、道具のクラスが画面のアプリに入り込みます。道具の入口が起動時に動くクラスなら、画面のアプリの起動中に動いてしまいます。道具の入口が別の `@SpringBootApplication` なら、それが設定として拾われます。逆に、道具の入口が自分の走査の範囲を `tool` に限ると accounts と ordering の部品が見つかりません。`com.bouquet` 全体を走査すると、Controller、Thymeleaf、`WebSecurityConfiguration` を読み込み、「画面向けの部品を読み込まない」「Web を起こさない」と食い違います。さらに、パスワードの保存用の値を作る処理（`PasswordHasher`）や接続の設定が、画面側の設定に依存していないかも書かれていません。Modulith の `tool` モジュールの `allowedDependencies`（`accounts::parts`、`ordering::parts`、使うなら `shared`）も決まっていません。これでは NFR5.39 を守る作りを、実装者が推測せずに組めません | 道具の入口の組み立て方を設計に書く。どの部品を読み込むか（走査の範囲、除外の方法）、画面のアプリが `tool` を読み込まない方法、`web-application-type` と Web の設定を読み込まない方法、`PasswordHasher` と接続の設定の入手元、`tool` モジュールの `allowedDependencies`（`shared` の `EventLog` と日本時間の日付の部品を使う場合は `shared` も）を書く。画面のアプリを Web つきで起動したときに `tool` のクラスが動かない確かめも、構造のテストに足す | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/traceability.json > coverage（NFR11.19、NFR11.20、NFR11.21） | 対応表は NFR11.19〜NFR11.21 を `OK` としていますが、対応先に書かれていません。(1) NFR11.20 の対応先は「`@Tag("u7")`」と書かれていますが、`logical-components.md` のどの節にも `@Tag("u7")` も `-Punit=u7` もありません。(2) NFR11.21（手順書を別の人が実機で確かめる。AC5.3.1）の対応先は `reliability-design.md` の結果の行の節ですが、そこにあるのは自動テスト 1 本の話だけで、手順書の実機の確かめは出てきません。`logical-components.md` の動かし方にも書かれていません。(3) NFR11.19 の道具と業務ルールの行カバレッジ 90% の目標、警告 0 件、循環的複雑度 10 以下は、どの文書にもなく、境目の検査だけが対応しています。対応表が実態より広く「満たした」と主張しています | `@Tag("u7")` と `-Punit=u7`、90% の目標と計測の仕方、手順書の実機の確かめ（書いた人とは別の人、Gradle のタスクでの実行）を設計の本文に書くか、対応表の状態と対応先を実際の内容に合わせて直す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/performance-design.md > 待ち、reliability-design.md > 止まったとき、logical-components.md > 故障の広がり | ロックの待ちの上限 5 秒をどう実現するかが書かれていません（PostgreSQL の `lock_timeout` をトランザクション内で設定するのか、既存の `statement_timeout=5000`（`application.yml` の `options`）に任せるのかなど）。既存の設定では、どの命令も 5 秒で打ち切られ、ロックの待ちもこれに入ります。そのため両者が同時に働き、故障の種類が区別できません。また「受注の受け付けを 5 秒まで待たせる」は、受け付け側の接続にも `statement_timeout` が働くので、待つ側は 5 秒で故障になります。この表の書き方は実態とずれています | 上限の実現方法（`lock_timeout` を使うか、`statement_timeout` に任せるか）と、受け付け側が受ける影響を書く。ロックの待ちの 5 秒と、操作全体の 3 秒（NFR1.37）の関係も 1 文で示す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/reliability-design.md > 止まったとき | 「起動の接続の確かめで同じ上限が働く」とありますが、道具は Flyway を動かさず、設計に起動時の接続の確かめをする部品がありません。確かめがなければ、データベースに届かないことは最初の取引で分かります。その場合も 10 秒以内（NFR8.61）に入るかは、JVM と Spring の起動時間を含めて見積もられていません | 起動時に接続を確かめる部品を置くか、「最初の取引の接続の待ち（3 秒）で故障になる」と書き換える。起動時間の見積もりを足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/security-design.md > ロックと同時実行、reliability-design.md > 何度呼んでも壊れない | スタッフの停止で、対象がすでに停止しているかの確かめを、有効なスタッフの行をロックした後にやり直すかが書かれていません。同じ人を同時に 2 回停止するときの動き（2 回目は成功で何も変えない）を保証する順番が不明です。ログの出力を標準エラーにする方法（logback の出力先の切り替え）も、画面のアプリの設定と共有している以上、書かれていません | ロックの後に対象の状態を読み直す順番を書く。ログの出力先を標準エラーにする設定の置き場（道具専用の設定）を書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 構造検査ツール | 実行しなかった | NFR 設計の段階で、検査ツールの指定がなかった。構造の確かめは、コードの `package-info.java`（accounts、ordering の `allowedDependencies`）と `BouquetApplication`、`application.yml` を読んで行った |

### Summary

NFR の条件を設計に落とした網羅は広く、ロックの順（スタッフ、会員、受注）と番号の昇順は一貫していて、デッドロックの形も見当たりません。しかし、会員の消去の取引を張る場所が依存の向き（ordering → accounts）と合わず、道具の入口の組み立てが画面のアプリの走査と衝突し、対応表に実際にない対応が `OK` で並んでいます。この 3 点（Major）を直してから、再度見てください。

**確かめたこと**

- NFR1.37〜NFR11.21 のうち、各設計文書への対応先の実在を 1 件ずつ見た（NFR11.19、NFR11.20、NFR11.21 に不足）
- ロックの種類と順序、スタッフの停止の昇順、会員の消去と受注の受け付けの共有ロック、デッドロックの形（問題なし。N6 の細部のみ）
- ロックの待ち（5 秒）、接続の待ち（3 秒、`application.yml` の `connection-timeout`）、`statement_timeout`、10 秒以内の関係（N4、N5）
- 結果の行が標準出力の最初に来る作り（バナーなし、ログは標準エラー、`--quiet`）と、Flyway を動かさない前提（整合。logback の出力先の置き場だけ N6）
- 依存の向き: `tool` は accounts、ordering の `parts` だけ。`accounts` は `shared` だけに依存し、`ordering` が `accounts::parts` に依存する（N1、N2）
- 完全な実装コードを書かない制約（守られている）
