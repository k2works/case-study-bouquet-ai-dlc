## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T01:17:34Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/security-requirements.md > NFR5.1、NFR5.2 と observability-requirements.md > NFR10.4 | NFR5.2 は「使える人を書いていない入口は断る。すべての入口を数え上げて確かめる」とするが、NFR10.4 の「使えるかを答える入口」は `rules.md` の許可の表にない。ログイン前に開く画面の静的ファイルや故障の画面も表にない。そのまま実装すると、数え上げテストが失敗するか、入口が断られる | 許可の表（または NFR5.2）に、健康確認の入口と静的ファイル、故障の画面を「誰でも」の例外として明記する。数え上げテストの対象と例外を決める | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/security-requirements.md > NFR4.4、NFR5.5 と scalability-requirements.md > NFR1.3 | CSRF の印（NFR5.5）はログインと会員登録の前にも要る。Spring Security の既定では印を HTTP セッション（メモリー）に置く。NFR4.4 は独自のログインの番号を使うため、印の置き場が決まっていない。メモリーだけに置くと NFR1.3（プログラムを 2 つ動かしても困らない）と NFR8.4（入れ直し）に反する。また `entities.md` の LoginSession.sessionId は「推測できない値」とあり、NFR4.4 の「SHA-256 の値を保存」と書き方が合わない | NFR5.5 に、印の置き場がプログラムのメモリーに依存しないことを 1 行足す（方式は NFR Design で決める）。`entities.md` の LoginSession は、保存するのが番号の SHA-256 の値であることを書き直す | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/performance-requirements.md > NFR1.1、NFR1.2 | 測り方があいまい。(a) 「操作してから 1 秒以内」の終点がない（読み込み完了か、操作できる状態か）。(b) 20 回のうち 5 回を除くと 15 回で、95 パーセンタイルは実質最大値に近い。(c) JVM の暖機の扱いがない。(d) 不合格にできるのは開発者のパソコンだけで、CI では記録のみ。誰がいつ測るかが決まっていない | 終点（例：Playwright の load 完了）と、暖機後の標本数を決める。開発者のパソコンでの測定をどの手順で誰が行うか、Bolt の完了条件に入れるかを書く | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/scalability-requirements.md > NFR1.4 | 問い合わせ回数を数える方法が決まっていない。JPA の統計は使えず、データソースを包む道具は、承認した使う道具の一覧（`tech-stack-decisions.md`）にない。外部ライブラリの導入には承認が要る | 数える方法を決める。道具を足すなら一覧に載せて承認を得る。または NFR Design で、テスト用の数え方を指定すると記す | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/reliability-requirements.md > NFR8.5 | 「データベースを止めて動かし直す」自動テストを Testcontainers で行うと、コンテナを止めて起動し直したときに公開ポートが変わり、アプリの接続先が戻らないことがある。10 秒と 30 秒の目標を満たすには、接続の取得待ちと接続の確かめの設定も要る。目標は達成できるが、確かめ方が書かれていない | 確かめ方に、ポートを固定するか、止め方を一時停止にするか、中継を挟むかを決めて書く。接続の取得待ちの上限を 10 秒未満にすることを、設定の条件として足す | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/performance-requirements.md > 「画面の品質」の下の注（JavaScript が動かないとき）、NFR2.3 | 「JavaScript が動かないときも、保存と注文はできる」に確かめ方がない。花束の行の増減（最大 50 行）は、JavaScript なしだと、送信して行を足す形になる。NFR2.3 の「すぐに読み上げられる」は、確かめ方が手での確認だけで、合否の基準がない | JavaScript を止めた状態で、単品の登録から注文までを通す自動テストを 1 本足す。行の増減の代わりの方法を NFR Design で決めると記す。NFR2.3 には、誤りの領域の属性（例：ライブ領域）の有無を axe とテストで確かめる基準を足す | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md > 選んだもの（Gradle、JaCoCo、google-java-format の版） | Java 25 には、Gradle 9.1 以上、JaCoCo 0.8.14 以上、新しい google-java-format が要る。「9 系」「0.8 系」では、古い版も当てはまり、ステップ計画の前に不整合を許す | 最低の版を書く（Gradle 9.1 以上、JaCoCo 0.8.14 以上）。ステップ計画で版を決めるときに、Java 25 での動作確認を完了条件に入れる | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/traceability.json > coverage（NFR1、NFR2、NFR3、NFR4、NFR7） | NFR4（5 回失敗の停止は U2）、NFR1（2 秒の負荷テストは Build and Test）、NFR2（キーボードだけは一部の流れ）、NFR3（Safari と Edge は Build and Test）、NFR7（消去の手順は U7）が、すべて `OK` になっている。本文では先送りと書いてあるが、一覧では読み取れない | 先送りの部分は `target` に、ユニット名と先送りの内容を足す。または別の行に分けて記録する | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/security-requirements.md > NFR6.1 と functional-design/rules.md > BR1.4 | NFR6.1 は確定用の番号もログに出さないとするが、BR1.4 の一覧にはない（矛盾ではなく、NFR のほうが広い）。画面の確定の入力を、アドレスに入れずに渡す方法（S-02a から S-02b）は、NFR1.3 の「入力の途中の内容をメモリーだけに置かない」と合わせて NFR Design で決める必要がある | BR1.4 の一覧に確定用の番号を足す。S-02b の入力の受け渡しの方式（POST のまま表示するか、保存するか）を NFR Design の宿題として `scalability-requirements.md` に 1 行記す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検査ツール | 実行していない。ステージ定義に、このレビューで走らせる検査ツールの指定はなく、センサーはエンジンが実行する | 構造の確認は、手で行った。`traceability.json` の `upstream_ids` は NFR1〜NFR11 で、`requirements.md` の NFR1〜NFR11 と一致する。各 NFR に、`NFRx.y` が割り当てられている |
| 手での突き合わせ | 11 画面の数（S-01、S-02a〜S-02c、S-03、S-04、S-04b、S-05b、S-08、S-09、S-10）が `functional-spec.md` と一致。許可の表、断る理由、画面の文章（BR1.2、BR1.5、BR2.4、BR5.4）が、NFR8.1、NFR4.3、NFR5.3、NFR10.2 と合う | 編集後の `functional-spec.md`、`rules.md`、`entities.md`、`components.md` の中に、これらの条件と食い違う箇所は見つからなかった。サーバー側の画面の描画への切り替えとも矛盾しない。軽い不整合は上の 2 行目と最後の行のとおり |

**確かめたこと**

- 数値の整合：NFR1（2 秒）に対して U1 は 1 秒で、余裕がある。20 人、1 日 100 件、90 日の見積もりは、`requirements.md` の NFR1 と一致する。
- Argon2id の下限（メモリー 19 MiB、繰り返し 2、並列 1）は、Spring Security の `Argon2PasswordEncoder` と Bouncy Castle で設定できる値で、OWASP が示す下限と同じ。保存を 1 秒以内に収められる大きさである。
- 技術の組み合わせ：Java 25 と Spring Boot 4 系、Spring Security、Spring Data JDBC、Flyway、Thymeleaf、PostgreSQL、Testcontainers、Playwright と axe（Java 版）に、原理上の非互換は見つからなかった。リポジトリは Playwright 1.65.1 を使っているため、1.66 系の選択も妥当。Spring Data JDBC の一覧の取得は、子の行の問い合わせが親の数に比例しない形にできる。
- 部品の境目：Spring Modulith は、同じ 1 つのプログラムの中の部品の依存を検査するもので、`components.md` の構成と合う。

**確かめられなかったこと**

- 「Spring Boot 4.2 系」「Spring Modulith 2.2 系」「Checkstyle 14 系」「Spotless 8 系」「ESLint 10 系」「PostgreSQL 18 系での Flyway の対応」の、実在と組み合わせの対応。配布元を見られず、オーナーが 2026-12-19 に確かめたという記述に頼っている。ステップ計画で、依存関係の解決とビルドが通ることを確かめること。
- Java 25 上での、Bouncy Castle 1.8x、axe（Java 版）4.14 系、JaCoCo の動作。
- 20 人の同時利用での、Argon2id（1 回 19 MiB）の同時実行によるメモリーの負荷。負荷テストで確かめる。

### Summary

Critical と Major はなく、すべての要件に測れる確かめ方があり、選んだ技術の組み合わせにも、原理上の非互換は見つからなかったので、READY とする。軽い指摘は、入口の許可の表と健康確認の入口の食い違い、CSRF の印の置き場、測り方のあいまいさ、版の下限、トレーサビリティの状態が中心で、NFR Design かステップ計画で直せる。
