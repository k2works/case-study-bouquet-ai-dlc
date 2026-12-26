## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/reliability-design.md > 1 回の保存、および logical-components.md > 受け持ちと依存の向き | 会員の消去は、会員の行（accounts）、受注の行（ordering）、ログインの状態（accounts）を 1 つの取引で書き換える設計です（NFR8.59、BR33.2）。しかし実際のコードでは `accounts` の `allowedDependencies` は `shared` だけで、`ordering` が `accounts::parts` に依存しています（`apps/bouquet/src/main/java/com/bouquet/accounts/package-info.java`、`ordering/package-info.java`）。そのため accounts の部品から ordering は呼べません。一方、設計は `tool` を「業務ルールを持たず、`parts` の入口を呼ぶだけ」としています。取引を張る場所、会員の行のロックから受注の更新までの順番を持つ場所が、どの部品にも割り当てられていません。ordering の部品が accounts の入口を呼ぶのか、`tool` が取引を張るのかが決まっていません。決まらないと、accounts 側と ordering 側で別々の取引になって途中失敗で消し残しが出るか、accounts から ordering への依存で循環ができます | 会員の消去の取引の持ち主を決めて書く。たとえば、ordering の `parts` に会員の消去の入口を置き、accounts の道具だけの入口（会員の行のロックと置き換え、ログインの状態の削除）を同じ取引で呼ぶ。そのとき、ロックの順（会員、受注）と、消した受注の注文番号の一覧を返す方法（`UPDATE ... RETURNING` など）、`tool` が取引を張らないことを `logical-components.md` と `reliability-design.md` に書く。受注の消去（WF49）と確かめ（WF50）の置き場も同じ表で示す | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/security-design.md > 道具の入口を守る、performance-design.md > 起動、logical-components.md > 動かし方 | 道具の入口を `com.bouquet.tool` に置き、「画面のアプリの起動のクラスは変えない」としています。しかし既存の `BouquetApplication`（`@SpringBootApplication`、`com.bouquet` 直下）は `com.bouquet.tool` 以下も走査するので、道具のクラスが画面のアプリに入り込みます。道具の入口が起動時に動くクラスなら、画面のアプリの起動中に動いてしまいます。道具の入口が別の `@SpringBootApplication` なら、それが設定として拾われます。逆に、道具の入口が自分の走査の範囲を `tool` に限ると accounts と ordering の部品が見つかりません。`com.bouquet` 全体を走査すると、Controller、Thymeleaf、`WebSecurityConfiguration` を読み込み、「画面向けの部品を読み込まない」「Web を起こさない」と食い違います。さらに、パスワードの保存用の値を作る処理（`PasswordHasher`）や接続の設定が、画面側の設定に依存していないかも書かれていません。Modulith の `tool` モジュールの `allowedDependencies`（`accounts::parts`、`ordering::parts`、使うなら `shared`）も決まっていません。これでは NFR5.39 を守る作りを、実装者が推測せずに組めません | 道具の入口の組み立て方を設計に書く。どの部品を読み込むか（走査の範囲、除外の方法）、画面のアプリが `tool` を読み込まない方法、`web-application-type` と Web の設定を読み込まない方法、`PasswordHasher` と接続の設定の入手元、`tool` モジュールの `allowedDependencies`（`shared` の `EventLog` と日本時間の日付の部品を使う場合は `shared` も）を書く。画面のアプリを Web つきで起動したときに `tool` のクラスが動かない確かめも、構造のテストに足す | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/traceability.json > coverage（NFR11.19、NFR11.20、NFR11.21） | 対応表は NFR11.19〜NFR11.21 を `OK` としていますが、対応先に書かれていません。(1) NFR11.20 の対応先は「`@Tag("u7")`」と書かれていますが、`logical-components.md` のどの節にも `@Tag("u7")` も `-Punit=u7` もありません。(2) NFR11.21（手順書を別の人が実機で確かめる。AC5.3.1）の対応先は `reliability-design.md` の結果の行の節ですが、そこにあるのは自動テスト 1 本の話だけで、手順書の実機の確かめは出てきません。`logical-components.md` の動かし方にも書かれていません。(3) NFR11.19 の道具と業務ルールの行カバレッジ 90% の目標、警告 0 件、循環的複雑度 10 以下は、どの文書にもなく、境目の検査だけが対応しています。対応表が実態より広く「満たした」と主張しています | `@Tag("u7")` と `-Punit=u7`、90% の目標と計測の仕方、手順書の実機の確かめ（書いた人とは別の人、Gradle のタスクでの実行）を設計の本文に書くか、対応表の状態と対応先を実際の内容に合わせて直す | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/performance-design.md > 待ち、reliability-design.md > 止まったとき、logical-components.md > 故障の広がり | ロックの待ちの上限 5 秒をどう実現するかが書かれていません（PostgreSQL の `lock_timeout` をトランザクション内で設定するのか、既存の `statement_timeout=5000`（`application.yml` の `options`）に任せるのかなど）。既存の設定では、どの命令も 5 秒で打ち切られ、ロックの待ちもこれに入ります。そのため両者が同時に働き、故障の種類が区別できません。また「受注の受け付けを 5 秒まで待たせる」は、受け付け側の接続にも `statement_timeout` が働くので、待つ側は 5 秒で故障になります。この表の書き方は実態とずれています | 上限の実現方法（`lock_timeout` を使うか、`statement_timeout` に任せるか）と、受け付け側が受ける影響を書く。ロックの待ちの 5 秒と、操作全体の 3 秒（NFR1.37）の関係も 1 文で示す | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/reliability-design.md > 止まったとき | 「起動の接続の確かめで同じ上限が働く」とありますが、道具は Flyway を動かさず、設計に起動時の接続の確かめをする部品がありません。確かめがなければ、データベースに届かないことは最初の取引で分かります。その場合も 10 秒以内（NFR8.61）に入るかは、JVM と Spring の起動時間を含めて見積もられていません | 起動時に接続を確かめる部品を置くか、「最初の取引の接続の待ち（3 秒）で故障になる」と書き換える。起動時間の見積もりを足す | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/security-design.md > ロックと同時実行、reliability-design.md > 何度呼んでも壊れない | スタッフの停止で、対象がすでに停止しているかの確かめを、有効なスタッフの行をロックした後にやり直すかが書かれていません。同じ人を同時に 2 回停止するときの動き（2 回目は成功で何も変えない）を保証する順番が不明です。ログの出力を標準エラーにする方法（logback の出力先の切り替え）も、画面のアプリの設定と共有している以上、書かれていません | ロックの後に対象の状態を読み直す順番を書く。ログの出力先を標準エラーにする設定の置き場（道具専用の設定）を書く | Resolved (reviewer) |
| R-07 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/logical-components.md > 道具の入口の組み立て（部品の入手元、起動のクラス） | 「接続の設定は、アプリと同じ `application.yml` を使い、道具のプロファイルで足すのは、ログの出力先と `lock_timeout` だけ」とありますが、実コードでは接続先（`url`、`username`、`password`）は `application.yml` になく、`application-dev.yml`（プロファイル `dev`）にあります。道具の起動は、プロファイルに `tool` だけを指定する設計なので、このままではデータソースの URL が決まらず、起動できません。接続の待ち 3 秒などは `application.yml` にあるので、そちらは使えます。道具がどの環境の設定を受け取るか（`dev` を足すのか、環境変数で渡すのか、`.env.local` からのパスワードの渡し方）が決まっていません。手順書が前提にする接続の渡し方も決まりません | 道具の起動のプロファイル（`tool` に `dev` を足すなど）と、接続先とパスワードの入手元（`BOUQUET_DB_PASSWORD` を Gradle のタスクが渡すなど）を書く。`lock_timeout` を接続の設定で足すのか、取引の始めの `SET LOCAL` だけにするのかも 1 つに決める（logical-components.md と performance-design.md で書き方が違う） | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/scalability-design.md > 想定を超えたとき、logical-components.md > 故障の広がり | ロックの待ちの上限が、reliability-design.md と performance-design.md では 4 秒（`lock_timeout`）、scalability-design.md と logical-components.md では 5 秒と書かれています。5 秒は受け付け側の `statement_timeout` の値で、道具の上限ではありません | 4 秒に統一し、受け付け側の待ちは別に 5 秒で打ち切られると書く | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/nfr-design/reliability-design.md > 止まったとき（データベースに届かない） | 「最初の取引の接続の待ちで故障になる」と書いていますが、Hikari は既定で起動時に接続を試すので、データベースが止まっていると Spring の起動そのものが失敗します。その場合に `結果: 故障` の行を出すのが誰か（`ToolMain` が起動の例外を受けるのか）が書かれていません。また NFR8.61 の「起動の接続の確かめで同じ上限が働く」と書き方が食い違います | `ToolMain` が起動の失敗も受けて `結果: 故障` を出すことと、起動の失敗の場合の時間（3 秒の待ちを含めて 10 秒以内）を書く | New |

> R-01 Reviewer note: reliability-design.md の「1 回の保存」で、会員の消去の入口を ordering の `parts` に置き、ordering が取引を張り、accounts の `parts` を同じ取引で呼ぶ形になった。実コードの依存（`accounts` は `shared` だけ、`ordering` は `accounts::parts` に依存）と合う。ロックの順（会員、受注）、`UPDATE ... RETURNING` で注文番号を返すこと、`tool` が取引を張らないことも書かれている

> R-02 Reviewer note: logical-components.md に「道具の入口の組み立て」が入り、`ToolMain` と `ToolConfiguration`、走査の範囲、自動設定の除外、`@ConditionalOnProperty`、構造のテスト 3 本が書かれた。実コードでは Controller と `@Configuration`（`WebSecurityConfiguration`）は `web`、`storefront`、`staffconsole` にだけあり、`accounts`、`ordering`、`catalog`、`shared` を走査しても Web の部品は入らない。`PasswordHasher` は `accounts/internal` にあり、Web の Bean に依存しない。ただし接続の設定の入手元に誤りがある（N1）

> R-03 Reviewer note: logical-components.md の「確かめと計測」に、`@Tag("u7")` と `-Punit=u7`、90% の目標と計測の仕方、警告と複雑度、手順書の実機の確かめが書かれ、対応表の対応先と一致した

> R-04 Reviewer note: `SET LOCAL lock_timeout` で実現し、`statement_timeout` との関係、受け付け側への影響、3 秒との関係が書かれた。ただし上限の秒数が文書で食い違っている（N2）

> R-05 Reviewer note: 「最初の取引の接続の待ちで故障」と書き換え、起動を 5 秒前後と見込んだ。ただし起動で接続に失敗する場合の扱いが残っている（N3）

> R-06 Reviewer note: スタッフの停止は、ロックの後に状態を読み直す順番が書かれた。標準エラーへの出力は、`logback-spring.xml` の `springProfile name="tool"` に置く

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 構造検査ツール | 実行しなかった | NFR 設計の段階で指定がない。`package-info.java`、`BouquetApplication.java`、`application.yml`、`application-dev.yml`、`logback-spring.xml` を読んで照らした |

### Summary

1 回目の指摘 R-01 から R-06 は、成果物に反映されています。会員の消去の取引の持ち主、道具の入口の組み立て、対応表の対応先は、実コードの依存の向きと合います。ただし、道具が接続先をどこから受け取るかが実コードと合わず（接続先は `application-dev.yml` にあり、道具は `tool` だけを指定する）、このままでは道具が起動できないため、Major が 1 件あり NOT-READY です。

**確かめたこと**

- `accounts` は `shared` だけ、`ordering` は `shared`、`accounts::parts`、`catalog::parts` に依存する（`package-info.java`）。取引の持ち主の設計と合う
- `@Controller` と `@Configuration` は `web`、`storefront`、`staffconsole` にだけある。走査の範囲に入れない設計と合う
- `PasswordHasher` は `accounts/internal` の `@Component` で、Web の Bean に依存しない
- `BouquetApplication` は `@SpringBootApplication`。`@ConditionalOnProperty` で `tool` のクラスを止める設計で足りる
- 接続の待ちの 3 秒と `statement_timeout` の 5 秒は `application.yml` にある。接続先は `application-dev.yml` にある（N1）
- 対応表 NFR11.19 から NFR11.21 の対応先は、本文にある
