## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-23
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/functional-spec.md > W23 写真を選ぶ・除く、W25、W27 | 写真の送り方と示し方が決まっておらず、今の入り口の設定とそのままでは両立しません。(1) 写真を預けるときの本文の形がありません。今のアプリは `spring.servlet.multipart.enabled=false`（application.properties）で、画面の fetch は URLSearchParams です（app.js）。URL の形式や base64 では、5,000,000 バイトの写真が 5,102,400 バイトを超えます。どの形でも、操作の確かめの値（CSRF）の渡し方も要ります。(2) 預かった写真と登録済みの写真をスタッフの画面に小さく示す手段がありません（W23 の 4、W25 の 1、mockups の S6「今の写真を小さく示し」）。返すアドレスの定義はなく、ブラウザー内の blob: や data: は、今の CSP `img-src 'self'`（EntryFilter）で表示できません。(3) 得意先用の写真のアドレスは、ログインなしで開けるアドレスの一覧（PublicAddresses）に足す必要がありますが、書かれていません | 次を機能の設計で決めて書いてください。写真を預けるときの本文の形（multipart を有効にするか、生のバイトを送るか）と、CSRF の値の渡し方。スタッフ用の写真のアドレス 2 つ（預かった写真は、預けたログイン中の状態だけに返す。登録済みの写真は「出さない」の花束も返す）。得意先用の写真のアドレスをログインなしの一覧に足すこと。U1 の入り口の決まり（multipart を無効にする、CSP など）のうち変えるものがあれば、置き換えとして明記してください | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.2（functional-spec.md の W23 の 5 と例の表も） | AC1.2.8 は「使えないファイルを付けて保存すると、花束は保存されず、理由と、使える形式と大きさが示される」です。設計では、使えない写真は選んだ時点で預からず、前の状態を残すだけです。そのため、新しい花束で PDF を選び、そのまま「保存する」を押すと、写真なしで保存されます。また、「写真は 5 MB までです」と「この写真は読み込めません。…」の文には、使える形式が出ません（後者は大きさも出ません）。形式の文には、大きさが出ません。traceability.json は AC1.2.8 を OK にしています | 使えないファイルが写真の欄で選ばれたままのときに「保存する」を押したら、どうなるかを決めてください（保存を止めて理由を示す、など）。写真の欄のそばに「JPEG、PNG、WebP、5 MB まで」を常に示すか、理由の文と一緒に形式と大きさの両方を示してください。承認済みの文書の文を変える必要があるなら、依頼者に確かめてください | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.1（functional-spec.md の W23 の例の表も） | 「画像として読める」の確かめが、「中身の先頭の印」と「幅と高さが読み取れる」だけです。例の表の「途中で切れた JPEG は、この写真は読み込めません」は、この決まりでは成り立ちません。幅と高さは先頭近くにあるので、途中で切れていても読めます。ブラウザーの確かめは、直接送れば通らないので、受け取る側の代わりになりません（NFR7）。開発者は、ヘッダーを読むだけでよいのか、全体を読み解くのか（新しい道具なしでは WebP を読み解けない）を推測することになります。全体を読み解く場合は、画素数の上限もないため、小さいファイルで大きなメモリを使うおそれがあります | 受け取る側で保証する深さを決めてください。例えば「ヘッダーの幅と高さに加え、ファイルの終わりや長さの印が合うこと（JPEG の EOI、PNG の IEND、WebP の RIFF の長さ）」のように、形式ごとに書いてください。例と AC1.2.8 の対応をその深さに合わせ、保証しない壊れ方は明記して依頼者に確かめてください。全体を読み解くなら、画素数の上限も決めてください | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR21.4 | 削除と順に行う相手のうち、「注文の確定」は花束ごとです。花束の構成から花材 X を外す保存と、外す前の構成を読んだ注文の確定と、花材 X の削除が重なると、削除が注文を見落とし、消えた花材を指す受注ができます。また、updateMaterial は順に行う一覧にありません | 注文の確定は、花束に加えて構成の花材も押さえる、と書くか、この 3 つが重なる場合を NFR Design への引き継ぎに明記してください | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR18.2、BR18.6、BR19.5 | 花材名が重ならないことと、版の番号の確かめを、同時の操作でも守ることが書かれていません。BR21.4 の順番は、番号のある花材か花束だけが対象で、同時の 2 件の新規登録を止めません。今の material 表の name に、一意の制約はありません（DatabaseSchema） | 同時の保存でも、同じ名前は 1 件だけ保存され、同じ版からの保存は 1 件だけ通る、と決まりに書き、守り方を NFR Design に引き継いでください | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/functional-spec.md > State Machines の直す枠の状態 | 抜けている移り変わりがあります。Invalid と Conflicted からの「やめる」、別の行への移動。Invalid と Blocked からの再保存や「消す」。Conflicted で再び conflict、invalidInput、notFound になる場合。また、写真を預けたあとに「写真を除く」を押した場合（またはその逆）に、PhotoInput の change がどちらになるかが決まっていません | 抜けた移り変わりを図に足し、写真の選択と「写真を除く」は後の操作が勝つ、などの決まりを BR20.4 に書いてください | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.5 | 「ログイン中でなくなったとき」に預かった写真を捨てるきっかけがありません。30 分の時間切れは次の操作まで気づかないため、ログインし直すたびに、最大 5 MB の写真がアプリの中に残り続けます。花束の保存で預かりがない場合に、ほかの欄の誤りも一緒に返すか（BR18.4）も、決まっていません | 捨てるきっかけ（次に預けるときに期限切れを掃除する、同じスタッフの前の預かりを捨てる、など）を書くか、NFR Design に引き継いでください。預かりがないときの誤りの返し方も書いてください | Resolved (reviewer) |
| R-08 | Major | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.2（functional-spec.md の W23 の例の表「画素の中身が壊れた WebP」の行も） | ブラウザーだけが「読めない」と判断した写真は、画面を通しても保存されます。BR20.2 では、使えないと示したあとも写真を送ります。受け取る側は組み立てが合えば ok として預かり、「保存する」でも BR20.1 を通ります。例の表の「画面を通せば保存しない」を成り立たせる決まりがなく、AC1.2.8 の「保存されない」に反します。サーバーの答えで写真の欄が入れ替わると、画面が出した理由も消えます | 画面の確かめで読めなかったときに保存を止める方法を決めてください。例えば、そのファイルは使える写真として預からせない、または画面が理由を残したまま「取り替える」を中身なしか使えない印付きで送る、などです。W23 の手順と例の表も合わせてください | New |
| R-09 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.8（entities.md の PendingPhoto の fileName） | 本文はファイルの中身だけ、足すヘッダーは CSRF の値だけです。そのため、必須の fileName と、「「hanataba.pdf」は写真として使えません」の文に使う名前が、受け取る側に届きません | ファイル名の渡し方を決めてください（例：URL の形に変えた名前を別のヘッダーで送る）。名前には個人の情報が入りうるので、アドレス（URL）には載せず、記録にも出さないと書いてください | New |
| R-10 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.1 の JPEG と PNG の読み解き | JDK の標準の JPEG の読み解きは、途中で切れた JPEG でも例外を出さず、警告だけで一部の画像を返すことがあります（この見直しでは実行して確かめていません）。そのままでは、例の「途中で切れた JPEG は読めない」を満たせません | 「読み解く途中で警告が出たものも、読めないとする」と書き、途中で切れた JPEG の試験を作ると NFR Requirements か Code Generation に引き継いでください | New |
| R-11 | Minor | aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u3-catalog/functional-design/rules.md > BR20.5（entities.md の PendingPhoto、functional-spec.md の写真のアドレスの表） | 「同じスタッフの前の分を捨てる」のに、PendingPhoto にスタッフを示す項目がありません。「やめる」「選んだ写真を取り消す」「保存せずに移る」で捨てると受け取る側に伝える送り先も、4 つのアドレスにありません。また、新しく選んだ写真の送信が届かなかったとき、画面が前の預かりの番号を残すと、前の写真で保存されるおそれがあります | PendingPhoto にスタッフの識別を足してください。画面の操作で捨てるのは、次の預けや期限の掃除に任せるのか、送り先を足すのかを書いてください。写真を選んだ時点で前の番号を手放す、と BR20.4 に書いてください | New |

> R-01 Reviewer note: 本文はファイルのバイトそのまま、CSRF は頭、写真のアドレス 4 つ、PublicAddresses への追加が決まりました。multipart の無効と `img-src 'self'` を変えずに作れます。直したことで出たファイル名の渡し方は、下の新しい指摘にしました

> R-02 Reviewer note: 使えない写真を選んだままの保存は、受け取る側が誤りを返して止まります。すべての理由に形式と大きさが添えられます。ブラウザーだけが断る場合は、下の新しい指摘にしました

> R-03 Reviewer note: 形式ごとの深さと 5,000 万画素が決まり、WebP で保証しない範囲も明記されました。JPEG の読み解きの注意は、下の新しい指摘にしました

> R-04 Reviewer note: 注文の確定が構成の花材も押さえ、updateMaterial も入りました。押さえる順番は NFR Design に引き継がれています

> R-05 Reviewer note: 同時の保存で名前と版の番号を守ることが決まりに入り、守り方は引き継がれています

> R-06 Reviewer note: 抜けていた移り変わりと、後の操作が勝つ決まりが入りました

> R-07 Reviewer note: 預かった写真を捨てるきっかけと、預かりがないときの誤りの返し方が入りました

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（functional-design） | PASS（gaps 0、orphans 0、invalid_targets 0） | ID の対応は揃っています。上の Major は、対応の形では見つからない中身の穴です |

### Summary

前回の 7 件はすべて直っていて、CT2 と CT3 への変更は追加だけです。残る Major は 1 件（ブラウザーだけが断った写真が保存される）で、基準により READY ですが、承認の前か Code Generation の前に直すことを勧めます。
