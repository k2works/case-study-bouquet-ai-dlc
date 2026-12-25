## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/functional-spec.md > W23 写真を選ぶ・除く、W25、W27 | 写真の送り方と示し方が決まっておらず、今の入り口の設定とそのままでは両立しません。(1) 写真を預けるときの本文の形がありません。今のアプリは `spring.servlet.multipart.enabled=false`（application.properties）で、画面の fetch は URLSearchParams です（app.js）。URL の形式や base64 では、5,000,000 バイトの写真が 5,102,400 バイトを超えます。どの形でも、操作の確かめの値（CSRF）の渡し方も要ります。(2) 預かった写真と登録済みの写真をスタッフの画面に小さく示す手段がありません（W23 の 4、W25 の 1、mockups の S6「今の写真を小さく示し」）。返すアドレスの定義はなく、ブラウザー内の blob: や data: は、今の CSP `img-src 'self'`（EntryFilter）で表示できません。(3) 得意先用の写真のアドレスは、ログインなしで開けるアドレスの一覧（PublicAddresses）に足す必要がありますが、書かれていません | 次を機能の設計で決めて書いてください。写真を預けるときの本文の形（multipart を有効にするか、生のバイトを送るか）と、CSRF の値の渡し方。スタッフ用の写真のアドレス 2 つ（預かった写真は、預けたログイン中の状態だけに返す。登録済みの写真は「出さない」の花束も返す）。得意先用の写真のアドレスをログインなしの一覧に足すこと。U1 の入り口の決まり（multipart を無効にする、CSP など）のうち変えるものがあれば、置き換えとして明記してください | New |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.2（functional-spec.md の W23 の 5 と例の表も） | AC1.2.8 は「使えないファイルを付けて保存すると、花束は保存されず、理由と、使える形式と大きさが示される」です。設計では、使えない写真は選んだ時点で預からず、前の状態を残すだけです。そのため、新しい花束で PDF を選び、そのまま「保存する」を押すと、写真なしで保存されます。また、「写真は 5 MB までです」と「この写真は読み込めません。…」の文には、使える形式が出ません（後者は大きさも出ません）。形式の文には、大きさが出ません。traceability.json は AC1.2.8 を OK にしています | 使えないファイルが写真の欄で選ばれたままのときに「保存する」を押したら、どうなるかを決めてください（保存を止めて理由を示す、など）。写真の欄のそばに「JPEG、PNG、WebP、5 MB まで」を常に示すか、理由の文と一緒に形式と大きさの両方を示してください。承認済みの文書の文を変える必要があるなら、依頼者に確かめてください | New |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.1（functional-spec.md の W23 の例の表も） | 「画像として読める」の確かめが、「中身の先頭の印」と「幅と高さが読み取れる」だけです。例の表の「途中で切れた JPEG は、この写真は読み込めません」は、この決まりでは成り立ちません。幅と高さは先頭近くにあるので、途中で切れていても読めます。ブラウザーの確かめは、直接送れば通らないので、受け取る側の代わりになりません（NFR7）。開発者は、ヘッダーを読むだけでよいのか、全体を読み解くのか（新しい道具なしでは WebP を読み解けない）を推測することになります。全体を読み解く場合は、画素数の上限もないため、小さいファイルで大きなメモリを使うおそれがあります | 受け取る側で保証する深さを決めてください。例えば「ヘッダーの幅と高さに加え、ファイルの終わりや長さの印が合うこと（JPEG の EOI、PNG の IEND、WebP の RIFF の長さ）」のように、形式ごとに書いてください。例と AC1.2.8 の対応をその深さに合わせ、保証しない壊れ方は明記して依頼者に確かめてください。全体を読み解くなら、画素数の上限も決めてください | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR21.4 | 削除と順に行う相手のうち、「注文の確定」は花束ごとです。花束の構成から花材 X を外す保存と、外す前の構成を読んだ注文の確定と、花材 X の削除が重なると、削除が注文を見落とし、消えた花材を指す受注ができます。また、updateMaterial は順に行う一覧にありません | 注文の確定は、花束に加えて構成の花材も押さえる、と書くか、この 3 つが重なる場合を NFR Design への引き継ぎに明記してください | New |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR18.2、BR18.6、BR19.5 | 花材名が重ならないことと、版の番号の確かめを、同時の操作でも守ることが書かれていません。BR21.4 の順番は、番号のある花材か花束だけが対象で、同時の 2 件の新規登録を止めません。今の material 表の name に、一意の制約はありません（DatabaseSchema） | 同時の保存でも、同じ名前は 1 件だけ保存され、同じ版からの保存は 1 件だけ通る、と決まりに書き、守り方を NFR Design に引き継いでください | New |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/functional-spec.md > State Machines の直す枠の状態 | 抜けている移り変わりがあります。Invalid と Conflicted からの「やめる」、別の行への移動。Invalid と Blocked からの再保存や「消す」。Conflicted で再び conflict、invalidInput、notFound になる場合。また、写真を預けたあとに「写真を除く」を押した場合（またはその逆）に、PhotoInput の change がどちらになるかが決まっていません | 抜けた移り変わりを図に足し、写真の選択と「写真を除く」は後の操作が勝つ、などの決まりを BR20.4 に書いてください | New |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.5 | 「ログイン中でなくなったとき」に預かった写真を捨てるきっかけがありません。30 分の時間切れは次の操作まで気づかないため、ログインし直すたびに、最大 5 MB の写真がアプリの中に残り続けます。花束の保存で預かりがない場合に、ほかの欄の誤りも一緒に返すか（BR18.4）も、決まっていません | 捨てるきっかけ（次に預けるときに期限切れを掃除する、同じスタッフの前の預かりを捨てる、など）を書くか、NFR Design に引き継いでください。預かりがないときの誤りの返し方も書いてください | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（functional-design） | PASS（gaps 0、orphans 0、invalid_targets 0） | ID の対応は形として揃っています。AC1.2.8 の中身が満たされるかは、この検査では分かりません |

### Summary

受入条件と ID の対応、受け渡し CT2 と CT3 の変更（今ある操作と項目を変えない追加）、BR1.4 の置き換えには、大きな問題は見つかりませんでした。ただし、写真の送り方と示し方が今の入り口の設定の上で決まっておらず、AC1.2.8 の「保存されない」と「画像として読み込めない」が設計どおりでは満たされないため、NOT-READY です。
