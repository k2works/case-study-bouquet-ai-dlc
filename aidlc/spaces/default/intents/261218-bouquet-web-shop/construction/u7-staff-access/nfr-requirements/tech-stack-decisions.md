# 使う技術：U7 スタッフの入り口

U7 で新しく足すライブラリはありません。有料のサービスも使いません。次の技術を、版も含めてそのまま使います。

- [U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）
- [U2 の決定](../../u2-inventory/nfr-requirements/tech-stack-decisions.md)（TSD-7）
- [U6 の決定](../../u6-projection/nfr-requirements/tech-stack-decisions.md)（TSD-8）
- [U3 の決定](../../u3-catalog/nfr-requirements/tech-stack-decisions.md)（TSD-9、TSD-10）
- [U4 の決定](../../u4-web-order/nfr-requirements/tech-stack-decisions.md)（TSD-11、TSD-12）

もとにした文書：

- [機能の設計](../functional-design/functional-spec.md)（functional-spec）
- [業務の決まり](../functional-design/rules.md)（rules）
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）
- [今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）

今の技術の一覧はアプリを作る前のもので、アプリの技術は U1 の決定が正です。

## U7 で要ることと、使う技術

| 要ること | 使う技術（今の版） | 足りると考えた理由 |
| :--- | :--- | :--- |
| パスワードの再設定の変換 | Spring Security 7.2.1 の `Pbkdf2PasswordEncoder`（U1 の `Pbkdf2PasswordHasher`） | 登録と同じ変換をそのまま使う（NFR5.5）。TSD-5 のまま |
| 操作の確かめの値（CSRF）。`fetch` で送るログアウトも含む | Spring Security 7.2.1 の `CookieCsrfTokenRepository`（U1 の `GatewayConfiguration`） | 今の画面の入れ替えも、同じ値を送って確かめている。ログアウトを `fetch` で送っても、同じ確かめで足りる（NFR7.33） |
| 入り口の確かめ、クッキーの扱い、答えのヘッダー（残りの時間） | Spring Security 7.2.1 のフィルターの仕組みと、Spring MVC（Spring Framework 7.1 系）。今の `StaffGateFilter` と `StaffCookies` | ヘッダーを足すことと、印が届いたときだけクッキーを消すことは、今の仕組みの中で書ける。Spring Security のログイン画面とセッションは使わない（TSD-5 のまま） |
| アプリの中の失敗の数と、名前ごとの区切り | Java 25 の標準（`java.util.concurrent` の入れ物と鍵、`MessageDigest` の SHA-256） | 1 つのアプリの中だけのことで、ライブラリは要らない（Q2、Q3。TSD-13） |
| 30 分の判断、延ばさない確かめ、24 時間の片付け | H2 2.2.224 と JdbcClient（U1 のまま）。今の表 `staff_session` | 表と項目を足さない。表の形の番号は 6 のまま |
| 管理用のコマンドの見せない入力 | Java の `Console`（U1 の `RegisterStaffCommand` のまま） | 再設定と停止も、同じ尋ね方で足りる（NFR5.6） |
| 知らせの窓、タブどうしの分け合い | 全画面用の動きのファイル（ライブラリなしの JavaScript。TSD-7）と、ブラウザーにある `dialog`、`localStorage`、`storage` の出来事 | Chrome と Edge の最新版にあり、新しいライブラリは要らない（NFR10.10） |
| 時刻を進める試験 | 試験の中で起動したアプリ（`@SpringBootTest`。`EntryTestApp` と同じ形）で `JapanClock` のもとの時計を差し替える。ブラウザーは Playwright for Java 1.66.1 の時計（`page.clock()`） | `EntryTestApp` は `JapanClock` を差し替えており、U6 の S3 で `page.clock()` を使っている。新しいライブラリは要らない（TSD-14） |
| 使いやすさの検査 | axe（4.14.1）と Playwright（U1 のまま） | 知らせの窓を開いた状態で検査できる（NFR9.21） |

### 今の版で足りるか

| 技術 | 今の版 | U7 で足りるか |
| :--- | :--- | :--- |
| Spring Boot | 4.2.1 | 足りる。設定を足すだけ |
| Spring Security | 7.2.1 | 足りる。PBKDF2、CSRF、フィルターの仕組みを、U1 と同じ使い方で使う。新しい機能は使わない |
| Spring Framework（MVC、JdbcClient） | 7.1 系（Spring Boot が決めた版） | 足りる |
| Tomcat（Spring Boot に入っているもの） | Spring Boot 4.2.1 が決めた版 | 足りる。待ち受けの設定は変えない |
| H2 | 2.2.224（固定。TSD-3） | 足りる。表の形を変えない |
| Playwright for Java | 1.66.1 | 足りる。時計（`page.clock()`）と、同じブラウザーの中の 2 つのページを使える |
| axe | 4.14.1 | 足りる |
| Java | 25 | 足りる |

版の上げ下げはしません。

## 判断の記録

### TSD-13: 失敗の数と名前ごとの区切りは、Java の標準だけで作る

- **Context**: 失敗の数をアプリの中に持つことは、機能の設計の Q1 で決めた。量の上限（10,000）と、同じ名前の試みを順に処理する区切りが要る（Q2、Q3）
- **Decision**: Java の標準の入れ物と鍵で作る。鍵は、前後の空白を除いた名前から作った SHA-256 の値（`MessageDigest`）にする
- **Consequences**: ライブラリを足さない。アプリを起動し直すと数は消える（機能の設計の Q1 のとおり）。区切りの作り方は NFR Design で決める
- **安全への影響**: メモリーに、打たれた名前（パスワードを誤って入れたものを含む）を残さない（NFR5.8）。上限に届いたら、止めていない名前のうち古いものを捨て、止めている名前は 15 分たつまで捨てない。すべてが止めている名前なら、新しい名前を `suspended` で断る。5 回の上限を抜ける道を作らない（NFR2.20、Q14）
- **Alternatives Rejected**: キャッシュのライブラリ（Caffeine など。新しいライブラリになる）、保存先の表（表の形が変わり、データのファイルの移し替えが要る。機能の設計の Q1 の B）

### TSD-14: 時刻を進める試験は、今の時計と Playwright の時計で行う

- **Context**: 5 回の誤りで 15 分、30 分の時間切れ、2 分前の知らせを、実際に待たずに確かめる（bolt-plan の Bolt 7）
- **Decision**: 時刻を進める画面の試験は、`EntryTestApp` と同じように、アプリを試験の中で起動し（`@SpringBootTest`）、`JapanClock` のもとの時計を、試験のコードにだけある進められる時計に差し替える。そのアプリの番号に Playwright をつなぎ、ブラウザーは `page.clock()` で同じだけ進める。本番と同じ jar を別のプロセスで起動する画面の試験（`RunningApp`）では、時刻を進めない（Q13）
- **Consequences**: NFR1.23 と NFR1.24 の速さも、この起動の形で測る（U5 の `OrderDeskSpeedPerf` と同じ扱い）。本番の jar には何も足さない
- **安全への影響**: 本番の jar に、時刻を進める設定、アドレス、引数を作らない。アプリが受け付けるアドレスの一覧の検査（U1 の NFR7.5）で、時刻に関わるアドレスがないことを確かめる
- **Alternatives Rejected**: 本番の jar に試験のときだけ有効にする設定で時刻を進める口を作る（設定を誤ると本番で時刻を動かせる）、実際に 15 分と 30 分を待つ（1 回の検査が長くなる）、PC の時刻を変える（ほかのプログラムに影響する）

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | TSD-14 を、試験の中で起動したアプリの時計を差し替える形に決め直した。TSD-13 の安全への影響を直した | 見直しの R-02、R-03（Q13、Q14） |
