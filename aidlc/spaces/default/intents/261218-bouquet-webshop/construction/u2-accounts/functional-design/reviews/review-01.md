## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-19T12:21:21Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/functional-design/rules.md > BR10.2 と BR11.2 | BR10.2 は、業務の入口を呼ばない画面（S-01、S-04b など）の枠が、画面を開くたびに C2「期限を延ばす」で期限を延ばすとしています。一方 BR11.2 は、延長は本人が画面のボタンで行ったときだけ受け付けるとし、C2 は「期限を読む」だけでは延びないとしています。C2 には、ボタンを介さず黙って延ばす入口も、延ばさずに読む入口とは別の入口もありません。このままでは、枠が呼ぶ操作が BR11.2 の対象になるのか、どの入口を呼ぶのかを実装者が決められません。ボタンの延長と同じ入口を呼ぶなら、ボタンでない呼び出しは断られます。また、停止されたスタッフや切れたログインに C2 がどう答えるかも書かれていません（停止されたスタッフには、延長が成功し得ます） | 画面を開いたときに期限を延ばす操作を、ボタンの「ログインを延ばす」とは別の操作として定義するか、BR11.2 の対象をボタンの延長に限ると書いてください。C2 が切れたログイン（SESSION_EXPIRED）と停止されたスタッフ（NOT_LOGGED_IN）にどう答えるかも、BR10.4 と BR12.5 に合わせて書いてください。S-01 のように業務の入口を呼ばない画面を、U3 以降が足すときの手順も 1 行で示してください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-webshop/inception/contract-design/contract-summary.md > C0 の commonReasons と「refused のときは、何も保存しません」 | functional-spec.md の契約の表は C0 に例外を足すとしています。BR9.6 は、断ったログインの失敗の記録を残すと決めています。しかし C0 の文章は直されておらず、「refused のときは何も保存しない」のままです。LOGIN_STOPPED と CREDENTIALS_MISMATCH も commonReasons にありません（CREDENTIALS_MISMATCH は U1 のコードにあります）。components.md と interaction-spec.md は今回直されましたが、C0 は直っていません。U3 以降の断りのテストが「保存しない」を一般則として書くと、ログインだけが例外であることを知らずに書くことになります | C0 に、ログインの失敗の記録だけを例外とする一文を足してください。LOGIN_STOPPED と CREDENTIALS_MISMATCH を、使える範囲（Accounts と S-08、S-10）と一緒に commonReasons か C0 の補足に載せてください。LOGIN_STOPPED を Accounts と画面の間だけで使うという functional-spec.md の記述とも、そろえてください | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/functional-design/functional-spec.md > WF12 手順 2、状態の移り変わり（LoginFailure） | 同じアドレスへの同時のログインを「順番に並べる」とありますが、記録がまだない 1 回目の失敗どうしの競合（同じ組が同時に作られる）と、成功による記録の削除と、同時に届いた失敗の書き込みとの競合の扱いが書かれていません。数え落としや、一意制約の違反による故障（failed）が起こり得ます | 記録がない場合も含めて、組（accountKind と emailKey）ごとに直列にする、という要求を書いてください。成功と失敗が同時に届いたときに、どちらの結果を残すかも書いてください。仕組みの選び方は NFR Design でかまいません | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/functional-design/rules.md > BR9.2、BR10.7、entities.md > LoginFailure | 登録のないアドレスでも記録を作るため、でたらめなアドレスで記録を無限に増やせます。掃除はログインか会員登録のときだけで、その要求の中で行います。入力の長さの上限も、変換する前の値にかかるかどうか書かれていません。emailKey の変換は、鍵なしの単純な変換だと、記録が漏れたときに登録のあるアドレスの総当たりができます | 記録の件数の上限か、変換の前に長さを検査する決まりを足してください。emailKey の変換には、鍵付きの変換を使うことを NFR Design の必須の項目に挙げてください。掃除をログインの要求から切り離せるかも、そこで検討してください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/functional-design/rules.md > 「知っておくこと」、BR9.1 | 他人のアドレスで 5 回失敗させると、15 分間ログインを止められます。スタッフのアカウントも対象で、繰り返せば止め続けられます。解除する方法は、U7 のパスワード再設定だけです。「知っておくこと」は、すでにログインしている人は使えることしか書いておらず、スタッフの業務が止まる場合の扱いは書かれていません | 受け入れる弱点として ADR か Assumptions に記録し、スタッフの止まった記録を、オーナーが手順書で解除する方法を U7 への引き継ぎに足してください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u2-accounts/functional-design/rules.md > BR10.6 と「戻り先」の表 | 戻り先は表にある画面だけで、向こうの悪用はできません。ただし、S-08 と S-10 のどちらが、どの戻り先を受け付けるかが書かれていません。たとえば、スタッフ向けの S-10 に S-02a の戻り先が付いたときは、ログインの直後に CUSTOMER_ONLY で S-08 へ戻されます。S-02a と S-02b の花束の ID が、存在しない、または公開されていない場合の動きも書かれていません | 戻り先の表に、受け付けるログインの種類の列を足してください。種類が合わない戻り先は捨てる、と BR10.6 に書いてください。存在しない花束の ID は、NOT_FOUND と同じ扱いにすると書いてください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage functional-design | pass: true、gaps と orphans は 0 件 | 受入条件 23 件の対応は、表に漏れがありません。ただし、「対応している」ことは、上の Major の 1 件目のような、決まり同士の食い違いを確かめるものではありません |

### Summary

受入条件 AC2.2.2〜AC2.2.5、AC2.3.2〜AC2.3.7、AC5.1.2〜AC5.1.6、AC5.2.1、AC5.2.4 は、決まりと処理に対応しています。5 回の失敗、15 分の停止、24 時間の数え直し、登録のないアドレスの扱い、停止されたスタッフ、戻り先の限定には、矛盾も未定義の場合も、重いものは見つかりませんでした。実装の前に直すべき点は 2 つです。画面の枠が期限を自動で延ばす操作と、延長はボタンだけという決まりの食い違いと、共有の契約 C0 が、ログインの失敗の記録という例外を反映していないことです。この 2 つは、U3 以降が枠と断りのテストを足すときに、そのまま影響します。残りは Minor で、NFR Design で扱えます。
