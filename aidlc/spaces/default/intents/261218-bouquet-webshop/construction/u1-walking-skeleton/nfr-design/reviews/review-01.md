## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T01:28:59Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/reliability-design.md > 保存のまとまり、メールアドレスの重なりの扱い、および observability-design.md > 故障は 1 か所だけで残す | 保存のまとまりの始まりと終わりを「業務の部品の画面用の入口」に置く一方で、(a) 同時登録で表の決まりに当たったときに `DUPLICATE` を返す、(b) 想定外の故障を `failed` として返す（契約 C0、BR1.2、BR1.5）、(c) 故障のログは最も外側の 1 か所だけ、と決めている。PostgreSQL は、重複の失敗の後、同じ保存のまとまりの中では次の命令を受け付けない。そのため、保存のまとまりの内側で例外を捕まえて `DUPLICATE` や `failed` に変えることはできない。変える位置は保存のまとまりの外側にしかない。また、契約は `failed` を戻り値としているのに、設計は故障を例外として最も外側まで運ぶ前提に読める。この 2 つの食い違いを、どこで例外を戻り値に変えるか、誰がログを書くかを決めずに残している | 画面用の入口を、保存のまとまりを持つ内側の処理と、例外を `DUPLICATE`・`failed` に変える外側の処理の 2 段で作ると決めて書く。`failed` を戻り値で返す場合、ログを書く場所（外側の入口か、web の最も外側か）を 1 つに決め、原因の例外を `failed` に持たせるかを書く。NFR8.2 の同時登録テストが、この経路を通ることを確かめる項目に足す | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/security-design.md > 許可（NFR5.1〜NFR5.4）、呼び出しが通る順番 | 許可の境目そのものは、業務の部品の入口での確認で成り立っている。ただし数え上げは入口の操作だけで、画面のアドレス（Spring MVC の処理の割り当て）は数えていない。Spring Security の一覧は、ログインが要るアドレスも含めて「通す」だけなので、一覧に足したアドレスが入口を呼ばずに返しても、テストは気づかない。また (a) 「許可の表の 1 行に 1 つの操作」と書くが、表には 1 行に複数の操作（Ordering の確かめる・発行・確定、Accounts の会員登録・ログイン）があり、1 対 1 にならない。(b) 「どの操作も最初に C1 を呼ぶ」と書くが、「誰でも」の操作と、Accounts 自身の会員登録・ログインでは、確かめる相手・要求する種類が決まらない。(c) 一覧にないアドレスを断る応答（403 か「ページが見つかりません」か）と、Spring Security 既定で失敗の画面（`/error`）への内部の転送にも許可の確認が掛かる点が書かれておらず、「誰でも」の例外が効くか不明 | 数え上げを、Spring MVC の処理の割り当て、アドレスの一覧、許可の表の 3 つの突き合わせにする（処理が呼ぶ入口の操作を 1 つに決める）。テスト側の表は操作を単位にすると書く。「誰でも」の操作と Accounts 自身の操作の扱い（C1 を呼ぶか、呼ばないか）を書く。一覧にないアドレスの応答と、`/error` の転送を許すことを書く | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/security-design.md > CSRF（NFR5.5） | CSRF の印の置き方（専用の Cookie と画面の隠れた欄、HttpOnly）は、Thymeleaf と Spring Security で作れる。ただし (a) 印の Cookie の SameSite、Secure、Path が決まっていない（ログインの Cookie にだけ書かれている）。(b) ログインの番号は独自なので、Spring Security の認証の仕組みによる印の取り替えが働かず、ログイン・会員登録の後も印が替わらない。(c) 呼び出しの順番の図は「保存の操作なら」と書くが、NFR5.5 と Spring の既定は、保存でない「確認へ進む」や行の増減も含む、読み取り以外のすべての送信である | 印の Cookie の属性を、ログインの Cookie と同じ決まりで書く。ログインと会員登録の成功のたびに印を取り替えるかを決めて書く。図の文を「読み取り以外のすべての送信」に直す | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/reliability-design.md > 待つ時間（NFR8.5、Q4） | 「空きを待つ 3 秒 + 返事を待つ 6 秒 = 10 秒以内」の足し算は、接続の確かめ（Hikari の既定の確かめの時間 5 秒は、接続の取得待ちの 3 秒の外側で効く）、COMMIT など保存のまとまりの途中の命令、データベース側の 5 秒と、プログラム側の 6 秒（pgjdbc の `socketTimeout`、`connectTimeout`）の設定名の対応を書いていない。このままだと、「一時停止」の確かめ（2）で 10 秒を超えるかどうかが、設定を決めるまで分からない | 設定名（Hikari の `connectionTimeout`、`validationTimeout`、pgjdbc の `connectTimeout`、`socketTimeout`、`statement_timeout`）と値を表にし、確かめの時間を `connectionTimeout` 以下にする。1 回の呼び出しで最初の命令が止まった場合の最長を、足し算で書き直す。確かめ方の（2）で、10 秒と 30 秒の両方を測ると書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/scalability-design.md > 読み方（NFR1.4）、security-design.md > 入力と出力 | 「受注一覧は受注の表だけを 1 回で読む。構成の行は読まない」「花束の一覧も 1 回」と書くが、Spring Data JDBC は、集約（受注、花束）を `findAll` で読むと、子の行（構成）も読む。何もしないと、花束 20 件で 1 + 20 回の問い合わせになる。読み取り用の形（`@Query` で返す一覧用の型）を使うと書いていない。数える部品のテストで気づけるが、設計の決定が抜けている。また、受注一覧（BR4.9）は「すべての受注」を出すので、受注 9,000 件のとき 1 画面に 9,000 行を出す。NFR1.1 は受注 100 件で測るため、この量での画面の作る時間は確かめられない | 一覧は、集約でなく一覧用の読み取りの型で読むと書く。受注一覧を分けて出す判断を、「Build and Test の負荷テストの前に決める宿題」として、受注 9,000 件の画面の作る時間とともに、`performance-design.md` に書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/security-design.md > 注文の入力の渡し方、performance-design.md > JavaScript の役割 | (a) `interaction-spec.md` の S-02c の「戻る」は、確認の画面に戻さず完了の画面を出すと決めているが、設計は S-02c への移動だけを書き、S-02b（POST の応答で `no-store`）へ戻ったときの動き（再送の確認、新しい番号の発行）に触れていない。(b) 「Enter キーで動くのは『保存する』」の作り方がない。HTML では、最初の送信ボタンが Enter の動きになるため、行の「足す」「外す」のボタンが前にあると保存にならない。見えない重複のボタンは、NFR2 の確かめ（axe）に引っかかりやすい | (a) 戻ったときの扱いを、U1 で守るか U4 へ送るかを決めて書く。(b) 行の増減のボタンを、入力欄の外の別の送信先に置くか、保存のボタンを先に置く方法を決めて書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/logical-components.md > まとまり、security-design.md > 入力と出力、reliability-design.md > 日付と金額 | 自動検査で失敗にするものが 4 つある（`th:utext` の禁止、今の日時を求めるコードの禁止、ほかの部品のスキーマを読む SQL の禁止、部品の境目の依存の検査）。Spring Modulith の検査以外は、使う道具を決めていない。ArchUnit（Modulith が内部で使う）、Checkstyle、テンプレートの走査のどれで作るかによっては、承認済みの道具の一覧の外のライブラリを足すことになり、承認が要る。部品の境目では、shared と web を Modulith でどう扱うか（`OPEN` の部品にするか、`allowedDependencies` に書くか）、`screen` と `parts` を名前付きの入口で表すことも書かれていない | 4 つの検査を、承認済みの道具のどれで作るかを表にする。新しい依存が要る場合は、承認を求めると書く。shared と web の Modulith での扱いと、入口の 2 種類を表す方法を `logical-components.md` に 1 行ずつ足す | New |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-design/observability-design.md > 確かめ方、security-design.md > 個人情報とログ | ログの確かめ（個人情報が出ないこと）は、主要な流れ、故障、メールの重なりの 3 つだけである。骨組み（Spring MVC の入力の変換の誤りなど）が、警告以上で入力された値を書くことがある。注文の入力の送信で、文字の形が違う、長すぎる、数が違うなどの壊れた送信を試す項目がない。例外の文章を残さない決めは、骨組みのログには及ばない | ログの確かめに、壊れた入力（数でない注文番号、長すぎる欄、不正な文字の並び）を足す。骨組みのログの出力先を、一覧の形に合わせるか、警告以上の例外の文章を出さない設定にするかを決めて書く | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u1-walking-skeleton/nfr-requirements/traceability.json、nfr-requirements/security-requirements.md > NFR5.5、functional-design/entities.md > LoginSession.sessionId、functional-design/rules.md > BR1.4 | 前の点検の指摘 9 件のうち、設計で決まったのは R-01（誰でもの例外の表）、R-02（印の置き場と SHA-256）、R-03（測り方）、R-04（数える部品）、R-05（ポートの固定、一時停止、待ちの上限）、R-06（JavaScript なしの代わりの方法）、R-09（入力の渡し方）である。ただし上流の文書の書き直しが残っている。R-02 の「印の置き場がメモリーに依存しない」の 1 行（NFR5.5）と `entities.md` の `sessionId`（「推測できない値」のまま）、R-09 の BR1.4 への確定用の番号の追加、R-08 の先送りの内容（NFR1〜NFR7 が、すべて `OK` で、先送りの注がない）が、そのままである。R-07（版の下限）は `tech-stack-decisions.md` で直っている | 設計の決定に合わせて、NFR5.5 の 1 行、`entities.md` の `sessionId`、BR1.4 の一覧、`nfr-requirements/traceability.json` の `target` を直す。これらは Functional Design または NFR Requirements の持ち主の文書なので、直す段階をステップ計画の前に決める | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 検査ツール | 実行していない。ステージ定義の検査（required-sections、upstream-coverage、traceability など）はセンサーとしてエンジンが動かす。ここで走らせる指定はない | 構造は手で確認した。`traceability.json` の `upstream_ids` は NFR1.1〜NFR11.5 の 47 件で、NFR Requirements の ID と一致する。`GAP` の行はない。NFR11.1、11.2、11.4、11.5 を `N/A`（Infrastructure Design とコードの計画）にしているのは、ステージの範囲に合っている |
| 手での突き合わせ | 部品の呼べる相手は、`components.md` の `depends_on`（Catalog から Accounts、Ordering から Catalog と Accounts）と一致する。画面用の入口と部品用の入口の分け方は、契約 C1（`screen` と `internal`）と一致する。Q1〜Q5 の答えは、設計の内容と合う | 設計どうしの矛盾、契約との矛盾は、上の Major の 1 件（契約 C0 の `failed` を戻り値とする約束と、故障を最も外側で 1 回だけ残す決めの間）のほかは見つからなかった |

**確かめたこと**

- 認可の境目：許可の判断は業務の部品の入口で毎回行い、Spring Security には「一覧」と CSRF だけを任せる分担は、ADR-006 と C1 に合い、このスタックで作れる。入口の数え上げと、表の全行のテスト（ログインなし、得意先、3 つの役割）が、境目の本体を確かめている。
- CSRF の印（専用の Cookie と画面の隠れた欄）は、Spring Security の `CookieCsrfTokenRepository` と Thymeleaf で作れ、HTTP セッションを使わずに、ログインの前も使える。
- 保存の順序（確定用の番号の発行、確定、注文番号のシーケンス）、状態をデータベースとブラウザーに置く方針、スキーマごとの置き場は、NFR1.3、NFR8.3、NFR8.4 と合う。
- 部品の境目と Spring Modulith の検査は、`components.md` の依存の向きと合い、輪はない。

**確かめられなかったこと**

- Spring Boot 4.2、Spring Security 7 系、Spring Modulith 2.2 系での設定の名前と既定の振る舞い（CSRF の Cookie の既定、`/error` への転送の許可、Hikari と pgjdbc の設定名）。配布元を見られず、一般的な知識による。ステップ計画で、依存関係の解決と、動かして確かめること。
- 20 人の同時ログインでの Argon2id のメモリー（およそ 380 MiB）。負荷テストで確かめる（設計もそう書いている）。

### Summary

契約と要件に反する大きな欠陥はなく、認可の境目、CSRF、状態の置き場、部品の境目は、このスタックで作れる。READY とするが、保存のまとまりの外側で `DUPLICATE` と `failed` に変える位置とログを書く場所（Major 1 件）を、ステップ計画の前に決めること。そのほかは Minor で、前の点検の 9 件のうち上流の文書に書き直しが残るもの（R-02、R-08、R-09）を含む。
