# 安全の設計：U7 スタッフの入り口

[安全の要件](../nfr-requirements/security-requirements.md)（security-requirements）の NFR5.5 から NFR5.8、NFR7.29 から NFR7.34、NFR8.13、NFR8.14 をどう満たすかを決めます。

- 手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）の W38 から W45、決まりは [rules.md](../functional-design/rules.md) の BR33.1 から BR37.1 にあります。
- 受け渡しは[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT9 にあります。U7 は CT9 に `checkExpiry` を足します（BR34.8）。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の SD1 から SD8](../../u1-walking-skeleton/nfr-design/security-design.md) から [U5 の SD29 から SD33](../../u5-order-desk/nfr-design/security-design.md) までは、そのまま続きます。番号はその続きです。

## SD34 5 回の誤りで止める（NFR7.29、NFR7.30）

| 段 | 受け持つ部品 | すること |
| :--- | :--- | :--- |
| 1 | `staffaccess.application`（`StaffAccess.login`） | 名前の鍵の値を作り（SD36）、入れ物を片付け（SC17）、止めているかを先に判断する。止めていれば、パスワードを確かめずに `suspended` |
| 2 | 同上 | 区切りの外で、パスワードを確かめる（PBKDF2。U1 のまま） |
| 3 | 同上（名前ごとの区切り。SC16） | 区切りの中で、止めているかを見直し、結果を決め、数を増やすか捨てる。成功なら 24 時間の片付けとログイン中の状態の作成も行う |
| 4 | `staffaccess.domain`（仮に `LoginFailure`、`LoginAttemptRule`） | 止める条件「数が 5 で、now < 最後の失敗の時刻 + 15 分」、0 に戻す条件、最後の失敗の時刻を「今の値と now の遅いほう」にする決まり。時刻は引数で受け、時計を読まない |

- 段 3 で見直すので、段 1 で止めていなかった試みが同時に何回来ても、結果を出すのは数が 5 になるまでです（BR33.1 の例。5 回目より前の時刻を持つ試みも、区切りに入ったときに数が 5 なら `suspended`）
- 止めている間の試みは、数えず、延ばしません（BR33.4）
- 境目は、`JapanClock.now()`（秒まで）で、終わりを含まずに比べます。`isBefore` を使い、`<=` を使いません

## SD35 断る文と S1 の理由（NFR7.31、NFR9.22）

- S1 が示す断る文は、`rejected` の「ログイン名かパスワードが違います」と、`suspended` の「続けて誤ったため、しばらくログインできません」の 2 つだけです。登録のない名前、利用を止めた人、パスワードの誤りは、どれも `rejected` で、同じ文、同じ状態（200）、同じひな型です
- `LoginController` は、理由の値を `"expired".equals(reason)` で比べ、真のときだけ 30 分の文を示します。値そのものをひな型に渡しません
- 残りの時間は示しません

## SD36 名前の鍵の値（NFR5.8、NFR2.20）

- ログインのときと同じ形に整えた名前（今の `StaffRegistration.normalize`。前後の空白を除く）を、HMAC-SHA256（Java の標準の `javax.crypto.Mac`）で 32 バイトの値にします。鍵は、アプリの起動のときに `SecureRandom` で作る 32 バイトの値で、メモリーにだけ置き、どこにも書きません（Q3）
- 起動し直すと鍵が変わりますが、失敗の数も空から始まるので（NFR3.22）、困ることはありません
- 入れ物の鍵は、32 バイトを包む値の型（仮に `LoginNameKey`。`equals` と `hashCode` を持つ）にします。名前の文字は、作ったあとすぐに手放し、入れ物にも記録にも入れません

## SD37 延ばさない確かめのアドレス（NFR7.32、BR34.8）

| 項目 | 決めたこと |
| :--- | :--- |
| アドレス | `GET /staff/session/expiry`。`StaffAddresses` に `SESSION_EXPIRY` として置く |
| 入り口 | `PublicAddresses` に足す、ただ 1 つの例外。足す行に、例外である理由を書く。アプリが受け付けるアドレスの一覧の検査（U1 の NFR7.5）に、このアドレスを例外として足す |
| 受ける部品 | staffui の `SessionController`（仮）。印をクッキーから読み、`StaffAccess.checkExpiry(sessionId, now)` を呼ぶ |
| 答え | JSON で、`{"state":"active","remainingMillis":<整数>}`、`{"state":"ended"}`、`{"state":"notLoggedIn"}` のどれか。状態は 200、`Cache-Control: no-store`。名前、印、画面の内容を入れない（Q4） |
| 変えるもの | `ended` のときに、もう使えない行を消すことだけ。`active` のときに、最後に操作した日時を変えない |
| 受け付けない形 | 確かめの値のない POST などは、入り口のあとの操作の確かめ（`CsrfFilter`）が先に断るので 403。確かめの値を付けた POST は、Spring の決まりどおり 405 |

利用を止めた人の行も、30 分の時間切れの行も、答えはどちらも `ended` で同じです（NFR11.26）。

## SD38 「続けて使う」と残りの時間（NFR3.24、BR34.3、BR34.5）

- 「続けて使う」は `GET /staff/session` です。入り口を通るので延びます。答えは 204 で、本文はありません
- GET で延ばしても、印のクッキーは `SameSite=Strict`（SD39）なので、ほかのサイトのリンクや画像からの要求には印が届かず、ほかのサイトから延ばすことはできません。延びるのは、同じサイトの画面からの要求だけです
- `StaffGateFilter` は、`active` のときに、次の処理に渡す前に `Bouquet-Session-Remaining`（ミリ秒の整数）を付けます。画面をまるごと返すときは、`StaffScreenAdvice` が同じ値をひな型に渡し、共通の `head` に `<meta name="bouquet-session-remaining" content="…">` として入れます（Q5）
- どちらも、名前と印を含みません

## SD39 ログアウトと、クッキーを消す答え（NFR7.33、BR34.9、BR34.10）

- ログアウトは今のまま POST で、操作の確かめの値（CSRF）を Spring Security が確かめます。`app.js` が `fetch` で送るときは、写真の受け取りと同じく `X-XSRF-TOKEN` の見出しで値を送ります（Q10）
- 答えが S1 への移動（`redirected` で、移った先が `/staff/login`）のときだけ、「終わった」を書きます。届かないとき、決まった答えでないときは、フォームをそのまま送り直します
- クッキーを消す見出し（`StaffCookies.end`）は、印のクッキーが届いた要求にだけ付けます。入り口（`expired`、`notLoggedIn`）、延ばさない確かめ（`ended`）、S1 を開いたとき（`GET /staff/login` で `expired` か `notLoggedIn`。RD47）、ログアウトのどれも同じです。印のない要求の答えには付けません
- U1 から変えないもの：クッキーの `HttpOnly`、`SameSite=Strict`、`Path`、操作の確かめのクッキー（`bouquet-csrf`）
- `SameSite=Strict` なので、ほかのサイトから開いた S1 や画面には印が届きません。BR34.10 の「印が届いた要求だけ」と、SD42 の「ほかのサイトから開いた S1 では、ほかのタブは移らない」は、これを前提にしています

## SD40 管理用のコマンド（NFR5.5、NFR5.6、NFR7.34）

- `reset-password` と `disable-staff` は、今の `register-staff` と同じ形にします。パスワードは `Terminal` の見せない入力で 2 回受け取り、違えば何も変えません。引数にパスワードの形の値があれば、受け取らずに終わります（Q11）
- 再設定は、`PasswordHasher`（PBKDF2、600,000 回、人ごとに違う値）で変換した値で、前の値を置き換えます（`UPDATE`）。前の値は残りません
- 再設定と停止のひとまとまりは、コマンドの組み立て（`CommandConfiguration`）に保存のひとまとまりの仕組みを足して効かせます（RD48、Q14）
- 同じ名前の登録は、先に探して `alreadyExists` にし、同時に流れたときは主キーの重なりの誤りを受け止めて `alreadyExists` にします
- 起動中のアプリがデータのファイルを開いているときは、今の起動の確かめのとおり「アプリを止めてから動かしてください」で終わります

## SD41 かかる時間の差（NFR5.7、U1 の NFR5.4）

- 登録のない名前でも、起動のときに作った見せかけの値（`decoyHash`）と照らし合わせます（U1 の SD2 のまま）。利用を止めた人も、パスワードを確かめてから `rejected` にします
- `suspended` は、名前の有無に関わらず、パスワードを確かめずに返すので、組の中で時間がそろいます
- 測り方は、PD31 の名前の選び方で直します。基準（真ん中の値の差が 20% 以内）は変えません

## SD42 「終わった」とほかのタブ（NFR8.14、NFR5.8）

- 「終わった」（`bouquet.session.ended`）は、SD39 のログアウトの答え、延ばさない確かめの `ended` か `notLoggedIn`、`fetch` の答えが S1 に移ったときだけ書きます。ログイン中の画面を開いたときに消します
- 受けたタブは、すぐに移らず、延ばさない確かめを送ります。`active` なら何もしません。偽の書き込み、ほかのサイトから開いた S1、古い S1 での誤ったパスワードでは、受け取る側がまだ `active` なので、ほかのタブは移りません
- ブラウザーの保存場所に書くのは、`bouquet.session.endsAt`（終わる時刻）と、`bouquet.session.ended`（理由、時刻、`crypto.randomUUID()` の乱数）だけです（Q7）。印、名前、個人情報は書きません

## SD43 時間切れのあとに画面を残さない（NFR8.13）

- 延ばさない確かめで `ended` か `notLoggedIn` を受けたら、`leaving` を真にして離れる前の確認を止め、開いている窓を閉じずにそのまま S1 を開きます（`location.assign`）
- 延ばさない確かめは、`AbortController` で 5 秒まで待ちます（ほかの `fetch` の 10 秒とは別の値）。答えがない、500、JSON でないときは、`main` の中身と、開いているすべての `dialog` を消し、決まった文と S1 へのリンクだけを入れます。「終わった」は書きません
- 消すのは DOM の中身で、ブラウザーの戻るで前の画面が出ないよう、スタッフの画面の答えは今のまま `Cache-Control: no-store` です（U1 のまま）

## 認証と認可で足さないもの

ログイン名の長さの上限、2 段の確かめ、パスワードの決まりの強化は、U7 の要件にないので足しません（要件の「U7 で足さないもの」）。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | SD37 の受け付けない形を、CSRF の確かめが先に働く 403 に直した | 見直し（review-01）の指摘 5 |
| 2026-12-24 | SD38 に、GET で延ばしても安全な理由（Strict）を足した | 見直し（review-01）の指摘 1 |
| 2026-12-24 | SD39 のクッキーの属性を `SameSite=Lax` から `SameSite=Strict` に直し、それを前提にする決まりを書いた。S1 を開いたときの片付けを足した | 見直し（review-01）の指摘 1、4（今の `StaffCookies` と U1 の設計は Strict） |
| 2026-12-24 | SD40 に、コマンドの組み立てでひとまとまりを効かせることを足した | 見直し（review-01）の指摘 2 |
