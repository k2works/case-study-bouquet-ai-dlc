## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T12:50:52Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/security-design.md > ログインの順番（段 2）、scalability-design.md > 並んだログイン | 段 2 のパスワード計算は接続を持たずに行います。U1 のログインは計算の間も接続を持っていたので、同時の計算が Hikari の最大 10 本で暗黙に抑えられていました（19 MiB × 10 で約 190 MiB）。この設計はその抑えを外します。application.yml に Tomcat のスレッド数の指定はなく、既定は 200 です。そのため、別々のアドレスを同時に送られると、最大 200 件 × 19 MiB で約 3.8 GiB になり得ます。U1 の見込みは、プログラムのメモリー 1 GiB です（bootRun は maxHeapSize 1g）。同じアドレスは 5 件までに抑えていますが、別のアドレスには効きません。「同じアドレスで 10 件」の説明しかなく、全体の上限は書かれていません。 | 同時に行うパスワードの計算の全体の数に上限を決めます。たとえば U1 の接続数と同じ 10 件までです。上限を超えたときに、待つのか、すぐ断るのか、断るなら何を返すのかも決めます。待つ場合は、待つ時間を U1 の合計 10 秒の枠に収めます。その上限を scalability-design.md と security-design.md に書き、同時 50 件のログインでメモリーが上限内に収まることを確かめるテストを足します。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/reliability-design.md > 断っても残すもの（`runInSteps` の説明）、会員登録、scalability-design.md > 並んだログイン（最後の項目） | 会員登録をどの入口の形で動かすかが決まっていません。reliability-design.md は、`runInSteps` を「ログインだけが使う」と書いています。一方、scalability-design.md は、会員登録も計算を保存のまとまりの前に出すと書いています。会員登録は、同時に届いた同じアドレスを表の決まり（customer_email_key）で「重なり」の断りに変えます（BR2.2）。この変換を行う `toRefusal` は、現在の `Entrance.run` の 3 つ目の引数です。ところが新しい `run(gate, inner)` にも `runInSteps(steps)` にも `toRefusal` がありません。そのため、会員登録を `run` に置けば、計算が接続を持ったままになります。`runInSteps` に置けば、同時の重なりが断りでなく故障になります。 | 会員登録の入口の形を決めます。`runInSteps` に重なりを断りに変える引数を足すか、会員登録用の形を足します。計算を前に出す順番（入力の検査、計算、保存のまとまりの中での再確認）を 1 か所に書きます。同時に同じアドレスで登録する自動テストを、受け入れの確かめに足します。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/reliability-design.md > 期限の更新、security-design.md > 期限と有効かどうか、observability-design.md > 足すログ（STAFF_INACTIVE） | 期限の更新は「操作者の確認と同じ 1 つの命令」で、スタッフの有効条件と「まだ切れていない」条件を付けます。さらに「日時は今の値より後のときだけ」「前の更新から 1 秒未満なら書かない」という条件も付きます。この条件の更新は、切れた、停止された、1 秒未満で書かなかった、のどの場合も 0 行になり、見分けられません。ところが同じ設計は、NOT_LOGGED_IN と SESSION_EXPIRED を見分けることを求めています。さらに `STAFF_INACTIVE` を、ログインでも操作の途中でもログに残すことも求めています。1 秒未満で書かなかった正常な呼び出しを、ログインしていないと読み違える実装になり得ます。また、更新した行のロックは、業務の処理が終わるまで続きます。同じログインから同時に届いた操作は、その間待ちます。待ちは statement_timeout の 5 秒に当たり得ます。 | 命令の形を決めます。たとえば、読む問い合わせで状態（なし、切れた、停止、有効）を求め、その結果で更新を分け、書かなかった場合も有効として返す形です。1 秒の省略と、同じログインの同時の操作での待ちの扱いも書きます。NFR4.12 の境目（1 時間 59 分 59 秒と 2 時間ちょうど）が、1 秒の省略で崩れないことも確かめます。最大 1 秒早く切れることは、設計で認めています。ただし BR10.2 と違うので、そのことを機能設計側の決まりとして記録します。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/performance-design.md > 期限の知らせ、reliability-design.md > 画面の JavaScript の故障、security-design.md > 送り方と行き先 | `/session/extend` は、JavaScript が POST で呼びます。必要な CSRF の印を、どこから取るかが書かれていません。実装は CookieCsrfTokenRepository で、Cookie は httpOnly です。印は、フォームの隠れた欄（XOR した値）で渡されています。JavaScript は Cookie を読めないので、画面に印を出す方法が要ります。さらに、LoginCookies.open とログアウトは、印を新しくします。別のタブでログインかログアウトをすると、開いたままのタブの印は古くなり、403 になります。その結果、「ログインを延ばす」は「延ばせませんでした」を出し続け、ほかのタブでログインした場合は、直す手段がありません。ログアウトも、BR11.1 の「すでに消えていても同じ結果」に反して 403 になり得ます。 | 画面に印を出す方法（たとえば枠の属性）を決めます。印が古いときの動き（403 のとき、`/session` の GET で新しい印を受け取る、など）を書きます。ログアウトが、古い印でも成功と同じ結果になるかも決めます。別のタブで先にログインかログアウトをした場合の自動テストを足します。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/security-design.md > 送り方と行き先、performance-design.md > 期限の知らせ | `/session` は、切れているときも、ログインしていないときも、中身のない 401 を返します。JavaScript は、期限切れ（「時間がたったため…」を出す）とログアウト済みを見分けられません。また、移る先のアドレスと、戻り先（`return`）を JavaScript がどう作るかも書かれていません。WF15 の移動後に、S-08 または S-10 へ出す文章（`notice=expired`）を誰が決めるかが、決まっていません。さらに、機器が休みから戻ったときの検知に使う時計も書かれていません。`performance.now()` は休みの間止まる環境があります。5 秒ごとの確認のずれを使うなら、そのことを書く必要があります。 | 401 の応答の区別（状態の番号や短い印）と、移る先を決めます。現在のアドレスの再読み込みで、サーバーが戻り先と文章を決める形にするのが簡単です。休みの検知は、経過の測り方（`Date.now()` の差、など）を 1 つに決めて書きます。画面の時計を 1 日ずらしても変わらないことを、NFR9.3 のテストで確かめます。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/security-design.md > ブラウザーの「戻る」 | JavaScript が動かないときは「no-store だけが頼り」と書いています。ブラウザーによっては、画面の写し（bfcache）から、ログアウト後の内容が出ることがあります。NFR6.7 には、JavaScript なしの除外がありません。なお、E2E テストの Chromium では、この問題は再現しないことがあります。この弱点は、「残る危険」として、オーナーに示されていません。 | 弱点と、受け入れるかどうかを、設計の「残る危険」に書いて、オーナーに判断してもらいます。または、NFR6.7 を JavaScript が動くときに限ると、条件を改めます。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/logical-components.md > 設定、security-design.md > 失敗の記録の鍵 | `createLocalSettings` の既存の規則は、`[A-Z_]+_PASSWORD=` に合う行だけに値を入れます。`BOUQUET_LOGIN_FAILURE_KEY=` には合わないので、新しい作り方の規則が要ります。既存の `newPassword()` は URL 用の Base64（`-` と `_` を使う）です。一方、鍵の検査は「Base64 として読める」とだけ書いています。標準の Base64 と URL 用の Base64 のどちらで読むか、決まっていません。また、今ある `.env.local` で `bootRun` と `seedStaff` を動かすと、`setupDev` をやり直すまで起動しません。止まるときの案内に、`setupDev` を書くかどうかが決まっていません。 | 鍵の Base64 の種類を 1 つに決めます。`createLocalSettings` と、足りない項目だけを足す処理の両方で、同じ作り方を使うと書きます。止まるときの文章には、設定の名前と `setupDev` を出します。値は出しません。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/scalability-design.md > 並んだログイン（「10 秒以内に順番が来なければ故障」の項目）、security-design.md > ログインの順番（計算の番） | 「U1 の待つ時間の設定（合わせて 9.5 秒）で守られます」は、ログインが接続を 1 回取る U1 の形の数字です。U2 のログインは、計算の番を最大 5 秒待った後に、接続を段 1、段 3、段 5 で取り直します。application.yml では接続の待ちが 3 秒、命令の上限が 5 秒です。最悪の場合は 10 秒を超え得ますが、設計は超えない前提で書いています。 | 最悪の合計を計算し直して書きます。合計を 10 秒に収めるように、計算の番の待ちを短くするか、接続の取り直しを含めた合計の上限を決めます。「守られます」という説明も、それに合わせて直します。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/nfr-design/reliability-design.md > 期限の更新 | 「読む命令 1 つと、更新の命令 1 つ」と、「`for update skip locked` で更新を飛ばす」の関係が書かれていません。PostgreSQL の UPDATE 文には `skip locked` を直接付けられないので、副問い合わせにするか、別に選ぶ命令が要ります。後者だと命令が 3 つになり、performance-design.md の「命令 1 回」の見込みや、命令の数を数える部品の確かめと合わなくなります。 | 更新を 1 つの命令（`id in (select ... for update skip locked)` の形など）で書くのか、命令の数を 3 つに直すのかを決めて、書きます。 | New |

> R-01 Reviewer note: security-design.md の「計算の数の上限」で、プログラムごとに同時 8 回まで（約 150 MiB）、待つのは 5 秒まで、超えたら数えずに故障として断る、と決めています。ログインと会員登録で同じ上限を使い、scalability-design.md に別々のアドレス 30 件を同時に送るテストもあります。

> R-02 Reviewer note: `runInSteps` に `toRefusal` を移し、会員登録を `runInSteps` に置くことを表で決めています。入力の検査、計算、保存のまとまり（重なりは DUPLICATE）の順番も書かれています。U1 のコードでは、`toRefusal` を使うのは `AccountsScreenService` の会員登録だけで、「会員登録だけが使う」という説明と合っています。

> R-03 Reviewer note: 状態を読む問い合わせと、更新の命令を分けました。更新が 0 行でも断る理由には使いません。1 秒の省略は、保存した日時が実際より遅れても最大 1 秒未満なので、1 時間 59 分 59 秒は必ず使え、2 時間ちょうどは必ず断る、という説明が成り立ちます。同じログインの同時の操作は、`skip locked` で待ちません。

> R-04 Reviewer note: `/session` の答えに今の CSRF の印を含め、「ログインを延ばす」は先に `/session` を読んでから送ります。ほかのタブで印が替わっていても延ばせます。印が古いままのログアウトは、U1 の案内の文章で扱います。

> R-05 Reviewer note: 401 を `expired` と `none` に分け、移る先は枠の属性にサーバーが書きます。休みの検知は、機器の時計の差と 30 秒以上の空きで行います。

> R-06 Reviewer note: 「残る危険」として、JavaScript を止めたときの「戻る」の弱点を書き、受け入れる理由とテストの範囲を示しています。

> R-07 Reviewer note: 鍵は標準の Base64 に決まり、`createLocalSettings` に別の作り方を足すこと、止まるときの案内に設定の名前と `setupDev` を出すこと、値は出さないことが書かれています。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（nfr-design） | pass: true、gaps と orphans と invalid_entries なし | 追跡の表は、上流の NFR と合っています。内容は、上の表のとおり別に確かめました。 |

### Summary

前回の Major 4 件と Minor 3 件は、どれも設計の文章で解決しています。計算の同時数の上限、会員登録の入口の形、期限の更新の分け方、CSRF の印の受け取り方は、実装者が設計だけで作れる粒度になりました。残りは、ログインの待ち時間の最悪の合計と、`skip locked` の命令の形についての 2 件の Minor で、どちらも実装の前後で直せます。READY とします。
