# 業務の決まり：U7 スタッフの入り口

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U7 で守る決まりです。もとにしたのは次の文書です。

- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR5.1 から FR5.7、NFR5、NFR6、NFR9
- [ストーリー](../../../inception/user-stories/stories.md)（stories）の US5.1、US5.2 と、レビューの R-06
- [部品の一覧](../../../inception/domain-design/components.md)（components）の StaffAccess と StaffUI
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT9
- [画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）の S1、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）の「共通の動き」、[使いやすさの確認の表](../../../inception/refined-mockups/accessibility-checklist.md)の「設計で気を付けたこと」
- [質問の回答](functional-design-questions.md)

データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

U1 の BR8.1 から BR8.7 と BR9.1 から BR9.4 は、そのまま続きます。番号は U5 の BR32 の続きです。`source` の Q1 から Q15 は質問の回答です。

## Rules

```yaml
rules:
  - id: BR33.1
    statement: ログインは、止めているかの判断、パスワードの確かめ、止めているかの見直し、結果の数え方の順に行う
    category: authorization
    applies: StaffAccess の login
    trigger: S1 でログインを送ったとき
    logic: >
      (1) ログイン名の前後の空白を除く。IF 空 THEN 数えずに rejected。
      (2) IF その名前を止めている（BR33.3） THEN パスワードを確かめずに suspended。
      (3) パスワードを確かめる。登録のない名前でも同じ計算をする（U1 のまま）。
      (4) 確かめが終わったら、名前ごとの区切りに入る。同じ名前の区切りは同時に 1 つだけ動き、ほかの名前の区切りは待たない。
      区切りの中で、(4a) 止めているかを見直し、(4b) 結果を決め、(4c) 数を増やすか捨てる、までを続けて行い、そのあとで区切りを出る（Q16）。
      (4a) IF 止めている（BR33.3。数が 5 で、now が最後の失敗の時刻 + 15 分より前） THEN パスワードが合っても suspended で、数えない。
      (5) IF 合い、スタッフが登録済みで active THEN 失敗の数を捨て（BR33.5）、ログイン中の状態を作り、loggedIn。受注一覧（S2）に移る。
      (6) ELSE 1 回数え（BR33.2）、rejected。5 回目なら止め始める（BR33.3）。
      こうして、同時に何回送られても、15 分の間に結果を出す試みは 5 回までになる（Q4、Q16）。
      例：4 回誤ったあと、同じ名前で 3 つの試みを同時に送った。受け取った時刻は、誤り A が 10:00:00.100、正しいパスワードの B が 10:00:00.050、誤り C が 10:00:00.200。
      A の区切りが先に終わり、5 回目（最後の失敗の時刻 10:00:00.100）になる。後から区切りに入った B は、now が 5 回目より前でも、数が 5 で 10:15:00.100 より前なので suspended。C も suspended で、数えない
    violation: rejected か suspended を返す。画面の文は BR33.6
    source: [FR5.2, FR5.4, FR5.7, AC5.1.1, CT9, Q4, Q16]

  - id: BR33.2
    statement: 断ったログインの試みを、ログイン名ごとに 1 回と数える
    category: policy
    applies: LoginFailure
    trigger: login が rejected を返すとき
    logic: >
      数える鍵は、前後の空白を除いたログイン名（大文字と小文字は区別する。U1 の BR8.4 と同じ見方）。
      登録のない名前、利用を止めた人（パスワードが合っても）、パスワードの誤りを、どれも同じに 1 回と数える。
      空の名前は数えない。止めている間の試み（suspended）は数えない（BR33.4）。
      数は 5 より増やさない（Q2）。
      数えるときの最後の失敗の時刻は、今の値と now のうち遅いほうにする。後から区切りに入った古い now で、時刻を戻さない（Q16）
    violation: なし
    source: [FR5.7, R-06, AC5.1.4, AC5.1.8, Q2, Q5]

  - id: BR33.3
    statement: 同じログイン名で 5 回続けて断ると、5 回目の時刻から 15 分間ログインさせない
    category: authorization
    applies: LoginFailure の suspendedUntil
    trigger: login のたび
    logic: >
      5 回目の失敗の時刻（最後の失敗の時刻）を T とする。数が 5 で、now が T + 15 分より前なら、止めている。
      下の境目は置かない。同時に送られ、T より前の now を持つ試みも止める（Q16）。
      T + 15 分ちょうどからは止めない（終わりを含まない。Q3）。
      時刻は受け取る側の時計（日本時間）で、秒より細かい値まで比べる（U1 の BR9.3）。
      例：5 回目が 10:00:00 なら、10:14:59.999 までは止め、10:15:00 からログインできる（AC5.1.4）
    violation: suspended
    source: [FR5.7, R-06, R-10, AC5.1.4, CT9 の未決の点, Q3, Q16]

  - id: BR33.4
    statement: 止めている間の試みは、どの名前でも同じに断り、数えず、止める時間を延ばさない
    category: authorization
    applies: StaffAccess の login
    trigger: 止めている名前で login したとき
    logic: >
      登録の有無、利用を止めたか、パスワードが合うかに関わらず suspended を返す。
      lastFailedAt も consecutiveFailures も変えない。
      例：5 回目が 10:00 で、10:14 に正しいパスワードを送っても suspended。10:15 からはログインできる（AC5.1.4）。
      登録のない名前で 5 回断ったあとの 6 回目も、登録済みの名前と同じ suspended と同じ文になる（AC5.1.8）
    violation: suspended
    source: [FR5.7, R-06, AC5.1.4, AC5.1.8, CT9 の rules, Q2, Q5]

  - id: BR33.5
    statement: ログインに成功するか、最後に数えた失敗から 15 分たつと、失敗の数を 0 に戻す
    category: policy
    applies: LoginFailure
    trigger: login が loggedIn を返すとき、login のたびに古さを見るとき
    logic: >
      IF loggedIn THEN その名前の失敗の数を捨てる。
      IF now が lastFailedAt + 15 分以上 THEN その名前の失敗の数は、なかったものとして扱い、捨ててよい。
      5 回に届いていても同じなので、止める状態もここで終わる（BR33.3 と同じ境目）。
      例：4 回続けて誤ったあと、正しいパスワードでログインし、ログアウトした。もう一度 1 回誤ると、1 回目と数える。すぐに正しいパスワードを入れればログインできる（AC5.1.7）。
      失敗の数はアプリの中にだけ持ち、アプリを起動し直すと、すべて 0 に戻る（Q1）
    violation: なし
    source: [FR5.7, R-06, AC5.1.7, Q1, Q2]

  - id: BR33.6
    statement: ログインを断る文は 2 つだけにし、名前の有無、利用を止めたか、残りの時間を示さない
    category: constraint
    applies: S1
    trigger: login が rejected か suspended を返したとき
    logic: >
      rejected：「ログイン名かパスワードが違います」（U1 の BR8.2 のまま）。
      suspended：「続けて誤ったため、しばらくログインできません。15 分たってからお試しください」。
      どちらも、登録のない名前、利用を止めた人、パスワードの誤りで同じ文、同じ HTTP の状態、同じ画面にする。
      残りの時間（あと何分か）は示さない（Q5）。
      入れたログイン名は欄に残し、パスワードは残さない（U1 のまま）
    violation: なし
    source: [FR5.4, FR5.7, AC5.1.3, AC5.1.8, mockups の S1, Q5]

  - id: BR34.1
    statement: 最後に操作してから 30 分たったログイン中の状態は、もう使えない
    category: authorization
    applies: StaffSession、StaffAccess の checkSession
    trigger: checkSession のたび
    logic: >
      expiresAt は lastOperatedAt + 30 分。
      IF now が expiresAt 以上 THEN その状態の行を消し、expired を返す。lastOperatedAt は進めない。
      IF now が expiresAt より前 THEN active（BR34.3）。
      境目は「終わりを含まない」形（Q3）。
      例：最後の操作が 10:00:00 なら、10:29:59.999 は active、10:30:00 は expired。
      30 分を過ぎた行を消すのは、その行の印を持つ要求が expired を受けたときと、24 時間の片付け（BR34.7）だけにする。
      ほかの人のログインや、ほかの印の要求では、30 分から 24 時間の間の行を消さない。こうして、本人の次の要求は必ず expired を受ける（Q17）
    violation: expired
    source: [FR5.5, AC5.1.5, CT9, Q3, Q14, Q17]
  - id: BR34.2
    statement: expired を受けたら、内容を返さず、何も変えず、行、クッキー、預かった写真を片付けて、理由を付けて S1 に移す
    category: authorization
    applies: スタッフ用の入り口（gateway。S1 を除くすべての画面と操作）
    trigger: checkSession が expired を返したとき
    logic: >
      片付けるものと受け持つ部品（Q22）：
      行は StaffAccess が checkSession の中で消す（BR34.1）。
      ログイン中の印のクッキーは入り口が消す。消すのは、印のクッキーが届いた要求だけにする（BR34.10）。
      預かった写真は staffui が捨てる。staffui は、ログイン中の状態が終わったことを受け取る公開の入り口を 1 つ置き、入り口がその印で呼ぶ（U3 の BR20.5）。
      そのうえで、S1 に理由の値 expired を付けて移す。GET も POST も同じにし、POST の操作は何も変えない（U1 の BR8.1）。
      S1 は、理由の値がちょうど expired のときだけ「30 分操作がなかったため、ログアウトしました。もう一度ログインしてください」を示す。ほかの値は無視する。
      アドレスに入るのは決まった 1 語だけで、ログイン名も個人情報も入らない（Q7）。
      notLoggedIn のときは、理由を付けずに S1 に移す（U1 のまま）。印が届いていて、利用を止めた人の行を消したとき（BR35.1）は、クッキーと預かった写真も同じに片付ける。
      一部の入れ替え、画面の入れ替え、写真の受け取りの答えで移ったときは、全画面用の動きのファイルが、離れる前の確認を出さずに移った先を開く（BR34.4）
    violation: 内容を返さず、S1 に移す
    source: [FR5.1, FR5.5, AC5.1.2, AC5.1.5, mockups の S1, U3 の BR20.5, Q7, Q22]
  - id: BR34.3
    statement: active のときは、最後に操作した日時を進め、進めたあとの expiresAt を返す
    category: policy
    applies: StaffAccess の checkSession、CT9 の Session
    trigger: checkSession が active を返すとき
    logic: >
      lastOperatedAt を now にし（U1 の BR8.7）、expiresAt = now + 30 分を Session に入れて返す（CT9 の since U7）。
      開くだけの操作（GET）でも延びる。一部の入れ替え（U5 の S2、U6 の S3）の GET も延びる。
      2 分前の知らせのために checkSession を呼ばない（CT9 の rules）
    violation: なし
    source: [FR5.5, CT9 の rules]

  - id: BR34.4
    statement: 終わる 2 分前に知らせの窓を開き、「続けて使う」で延ばせるようにする
    category: policy
    applies: S1 を除くスタッフ用のすべての画面（S2 から S6。後で S7）
    trigger: 画面の時計が、終わる時刻の 2 分前に着いたとき
    logic: >
      窓は role="alertdialog"。見出し「まもなくログアウトします」。文「操作がないため、あと 2 分でログアウトします。続けて使うときは「続けて使う」を押してください」。
      ボタンは「続けて使う」と「ログアウトする」。開いたら「続けて使う」に操作の場所を置く。Tab は窓の中だけを回る。Esc は「続けて使う」と同じ。窓の外を押しても閉じない。
      ほかの窓（消す確かめ、入荷した、保存していない入力など）が開いていても、知らせの窓は showModal で開く。最後に開いた窓がいちばん前に出るので、知らせの窓が前に出て、Tab も知らせの窓の中だけを回る。ほかの窓は開いたまま残す（Q20）。
      「続けて使う」：ログイン中かの確かめだけをするアドレスに GET を送る。active なら、答えの残りの時間で数え直し（BR34.5）、窓を閉じ、窓を開く前に操作の場所があった要素（ほかの窓の中の要素でもよい）に戻す。
      active でなければ、移った先（S1）を開く。答えが届かないか待ちきれなければ、窓の中に「続けて使えませんでした。もう一度お試しください」を示し、窓は開いたままにする。
      「ログアウトする」：今のログアウトの操作（POST）を送る。JavaScript が動くので、fetch で送り、答えを受けてから「終わった」を書いて S1 を開く（BR34.9）。
      IF 窓を開いたまま終わる時刻に着いた THEN 延ばさない確かめを送り、ended か notLoggedIn なら /staff/login?reason=expired を開く（BR34.8）。得意先の連絡先を、だれもいない画面に残さない（Q8、Q23）。
      時間切れで移るとき、「ログアウトする」、ほかのタブから終わったことを受けたとき（BR34.9）、入り口の答えで S1 に移るときは、離れる前の確認（保存していない入力の窓と、ブラウザーの離れる前の確認）を出さずに移る。保存していない入力は残らない（interaction-spec のまま。Q20）
    violation: なし
    source: [FR5.5, NFR9, interaction-spec の「28 分操作がない」, accessibility-checklist の 2.2.1, 画面の設計の見直しの R-05, Q8, Q19, Q20, Q23]
  - id: BR34.5
    statement: 画面の時計は、入り口を通ったすべての答えの残りの時間で数え直し、同じブラウザーのタブどうしで、いちばん遅い終わる時刻を分け合う
    category: policy
    applies: 全画面用の動きのファイル、スタッフ用の入り口
    trigger: スタッフ用の画面を開いたとき、fetch で答えを受け取ったとき、ほかのタブが値を書き換えたとき
    logic: >
      入り口が active で通したすべての答えに、残りの時間（ミリ秒。expiresAt − 答えを作った時刻）を、答えの頭（HTTP のヘッダー）として入れる。
      画面をまるごと開いた答えには、同じ残りの時間を head の中の見えない値（meta）にも入れる（Q18）。
      数え直すきっかけは、画面を開いたとき（meta）と、fetch で受け取ったすべての答え（一部の入れ替え、画面の入れ替え、写真の受け取り、「続けて使う」）のヘッダー。移った先までたどった答えは、たどった先のヘッダーを読む。
      画面は、答えが届いたときのブラウザーの時刻に残りの時間を足して、終わる時刻を求める。受け取る側とブラウザーの時刻のずれを持ち込まない。
      求めた終わる時刻を、ブラウザーの保存場所に書き、ほかのタブは書き換えの知らせで受け取る。どのタブも、いちばん遅い終わる時刻で、窓と移動を決める。知らせの窓が開いていて、終わる時刻が 2 分より先に延びたら、窓を閉じる。
      保存場所に書くのは終わる時刻と、終わったこと（BR34.9）だけで、ログイン中の印、名前、個人情報は書かない（Q9、Q10、Q18）
    violation: なし
    source: [FR5.5, CT9 の rules, Q9, Q10, Q18]
  - id: BR34.6
    statement: JavaScript が動かないときは、知らせの窓を出さず、30 分の決まりは受け取る側だけで守る
    category: policy
    applies: スタッフ用のすべての画面
    trigger: JavaScript が動かないブラウザーで使うとき
    logic: >
      窓は出ない。30 分の決まり（BR34.1）と、次の操作で S1 に理由を示すこと（BR34.2）は、そのまま働く。
      画面を自動で開き直す仕組みは使わない（入力が消えるため）。
      使いやすさの確認の表の「設計で気を付けたこと」に、知らせは JavaScript が動くときにだけ出ることを書き足す（Q11）
    violation: なし
    source: [NFR9, NFR10, Q11]

  - id: BR34.7
    statement: 使われなくなったログイン中の状態の行を、ログインのたびに、24 時間操作がないものだけ片付ける
    category: policy
    applies: StaffSession
    trigger: login が loggedIn を返すとき
    logic: >
      だれかがログインするたびに、now が lastOperatedAt + 24 時間以上の行をすべて消す。
      30 分から 24 時間の間の行は、本人の次の要求で expired になるまで残す（BR34.1。Q17）。
      expired を返すときにも、その行を消す（BR34.1）。起動のときに全員の行を消す決まり（U1 の SD3）は変えない。
      消した状態のクッキーが来ても、行がないので notLoggedIn になる（Q14）
    violation: なし
    source: [FR5.5, NFR5, Q14, Q17]
  - id: BR34.8
    statement: 終わる時刻に着いたら、延ばさない確かめで受け取る側に確かめ、30 分が過ぎていたときだけ S1 に移して 30 分の文を示す
    category: authorization
    applies: StaffAccess の checkExpiry、延ばさない確かめのアドレス、S1（GET /staff/login）
    trigger: 画面の時計が終わる時刻に着いたとき、ほかのタブから「終わった」を受けたとき（BR34.9）、GET /staff/login を開いたとき
    logic: >
      StaffAccess の checkExpiry(sessionId, now)（CT9 に足す操作。since U7）：
      行がなければ notLoggedIn。スタッフが見つからないか利用を止めているか、now が expiresAt 以上なら、その行を消して ended。
      そうでなければ active で、最後に操作した日時は進めず、今の expiresAt を返す（Q23）。
      延ばさない確かめのアドレスは、入り口（gateway）を通さず、S1 と同じに staffui が受ける。checkSession は呼ばない。
      ended のときは、印が届いていればクッキーを消し（BR34.10）、預かった写真を捨てる。答えには、ended か notLoggedIn か、active と残りの時間だけを入れる。
      消すのは、もう使えない行だけで、使える状態は変えない。U1 の「開くだけの操作（GET）では何も変えない」の例外はない。
      画面は、終わる時刻に着いたら、ページを移らずに fetch でこのアドレスに GET を送る。
      IF active THEN 答えの残りの時間で数え直すだけにする（延ばさない。知らせの窓は開いたまま）。
      IF ended か notLoggedIn THEN 「終わった」を書き（BR34.9）、離れる前の確認を出さずに /staff/login?reason=expired を開く。
      画面の時計は、答えが届いた時刻に残りの時間を足すので、受け取る側より早く終わらない。本当に放置した状態は、受け取る側でも 30 分が過ぎている。
      ブラウザーの保存場所が使えずタブごとに数えるときも、使っていないタブの時計が、ほかのタブで使っている状態を終わらせない。
      S1（GET /staff/login）は、理由の値に関わらず checkSession を呼ぶ（U1 のまま）。active なら受注一覧（S2）に移る。履歴の「戻る」、お気に入り、読み直しで来ても、ログインし直した状態は終わらない。
      expired なら、クッキーと預かった写真を片付け（行は BR34.1 で消える。Q17）、30 分の文を示す。
      notLoggedIn なら、理由の値がちょうど expired のときだけ 30 分の文を、そうでなければ理由なしの S1 を示す。
      S1 を示したことは、「終わった」の根拠にしない（BR34.9）
    violation: なし
    source: [FR5.5, AC5.1.5, CT9, Q17, Q23]
  - id: BR34.9
    statement: 受け取る側が状態を終わらせたと確かめたときだけ「終わった」を書き、受けたタブは受け取る側に確かめてから S1 に移る
    category: authorization
    applies: 全画面用の動きのファイル
    trigger: 「終わった」を書く根拠ができたとき、ほかのタブが「終わった」を書いたとき、ログイン中の画面を開いたとき
    logic: >
      書く根拠は、次の 3 つだけにする（Q24）。S1 が示されたことは根拠にしない。
      (1) ログアウト：JavaScript が動くときは、「ログアウトする」の送りを fetch で行い、受け取る側の答え（S1 への移動）を受けてから書き、S1 を開く。JavaScript が動かないときは書かない。
      (2) 延ばさない確かめ（BR34.8）が ended か notLoggedIn を返したとき。
      (3) fetch で送った要求の答えが、入り口の expired か notLoggedIn で S1 に移ったとき（同じサイトからの fetch なので、印はいつも届く）。
      値は、「終わった」、理由（expired かなし）、書いたときのブラウザーの時刻、書くたびに作る乱数の 4 つ。書くたびに値が変わるので、2 回目のログアウトや時間切れも、ほかのタブに伝わる。ログイン中の印、名前、個人情報は入れない（Q25）。
      ログイン中の画面（S1 を除くスタッフ用の画面）を開いたときと、active の答えで終わる時刻を書くときに、「終わった」を消す（Q25）。
      ほかのタブは、書き換えの知らせが届いたら、すぐには移らず、延ばさない確かめ（BR34.8）を送る。
      IF active THEN 何もしない。IF ended か notLoggedIn THEN 離れる前の確認を出さずに、受けた理由に合わせて /staff/login か /staff/login?reason=expired を開く。
      受けたタブは、状態を終わらせるアドレスを開かない。
      こうして、ほかのサイトのリンクから開いた S1、前に開いたままの S1 での誤ったパスワード、偽の書き込みでは、ログイン中のタブは移らない。
      保存場所が使えないブラウザーでは伝わらず、ほかのタブは次の要求か、自分の終わる時刻の確かめで S1 に移る
    violation: なし
    source: [FR5.3, FR5.5, AC5.1.5, AC5.1.6, Q21, Q24, Q25]
  - id: BR34.10
    statement: ログイン中の印のクッキーを消す答えは、印が届いた要求にだけ返す
    category: constraint
    applies: スタッフ用の入り口、S1、ログアウト
    trigger: クッキーを消す答えを返そうとするとき
    logic: >
      印のクッキーが届いていない要求（ほかのサイトのリンクから開いたとき、まだログインしていないときなど）には、クッキーを消す答えを返さない。
      印は SameSite=Strict なので、ほかのサイトのリンクから開くと印が届かず notLoggedIn になる。その答えでクッキーを消すと、ログイン中の人がほかのサイトからログアウトさせられるため（Q22）
    violation: なし
    source: [NFR5, FR5.1, Q22]
  - id: BR35.1
    statement: ログイン中の状態のスタッフが、見つからないか利用を止めていれば、その状態を使わせない
    category: authorization
    applies: StaffAccess の checkSession
    trigger: checkSession のたび
    logic: >
      IF ログイン中の状態の行がない THEN notLoggedIn。
      IF 行はあるが、スタッフが見つからない OR active でない THEN その行を消し、notLoggedIn。S1 には理由を示さない（Q6）。
      調べる順は、行の有無、スタッフの状態、30 分（BR34.1）。利用を止めた人の状態は、30 分を過ぎていても notLoggedIn にする。
      管理用のコマンドはアプリを止めてから動かし、起動のときに全員の行を消すので、ふつうは起きない。守りを 1 か所に頼らないために置く
    violation: notLoggedIn
    source: [FR5.1, FR5.6, AC5.2.4, CT9 の未決の点, Q6]

  - id: BR35.2
    statement: 利用を止めたときと、パスワードを再設定したときは、そのスタッフのログイン中の状態をすべて消す
    category: authorization
    applies: StaffAccess の disableStaff と resetPassword
    trigger: disabled か reset を返すとき
    logic: >
      そのスタッフの StaffSession の行をすべて消す。スタッフの書き換えと同じひとまとまりで行う。
      どちらかだけが残ることはない（Q6）
    violation: なし
    source: [FR5.6, AC5.2.3, AC5.2.4, Q6]

  - id: BR36.1
    statement: 同じログイン名のスタッフは登録せず、すでにあることを示す
    category: validation
    applies: StaffAccess の registerStaff
    trigger: register-staff のコマンドを動かしたとき
    logic: >
      入力の確かめ（U1 の BR8.6、errorKinds の required と tooShort）のあとに、前後の空白を除いた名前で、同じ名前のスタッフを探す。
      IF ある（利用を止めた人を含む） THEN 何も変えず alreadyExists。コマンドは「そのログイン名はすでに登録されています。元のパスワードは変わっていません」と示す。故障の文にはしない。
      同時に 2 つのコマンドで同じ名前を登録しても、1 人だけが登録され、もう一方は alreadyExists になる（保存先の重なりの確かめで決める）
    violation: alreadyExists
    source: [FR5.6, AC5.2.2, CT9 の rules, Q12]

  - id: BR36.2
    statement: パスワードの再設定は、登録済みのスタッフのパスワードだけを書き換える
    category: validation
    applies: StaffAccess の resetPassword
    trigger: reset-password のコマンドを動かしたとき
    logic: >
      コマンドは、ログイン名と、新しいパスワードを見せない入力で 2 回尋ねる。IF 2 回が違う THEN 何も変えずに終わる。
      パスワードは 12 文字以上（U1 の BR8.6）。足りなければ invalidInput（tooShort）、空なら required。
      IF 名前のスタッフがいない THEN notFound。コマンドは「そのログイン名は登録されていません」と示す。
      ELSE passwordHash を新しいパスワードの元に戻せない形に書き換え、ログイン中の状態をすべて消し（BR35.2）、reset。
      前のパスワードではログインできず、新しいパスワードでログインできる（AC5.2.3）。
      利用を止めた人にも使え、active は変えない。コマンドは「利用を停止しているため、ログインはできません」も示す（Q13）。
      失敗の数（LoginFailure）は変えない
    violation: invalidInput か notFound
    source: [FR5.6, AC5.2.3, CT9, Q12, Q13]

  - id: BR36.3
    statement: 利用の停止は、確かめてから active をいいえにし、元に戻す操作は置かない
    category: policy
    applies: StaffAccess の disableStaff
    trigger: disable-staff のコマンドを動かしたとき
    logic: >
      コマンドは、ログイン名を尋ね、「（ログイン名）の利用を停止します。停止すると、ログインできなくなります。続けるときは、ログイン名をもう一度入れてください」と確かめる。
      IF もう一度入れた名前が違う THEN 何も変えずに終わる。
      IF 名前のスタッフがいない THEN notFound。
      ELSE active をいいえにし、ログイン中の状態をすべて消し（BR35.2）、disabled。すでに止めていても disabled。
      止めた人は、正しいパスワードでもログインできない（AC5.2.4。示し方は BR33.6 の rejected）。
      再開の操作は置かない。止めた人の名前は残り、同じ名前では登録できない（BR36.1）。また使ってもらうときは、別の名前で登録する（Q13）
    violation: notFound
    source: [FR5.6, AC5.2.4, CT9, Q12, Q13]

  - id: BR36.4
    statement: 管理用のコマンドは、アプリを止めてから、見せない入力でだけ動かし、パスワードをどこにも出さない
    category: constraint
    applies: register-staff、reset-password、disable-staff
    trigger: コマンドを動かしたとき
    logic: >
      アプリの起動中に動かすと、何もせずに「アプリを止めてから、もう一度動かしてください」と示して終わる（U1 の NFR Requirements の Q8 のまま）。
      打った文字を隠せない端末なら、何もせずに終わる（U1 のまま）。
      パスワードは、コマンドの引数で受け取らない。記録、画面、保存先には、元の文字で残さない（U1 の BR8.5、NFR5）。
      resetPassword と disableStaff は、registerStaff と同じく、管理用のコマンドだけが呼ぶ。画面からは呼ばない（CT9 の rules）
    violation: 何もせずに終わる
    source: [FR5.6, NFR5, AC5.2.5, CT9 の rules, Q12]

  - id: BR37.1
    statement: ログインとコマンドの記録には、ログイン名、パスワード、ログイン中の印を入れない
    category: constraint
    applies: 動作の記録
    trigger: login、checkSession、管理用のコマンドの記録を残すとき
    logic: >
      止めている名前への試み：op=login kind=suspended。5 回目で止め始めたとき：op=login kind=suspendedStarted。
      30 分の時間切れ：op=checkSession kind=expired。利用を止めた人の状態を消したとき：op=checkSession kind=notLoggedIn は残さない（ふつうの notLoggedIn と見分けさせない）。
      コマンド：registerStaff、resetPassword、disableStaff の done、alreadyExists、notFound、断った入力、故障。
      どの行にも、ログイン名、表示する名前、パスワード、ログイン中の印を入れない（U1 の BR9.1、BR9.2、NFR5.2）。
      止めたことを名前ごとに調べる手段は作らない（Q15）
    violation: なし
    source: [NFR5, NFR11, U1 の BR9.2, Q15]
```

## 決まりの一覧

| 決まり | 内容 | 種類 |
| :--- | :--- | :--- |
| BR33.1 | ログインの判断の順。見直しから数えるまでを名前ごとの 1 つの区切りで行う | authorization |
| BR33.2 | 断った試みを、名前ごとに 1 回と数える | policy |
| BR33.3 | 数が 5 で、最後の失敗から 15 分より前なら止める。下の境目は置かない | authorization |
| BR33.4 | 止めている間は、どの名前も同じに断り、数えず、延ばさない | authorization |
| BR33.5 | 成功か、最後の失敗から 15 分で 0 に戻す。起動し直しても 0 | policy |
| BR33.6 | 断る文は 2 つだけ。名前の有無と残りの時間を示さない | constraint |
| BR34.1 | 30 分で使えなくする。境目は終わりを含まない | authorization |
| BR34.2 | expired のときは、行、クッキー、写真を片付け、理由を付けて S1 に移す | authorization |
| BR34.3 | active のときは延ばし、expiresAt を返す | policy |
| BR34.4 | 2 分前の知らせの窓 | policy |
| BR34.5 | 入り口を通ったすべての答えで数え直す。タブどうしで分け合う | policy |
| BR34.6 | JavaScript が動かないとき | policy |
| BR34.7 | 24 時間操作がない状態の片付け | policy |
| BR34.8 | 終わる時刻に、延ばさない確かめで 30 分の経過を確かめてから S1 に移す | authorization |
| BR34.9 | 終わらせたと確かめたときだけ伝え、受けたタブは確かめてから移る | authorization |
| BR34.10 | クッキーを消す答えは、印が届いた要求にだけ返す | constraint |
| BR35.1 | 利用を止めた人の状態を使わせない | authorization |
| BR35.2 | 停止と再設定で、その人の状態をすべて消す | authorization |
| BR36.1 | 同じ名前は登録しない（alreadyExists） | validation |
| BR36.2 | パスワードの再設定 | validation |
| BR36.3 | 利用の停止。再開は置かない | policy |
| BR36.4 | コマンドの動かし方とパスワードの扱い | constraint |
| BR37.1 | 記録に入れないもの | constraint |

## 認証と認可で決めたこと

安全に関わる決まりを、1 つの表にまとめます。どれも上の YAML が正本です。

| 点 | 決めたこと | 決まり | 質問 |
| :--- | :--- | :--- | :--- |
| 失敗の数を持つ場所 | 保存先に残さず、アプリの中に持つ。起動し直すと 0 に戻る | BR33.5 | Q1 |
| 数える鍵 | 前後の空白を除いたログイン名（大文字と小文字を区別）。登録のない名前も同じに数える。空の名前は数えない | BR33.2 | Q2 |
| 止める長さと境目 | 数が 5 で、5 回目の時刻 T + 15 分より前。10:15:00 ちょうどからログインできる | BR33.3 | Q3、Q16 |
| 止めている間の試み | 正しいパスワードでも断り、数えず、延ばさない | BR33.4 | Q2 |
| 0 に戻るとき | 成功したとき、最後に数えた失敗から 15 分たったとき | BR33.5 | Q2 |
| 同時の試み | 確かめのあとに、名前ごとの 1 つの区切りで、見直し、結果を決め、数える。止める条件に下の境目を置かない。15 分に結果を出す試みは 5 回まで | BR33.1、BR33.3 | Q4、Q16 |
| 断る文 | rejected と suspended の 2 つだけ。名前の有無、利用を止めたか、残りの時間を示さない | BR33.6 | Q5 |
| かかる時間 | 登録のない名前でも同じ計算をする（U1 のまま） | BR33.1 | Q5 |
| 30 分の境目 | 最後の操作の時刻 L から、L + 30 分ちょうどで expired | BR34.1 | Q3 |
| 時間切れのあと | 内容を返さず、何も変えず、S1 に理由の 1 語を付けて移す。行は StaffAccess、クッキーは入り口、預かった写真は staffui が片付ける | BR34.2 | Q7、Q22 |
| 延ばすきっかけ | active を返す checkSession のたび。知らせのためには呼ばない | BR34.3 | — |
| 2 分前の窓 | 「続けて使う」で延ばす。ほかの窓より前に出る。離れる前の確認を出さずに移り、連絡先を画面に残さない | BR34.4 | Q8、Q20 |
| 終わる時刻の確かめ | 延ばさない確かめ（`checkExpiry`）を fetch で送る。30 分が過ぎていたときだけ行を消し、`/staff/login?reason=expired` を開く。active なら何も変えない。GET で使える状態を変える例外はない | BR34.8 | Q19、Q23 |
| S1 を開いたとき | 理由の値に関わらず checkSession を呼ぶ。active なら S2 に移るので、「戻る」でログインし直した状態は終わらない | BR34.8 | Q23 |
| ほかのタブ | 受け取る側が終わらせたと確かめたときだけ「終わった」を書く。受けたタブは延ばさない確かめをしてから移る。ほかのサイトから開いた S1 では書かない | BR34.9 | Q21、Q24 |
| 「終わった」の値 | 書くたびに時刻と乱数で変える。ログイン中の画面を開いたときに消す | BR34.9 | Q25 |
| クッキーを消す答え | 印が届いた要求にだけ返す。ほかのサイトからログアウトさせられない | BR34.10 | Q22 |
| ブラウザーに書く値 | 終わる時刻と、終わったこと（理由、時刻、乱数）だけ。ログイン中の印、名前、個人情報は書かない | BR34.5、BR34.9 | Q9、Q21 |
| 利用を止めた人のログイン中の状態 | checkSession が notLoggedIn を返し、行を消す。理由は示さない | BR35.1 | Q6 |
| 停止と再設定のとき | そのスタッフのログイン中の状態をすべて消す | BR35.2 | Q6 |
| 使われなくなった状態 | 本人の要求が expired を受けたときと、ログインのたびに 24 時間操作がないものを消す。起動のときに全員を消す（U1） | BR34.1、BR34.7 | Q14、Q17 |
| 管理用のコマンド | アプリを止めてから、見せない入力でだけ動かす。パスワードを引数で受け取らない | BR36.4 | Q12 |
| 同じ名前の登録 | alreadyExists。利用を止めた人の名前も同じ | BR36.1 | — |
| 再開 | 作らない | BR36.3 | Q13 |
| 記録 | ログイン名、パスワード、ログイン中の印を入れない | BR37.1 | Q15 |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | BR33.1 に、見直しから数えるまでを名前ごとの 1 つの区切りで行うことと、同時の試みの例を足した。BR33.3 の止める条件を「数が 5 で、T + 15 分より前」にし、下の境目を外した。BR33.2 に、最後の失敗の時刻を戻さないことを足した | 見直しの R-01。T より前の now を持つ同時の試みが止められなかった（Q16） |
| 2026-12-24 | BR34.1 と BR34.7 で、30 分を過ぎた行を消すのを、本人の要求の expired と、24 時間の片付けだけにした。BR34.8 を足した | 見直しの R-02 と R-03。ほかの人のログイン、別のタブ、S1 を開くことで行が先に消え、理由が出なかった（Q17、Q19） |
| 2026-12-24 | BR34.5 の数え直すきっかけを、入り口を通ったすべての答え（ヘッダーの残りの時間）にした | 見直しの R-03。画面の入れ替えと写真の受け取りで延びたことを、画面が知らなかった（Q18） |
| 2026-12-24 | BR34.4 に、ほかの窓より前に出ることと、離れる前の確認を出さずに移ることを足した | 見直しの R-04（Q20） |
| 2026-12-24 | BR34.9 を足した | 見直しの R-05（Q21） |
| 2026-12-24 | BR34.2 に、片付けるもの（行、クッキー、預かった写真）と受け持つ部品を書いた。BR34.10 を足した | 見直しの R-06 と R-07（Q22） |
| 2026-12-24 | BR34.8 を、延ばさない確かめ（checkExpiry）で 30 分の経過を確かめてから移る形に書き直した。S1 は理由の値に関わらず checkSession を呼ぶ形に戻した。BR34.9 を、終わらせたと確かめたときだけ書き、受けたタブは確かめてから移る形にし、値の形と消すときを足した。BR34.4 の終わる時刻の動きと「ログアウトする」を合わせた | 2 回目の見直しの R-08、R-09、R-10（Q23、Q24、Q25） |
| 2026-12-24 | 決まりの文は変えず、読み方を足した。BR33.3 と BR34.1 の「秒より細かい値まで比べる」は、受け取る側の時計（`JapanClock`。秒までに切り捨てる）の値で比べると読む。BR33.1 の例のミリ秒の時刻は、同じ秒の試みと読み替えても、数が 5 なら止める結果は同じ | NFR Requirements の Q1。時計を変えると U1 から U6 のすべての時刻が変わるため |
| 2026-12-24 | BR34.8 に、終わる時刻の確かめに答えがない場合を足した。5 秒待って答えがない、待ちきれない、決まった答えでないときは、`main` の内容と開いている窓をすべて消し、「アプリにつながらないため、画面を閉じました。アプリが動いていることを確かめてから、ログインし直してください」と S1 へのリンクを示す。「終わった」は書かない | NFR Requirements の見直しの R-04（Q15）。連絡先をだれもいない画面に残さないため |
| 2026-12-24 | BR37.1 の記録を足した。`op=checkExpiry kind=ended` は、30 分の時間切れで終わらせたときだけ残し、利用を止めた人と見つからないスタッフの状態を消したときは残さない | NFR Requirements の見直しの R-06（Q17） |
