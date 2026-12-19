# 業務の決まり（Rules）- U2 アカウントと役割

U2 で足す決まりです。U1 の決まり（1〜7 の組）は、ここで「改める」と書いたもののほかは、そのまま守ります。番号は、U1 と重ならないように BR8 から始めます。

```yaml
rules:
  - id: BR8.1
    statement: 会員登録の誤りを、欄ごとに理由と直し方で示す
    category: validation
    applies_to: [Customer]
    trigger: S-09 の「登録する」
    logic: 4 つの欄を最後まで調べ、欄ごとに最初に当てはまった誤りを 1 つ返す。条件と文章は「入力の誤りの文章」の表による
    violation: 登録せず INVALID_INPUT。画面の上に「n か所を直してください」（n は誤りのある欄の数）、各欄の下に理由を出し、最初の誤りの欄へキーボードの位置を移す。パスワードのほかの入力は残す
    source: FR3.1, FR3.7, NFR4
  - id: BR8.2
    statement: 登録済みのメールアドレスでは登録させず、ログインを案内する
    category: constraint
    applies_to: [Customer]
    trigger: S-09 の「登録する」
    logic: 比べ方は U1 の決まり 2.2 と同じ（前後の空白を除き、小文字にそろえる）。同時に 2 回届いたときも同じ理由を出す
    violation: INVALID_INPUT（email に DUPLICATE）。「このメールアドレスは、すでに登録されています。」と、S-08 へのリンクを出す。選んだ花束は引き継ぐ
    source: FR3.2
  - id: BR8.3
    statement: 会員登録の画面に、個人情報の利用目的を出す
    category: policy
    applies_to: [画面]
    trigger: S-09 を開く、誤りで S-09 に戻る
    logic: 「登録する」の手前に、いつも見える形で出す。文章は 1 か所に置き、差し替えられるようにする
    violation: なし
    source: FR3.5

  - id: BR9.1
    statement: 続けて 5 回失敗したメールアドレスは、15 分間ログインを受け付けない
    category: authorization
    applies_to: [LoginFailure]
    trigger: S-08、S-10 の「ログインする」
    logic: IF 続けて 5 回目の失敗 THEN その日時の 15 分後までを停止にする。停止の間は、正しい情報でも断り、回数にも入れず、停止も延ばさない。得意先とスタッフは別に数える。同じ組（accountKind と emailKey）に同時に届いたログインは、記録がまだないときも含めて 1 つずつ順番に扱い、数え落とさない。成功と失敗が同時に届いたら、順番に扱った結果をそのまま残す（成功の後の失敗は 1 回目、失敗の後の成功は記録なし）
    violation: LOGIN_STOPPED。5 回目の失敗からすぐに「続けて失敗したため、ログインを止めています。15 分ほどたってから、もう一度お試しください。」を出す
    source: NFR4
  - id: BR9.2
    statement: 登録のないメールアドレスも、登録のあるものと同じに扱う
    category: policy
    applies_to: [LoginFailure]
    trigger: ログインの失敗
    logic: アカウントがあるかどうかに関係なく、同じ回数で止め、同じ文章を出す。応答にかかる時間でも区別できないようにする。IF メールアドレスが 254 文字、またはパスワードが 128 文字より長い THEN 登録できない値なので、照合も記録もせずに CREDENTIALS_MISMATCH で断る
    violation: なし
    source: FR3.4, NFR4, Q1
  - id: BR9.3
    statement: 失敗の回数は、成功、停止の終わり、24 時間の経過で 0 に戻る
    category: policy
    applies_to: [LoginFailure]
    trigger: ログインの成功、会員登録の成功、次の失敗
    logic: IF 成功した THEN そのアドレスの記録を消す。IF 停止の期限が過ぎた、または最後の失敗から 24 時間以上たった THEN 次の失敗を 1 回目と数える
    violation: なし
    source: NFR4, Q2
  - id: BR9.4
    statement: 停止されたスタッフのログインは、ほかの失敗と同じに扱う
    category: authorization
    applies_to: [StaffMember, LoginFailure]
    trigger: S-10 の「ログインする」
    logic: IF active が「いいえ」 THEN 正しいパスワードでも失敗とし、回数にも入れる
    violation: CREDENTIALS_MISMATCH。「メールアドレスまたはパスワードが違います。」
    source: FR10.4, Q4
  - id: BR9.5
    statement: ログインの失敗の理由は、同じ文章で出す
    category: policy
    applies_to: [画面]
    trigger: ログインの失敗
    logic: メールアドレスの誤り、パスワードの誤り、停止されたスタッフを区別しない。IF どちらかの欄が空 THEN 照合せず、回数にも入れず、空の欄の下に「（項目名）を入力してください。」を出す
    violation: 「メールアドレスまたはパスワードが違います。」と出し、メールアドレスを残してパスワードを空に戻す
    source: FR3.4
  - id: BR9.6
    statement: 失敗の記録は、断った後も残す
    category: constraint
    applies_to: [LoginFailure]
    trigger: ログインの失敗
    logic: 断ったときは何も保存しない、という決まり（契約 C0）の例外とする。残すのは失敗の記録だけ。IF 記録の保存に失敗した THEN ログインを通さず、故障として扱う
    violation: failed。U1 の決まり 1.5 と同じ
    source: NFR4, Q1

  - id: BR10.1
    statement: 最後の操作から 2 時間たったログインは使えない
    category: authorization
    applies_to: [LoginSession]
    trigger: ログインが要る、すべての入口
    logic: IF 今が lastActivityAt の 2 時間後か、それより後 THEN 断る。切れたログインを、延ばして使えるようにはしない
    violation: SESSION_EXPIRED。何も読み書きしない。行き先は BR10.6
    source: FR3.6
  - id: BR10.2
    statement: 利用者が画面を開く、送るという操作のたびに、期限を 2 時間後へ延ばす
    category: policy
    applies_to: [LoginSession]
    trigger: ログインしている人の操作
    logic: 業務の部品の入口を呼ぶ操作は、操作者の確認（C1）が延ばす。呼ばない画面（S-01、S-04b など）は、開くときにサーバー側の画面の枠が「画面を開いたことを伝える」（C2）を呼んで延ばす。ボタンで使う「期限を延ばす」とは別の入口にする。画面が自分で行う期限の確認（期限を読む）と、文字を入れるだけでは延ばさない。入力の誤りや役割などの理由で断ったときも、本人の操作なので延ばす（断ったときは保存しないという契約 C0 の、2 つ目の例外）。前に延ばしてから 1 秒未満の操作では、日時を書き直さなくてよい。切れたログインと停止されたスタッフのログインは、どの入口でも延ばさない
    violation: なし
    source: FR3.6
  - id: BR10.3
    statement: 切れる 5 分前に知らせ、1 つの操作で延ばせるようにする
    category: policy
    applies_to: [画面]
    trigger: 期限の 5 分前
    logic: 「あと 5 分でログインが切れます。切れると、保存していない内容は消えます。」と「ログインを延ばす」を出す。出す前に期限を読み直し、IF ほかの画面で延びていた THEN 出さずに待ち直す
    violation: なし
    source: FR3.8
  - id: BR10.4
    statement: 延ばしても、入れかけの内容を残す
    category: policy
    applies_to: [画面, LoginSession]
    trigger: 「ログインを延ばす」
    logic: 画面を開き直さずに期限を 2 時間後へ延ばし、知らせを消して「ログインを延ばしました。」と伝える。キーボードの位置は、知らせが出る前の場所に戻す
    violation: 切れていたら BR10.5。故障や通信の失敗では、知らせを残して「延ばせませんでした。もう一度お試しください。」を出す
    source: FR3.8
  - id: BR10.5
    statement: 期限が来た画面は、操作を待たずにログインの画面へ移る
    category: policy
    applies_to: [画面]
    trigger: 期限の時刻、パソコンやスマートフォンが休みから戻ったとき、ブラウザーの「戻る」で画面が出たとき
    logic: 期限を読み直し、IF 切れている、ログアウトしている、または読み直せない THEN ログインの画面へ移る。IF まだ使える THEN 待ち直す
    violation: なし
    source: FR3.8, NFR6, Q3
  - id: BR10.6
    statement: ログインの後は、開こうとしていた画面に戻す。戻り先は、このシステムの決まった画面だけにする
    category: policy
    applies_to: [画面]
    trigger: NOT_LOGGED_IN、SESSION_EXPIRED、STAFF_ONLY、CUSTOMER_ONLY で、ログインの画面へ進むとき
    logic: 戻り先は「戻り先」の表のものだけを受け付ける。送信の途中だったときは、その入力の画面を空で開く。IF 表にない値、またはログインの種類が表と合わない値 THEN 捨てて、ログインの直後の決まった画面（得意先は S-01、スタッフは BR12.3）を開く。戻った先で、役割と本人かどうかをもう一度確かめる。SESSION_EXPIRED のときだけ「時間がたったため、もう一度ログインしてください。」を出す
    violation: なし
    source: FR3.3, FR3.8, NFR5, NFR6
  - id: BR10.7
    statement: 古い記録を消す
    category: policy
    applies_to: [LoginSession, LoginFailure]
    trigger: ログイン、会員登録
    logic: 期限から 24 時間以上たったログインの状態と、最後の失敗から 24 時間以上たった失敗の記録を、古い順に、1 回に決まった件数まで消す。残りは次の回に消す。IF 消すことに失敗した THEN ログに残し、ログインや会員登録は続ける
    violation: なし
    source: NFR6, Q2

  - id: BR11.1
    statement: ログインしている人は、どの画面からもログアウトできる
    category: policy
    applies_to: [LoginSession]
    trigger: 「ログアウト」
    logic: そのブラウザーのログインの状態を消す。ほかの機器のログインは残す。得意先は S-01、スタッフは S-10 を開き「ログアウトしました。」と出す。IF すでに切れている、または消えている THEN 同じ結果にする
    violation: 故障なら failed。「ログアウトできませんでした。もう一度お試しください。」と出し、ログインしたままにする
    source: FR3.6
  - id: BR11.2
    statement: ログアウトと期限の延長は、本人が画面のボタンで行ったときだけ受け付ける
    category: authorization
    applies_to: [LoginSession]
    trigger: 「ログアウト」「ログインを延ばす」
    logic: ここでいう延長は、ボタンで使う「期限を延ばす」（C2）だけを指す。画面を開いたときの延長（BR10.2）は含まない。リンクを開くだけでは動かない。よそのサイトから送られたものは断る
    violation: 何も変えない
    source: NFR5

  - id: BR12.1
    statement: メニューには、その人の役割で使える、作り終えた画面だけを出す
    category: policy
    applies_to: [画面]
    trigger: スタッフ向けの画面の表示
    logic: 各行に書いた役割を 1 つでも持っていれば出す。複数の役割を持つ人には、合わせたものを order の順に出す。役割は、画面を開くたびに最新のものを使う
    violation: なし
    source: FR10.1, FR10.2
  - id: BR12.2
    statement: 役割で使えない画面を開いた人には、S-13 を出す
    category: authorization
    applies_to: [画面]
    trigger: ROLE_MISSING
    logic: 開いたアドレスのまま「この画面は使えません」、使える役割がないこと、相談先、使える最初の画面へ戻るボタンを出す。元の画面の内容は出さない。IF 使える画面が 1 つもない THEN 戻るボタンを出さない
    violation: なし
    source: FR10.2
  - id: BR12.3
    statement: スタッフのログインの直後は、戻り先がなければ、使える最初の画面を開く
    category: policy
    applies_to: [画面]
    trigger: S-10 でのログインの成功、S-13 の戻るボタン
    logic: 「最初の画面」の順に見て、役割が合う最初の画面を開く
    violation: 1 つもなければ S-13
    source: FR10.2
  - id: BR12.4
    statement: 得意先とログインしていない人は、スタッフ向けの画面を開けない
    category: authorization
    applies_to: [画面]
    trigger: S-10 のほかの、スタッフ向けのアドレス
    logic: IF スタッフのログインでない THEN 内容を出さずに S-10 を開く。得意先のログインは、そのまま残す
    violation: S-10
    source: FR10.3, NFR5
  - id: BR12.5
    statement: 停止されたスタッフは、次の操作から使えない
    category: authorization
    applies_to: [StaffMember, LoginSession]
    trigger: スタッフの操作
    logic: 操作者の確認のたびに active を読む。IF 「いいえ」 THEN 断る
    violation: NOT_LOGGED_IN。S-10 を開く
    source: FR10.4, NFR5
```

## 入力の誤りの文章（S-09）

上から順に調べます。

| 欄 | 条件 | 理由 | 文章 |
| :--- | :--- | :--- | :--- |
| 4 つの欄 | 空 | EMPTY | （項目名）を入力してください。 |
| 4 つの欄 | 長すぎる（上限は U1 の値。パスワードは 128 文字） | TOO_LONG | （上限）文字以内で入力してください。 |
| お名前、電話番号 | 保存できない文字がある | FORMAT | 使えない文字が入っています。入力し直してください。 |
| メールアドレス | 形が違う、保存できない文字がある | FORMAT | メールアドレスの形で入力してください。例：name@example.com |
| メールアドレス | 登録済み | DUPLICATE | このメールアドレスは、すでに登録されています。 |
| パスワード | 12 文字より短い | TOO_SHORT | パスワードは 12 文字以上で入力してください。 |

「長すぎる」と「保存できない文字がある」の文章は補足です。

## 戻り先（BR10.6）

| 開いていた、または開こうとした画面 | 使えるログイン | ログインの後に開く画面 |
| :--- | :--- | :--- |
| S-01 | 得意先（S-08、S-09） | S-01 |
| S-02a、S-02b | 得意先（S-08、S-09） | 選んだ花束の S-02a。入力は空。ない花束の ID なら「ページが見つかりません」。販売停止の花束なら、U1 の S-02a と同じ表示 |
| S-02c | 得意先（S-08、S-09） | 同じ注文番号の S-02c。ほかの人の注文なら「ページが見つかりません」 |
| S-03、S-04、S-04b、S-05b | スタッフ（S-10） | 同じ画面。入力は空。役割が合わなければ S-13 |
| S-08、S-09、S-10、S-13、上にないもの | なし | 戻り先なし |

後のユニットは、自分の画面の行をこの表の形で足します。業務の部品の入口を呼ばない画面を足すときも、共通の枠を使えば、開いたときに期限が延びます。戻り先に、氏名などの個人情報は入れません。

## 最初の画面（BR12.3）

`mockups.md` の順（受注、在庫推移、花束）を正とします。在庫推移は U6 が作るので、U2 では、その場所に単品の一覧を置きます。

| 役割 | U2 で最初に開く画面 |
| :--- | :--- |
| 受注スタッフを含む | S-03 受注一覧 |
| 仕入スタッフを含み、受注スタッフを含まない | S-04 単品の一覧。U6 から在庫推移 |
| フローリストだけ | S-05b 花束の登録。U3 から花束の一覧 |

## 許可の表（U2 の入口）

| 部品 | 操作 | 使える人 | 契約 |
| :--- | :--- | :--- | :--- |
| Accounts | ログアウトする | 誰でも（消すのは、そのブラウザーのログインだけ） | ユニットの中 |
| Accounts | 期限を読む | ログインしている本人 | C2 |
| Accounts | 期限を延ばす | ログインしている本人 | C2 |
| Accounts | 画面を開いたことを伝える | ログインしている本人 | C2 |

C2 の 3 つの入口は、ログインの状態がない人と停止されたスタッフには NOT_LOGGED_IN、切れたログインには SESSION_EXPIRED を返します。

`components.md` の許可の表では、ログアウトは「ログインしている本人」です。切れた後に選んでも同じ結果にするため（BR11.1）、入口では断りません。他人のログインを消せないことは変わりません。

## U1 の決まりから改めるもの

| U1 の決まり | 改めること |
| :--- | :--- |
| 1.1 の violation（「入力を確かめてください。」とだけ出す） | 会員登録は BR8.1。単品と花束は U3、注文は U4 まで U1 のまま |
| 2.2 の violation（登録済みと示さない） | BR8.2 |
| 2.4（合えばログインさせる） | 先に停止を確かめる（BR9.1） |
| 4.1（戻り先は花束の ID だけ） | 戻り先を「戻り先」の表に広げる（BR10.6） |
| 5.1、5.2（断る理由と行き先） | SESSION_EXPIRED と S-13 を足す（BR10.6、BR12.2） |
| 6.1（役割で出し分けない） | BR12.1 |
| 6.2（最初の画面） | 戻り先があれば、そちらを先にする（BR12.3） |

## 決まりのまとめ

| 組 | 内容 | ID |
| :--- | :--- | :--- |
| BR8 | 会員登録の検査、登録済みの案内、利用目的 | BR8.1〜BR8.3 |
| BR9 | 失敗での停止 | BR9.1〜BR9.6 |
| BR10 | 期限、知らせ、戻り先、古い記録 | BR10.1〜BR10.7 |
| BR11 | ログアウト | BR11.1〜BR11.2 |
| BR12 | 役割に応じた画面 | BR12.1〜BR12.5 |

## 知っておくこと

- **会員登録の画面では、メールアドレスが登録済みかどうかが分かります。** 受入条件 AC2.2.2 が、理由を示すことを求めているためです。ログインの画面で隠しても（BR9.2）、得意先については、会員登録の画面から確かめられます。スタッフのアドレスは、どの画面からも分かりません。
- **他人のアドレスで 5 回失敗すると、その人のログインを 15 分間止められます。** アドレスごとに止める決まり（NFR4）に付いてくる弱点です。すでにログインしている人は、そのまま使えます。スタッフも同じで、繰り返されると止まり続けます。急ぐときは、U7 の手順書の道具で停止を解きます。それまでは 15 分待ちます（性能・安全の条件の Q3）。
- **でたらめなアドレスを次々に入れると、失敗の記録が増えます。** 記録は小さく、24 時間で消えます。接続元ごとの回数の制限は、本番の環境を決めるときに決めます（同じく Q2）。
- **まれに、正しいパスワードでも「止めています」になることがあります。** 4 回続けて失敗した後に、正しいログインが同時に 2 つ届くと、後のほうが断られます。また、5 回目に正しく入力しても、その保存に失敗すると 15 分止まります。先に失敗と数えてから確かめる仕組みに付いてくる弱点です。同時に届いた失敗を数え落とさないこと（NFR4.8）を優先して、受け入れます。

## Sources

- `inception/requirements-analysis/requirements.md`（FR3、FR10、NFR4〜NFR6）、`inception/user-stories/stories.md`
- `inception/contract-design/contract-summary.md`（C0〜C2）、`inception/domain-design/components.md`
- `inception/units-generation/unit-of-work-story-map.md`
- `inception/refined-mockups/interaction-spec.md`、`inception/refined-mockups/mockups.md`
- `construction/u1-walking-skeleton/functional-design/rules.md`、`functional-design-questions.md`（Q1〜Q4）
