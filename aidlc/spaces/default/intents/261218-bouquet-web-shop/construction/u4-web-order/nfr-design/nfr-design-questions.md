# 非機能の設計（U4 WEB 注文）：質問

U4 の要件（NFR1.13 から NFR14.9）を、U1 と同じ Java、Spring Boot、Thymeleaf、H2 でどう満たすかを決めます。新しいライブラリは足しません。

今のコードを読んで、次のことを確かめました。

- 注文の文字は、`OrderText.normalize` で前後の空白を除き、CRLF と CR だけの改行を、どちらも LF にそろえています。届け先と注文者のすべての欄（名前、住所、電話番号、メールアドレス）に、これを使っています（`Recipient`、`Customer`）。
- 前後の空白は、全部の部品で使う `shared` の `InputText.strip`（Java の `String.strip`）で除いています。花材、花束、在庫、スタッフの登録も、これを使います。
- 確定は、番号の行、花束、構成の花材（番号の順）の順に押さえます（`Ordering.placeOrder`、U3 の RD23）。確定のときに確かめ直すのは、必須の欄だけです。
- 確定を断ると、どの理由でも、409 の答えで C3 を返します。故障のときは、500 の答えで C3 を返し、番号を示します（`OrderPlacementController`）。
- 記録の書き方は `OperationLog` にまとまっています。受注ができたときは、受注番号だけを残します（`doneForOrder`）。
- 送れる量の 100 KB（`RequestSizeFilter`）と、控えに残させない設定（`EntryFilter` の `no-store`）は、どのアドレスにも当たります。
- 試験のときだけ壊せる部品は、U3 の `BreakablePendingPhotos` が、試験用の設定（`EntryTestApp` の `Probes`）で入れ替えています。

NFR Requirements から引き継いだ、入力の例の表の置き場所と形、画面の試験でブラウザーの確かめを動かす方法も、ここで決めます（Q1、Q2）。

依頼者は、このスレッドで「最終承認まで全部1で進めて。push とマージはしない」（記録の番号 d7787c0d）と指示しています。そのため、どの質問も、おすすめの案を A に置き、A を選びました。

## Q1. [品質] 入力の例の表の置き場所と形

入力の例の表は、Ordering の試験、StorefrontUI を通す試験、画面の試験の 3 つで読みます（NFR7.20）。どこに、どの形で置きますか？

A. 試験用の資料として、`apps/bouquet/src/test/resources/ordering/order-input-examples.json` に 1 つだけ置く。形は JSON にする。1 行は、`id`、`scope`（`both` か `serverOnly`）、`note`（何を確かめる行か）、`input`（正しい入力の基本の形から、変える欄と値だけ）、`expected`（欄と誤りの種類の並び。誤りがなければ空）、`messages`（欄ごとの文）を持つ。目に見えない文字と制御の文字は、`\u00a0` のように書き、読んで分かるようにする。正しい入力の基本の形も、同じファイルに 1 つ置く。読むのは、Spring Boot に入っている JSON の部品だけにする
B. CSV にする。改行と制御の文字を入れる行の書き方が、決まりにくい
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q2. [品質] 画面の試験で、ブラウザーの確かめを動かす方法

画面の試験（Playwright for Java）で、表の `both` の行を、画面の確かめに流す方法を決めます。

A. 試験用のアプリで、本当の C2 を開く。欄に、得意先と同じ入れ方（Playwright の `fill`）で値を入れ、「内容を確認する」を押す。誤りの文の要素に付いた種類の名前（`data-error-kind`）と文を読み、表と比べる。誤りがある行では、`/order/confirm` への送信が 0 回であることを、送信を数える仕組み（Playwright の `route`）で確かめる。誤りのない行では、送信が 1 回起き、C3 に進むことを確かめる。欄を離れたときの確かめ直しは、誤りを示した欄を直して Tab で離れる操作で、行ごとに確かめる。Chrome と Edge の両方で動かす
B. 画面の確かめの関数を、ページの中で直接呼ぶ（`evaluate`）。速いが、ブラウザーが欄の値を変える動き（改行を除くなど）と、属性の読み込みを確かめられない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q3. [アーキテクト] 前後の空白の範囲を広げる場所

BR23.6 は、前後から除く文字を、Unicode の White_Space の性質を持つ文字にしました。今は、全部の部品で使う `InputText.strip`（Java の `String.strip`）で除いています。どこを直しますか？

A. 注文の文字の整え方（`ordering` の `domain` の `OrderText`）だけを直し、White_Space の性質を名指しして除く。`shared` の `InputText` は変えない。花材、花束、在庫、スタッフの登録は、今の動きのままにする。決まりの正本（必須、上限、形の名前）は、`ordering` の `domain` に新しく置く、注文の入力の決まり（名前は Code Generation で決める。仮に `OrderInputRules`）にまとめる
B. `shared` の `InputText.strip` を直す。U1 から U3 の画面の動きも変わり、それぞれの試験と設計を直すことになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q4. [アーキテクト] CR だけの改行の扱い

機能の設計の BR23.4 は、制御の文字（Cc）の例に「CR だけの改行」を挙げました。けれども、今の `OrderText.normalize` は、確かめる前に、CR だけの改行を LF にそろえます（U1 のまま）。そろえたあとには、CR が残りません。どちらに合わせますか？

A. 今のコード（U1）に合わせる。どの欄も、確かめる前に CRLF と CR だけの改行を LF にそろえる。住所とメッセージでは、そろえた LF を改行として受け付ける。名前、電話番号、メールアドレスでは、そろえた LF が badFormat になる。BR23.4 の文を、この順番に直す。CT4 の決まり（「改行の形をそろえたあとの LF」）とは合っている。受け付ける値は、U1 の今の動きと変わらない
B. BR23.4 のとおりに、CR だけの改行を badFormat にする。U1 で受け付けていた値を断るようになり、U1 の動きが変わる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q5. [アーキテクト] 確定に時間がかかったことの測り方

NFR11.20 は、確定の処理に 10 秒以上かかったときに、注意の行を残すとしています。どこで、何で測りますか？

A. StorefrontUI の確定の操作で、`placeOrder` を呼ぶ前と、答えを受け取ったあと（故障を含む）の時刻を、時計の設定に左右されない単調な時計（`System.nanoTime`）で測る。10 秒以上なら、`OperationLog` に足す書き方で、操作の名前、かかった時間（ミリ秒）、結果の種類、受注番号（受注ができたときだけ）を残す。届け日を決める時刻（`JapanClock`）とは分ける。試験では、壊せる部品で保存を遅らせて確かめる
B. Ordering の中で測る。故障のときに、答えを返す前に時間を残せない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q6. [アーキテクト] 試験のときだけ壊す部品

NFR1.13 から NFR1.15 と NFR11.18 では、商品一覧の読み込み、確認、確定、戻る操作の故障を起こします（NFR Requirements の Q9）。どう作りますか？

A. U3 の `BreakablePendingPhotos` と同じく、試験用の設定（`EntryTestApp` の `Probes`）で、2 つの部品を入れ替える。1 つは、受注の保存先（`OrderRepository`）を包み、受注を足すときだけ壊せるもの。もう 1 つは、ProductCatalog の窓口を包み、花束の一覧と花束 1 つの読み込みを、操作ごとに壊せるもの。保存を遅らせる切り替えも、受注の保存先に持たせる（Q5 の試験用）。ふつうに起動したアプリには入れない。速さの測り（`bouquet:perf`）も、同じ設定を使う
B. 保存先のファイルを読むだけにして、故障を起こす。どの操作が壊れるかを選べず、確認の故障と確定の故障を分けられない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## 見直し（review-01）を受けて足した質問

見直しの指摘を受けて、Q7 から Q10 を足しました。

## Q7. [アーキテクト] 送り直しの印を作る方法

NFR11.21 は、受注ができたときの行に、送り直しで同じ受注を返したことの印を残すとしています。けれども、今の CT4 の `placed`（`PlacementResult.Placed`）が返すのは、受注番号、花束の名前、届け日、differsFromAccepted だけです。同じ内容の送り直しでは differsFromAccepted が付かないので、StorefrontUI は新しい受注と見分けられません。どうしますか？

A. CT4 の `placed` に、任意の項目 `resent`（since U4）を足す。同じ submissionKey の受注を見つけて返したとき「はい」にし、新しい受注のときは付けない。`PlacementResult.Placed` にも同じ項目を足す。StorefrontUI は、`resent` と `differsFromAccepted` から記録の印を書く。画面の表示は今のとおり `differsFromAccepted` で決める。受け渡しの決まりでは、任意の項目を足すのは「足す変更」なので、このファイルとコードを同じ変更で直して進められる
B. Ordering の中で、送り直しを見つけたときに記録の行を書く。受け渡しは変えずに済むが、受注ができたときの行が StorefrontUI と Ordering の 2 か所に分かれ、1 つの行に受注番号と 2 つの印をまとめられない
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q8. [セキュリティ] 記録に書く花束の番号

確定の断りの記録（NFR11.19）には、花束の番号を書きます。この番号は、C3 の見えない欄で届いた文字で、書き換えられます（NFR7.21）。deliveryDateOutOfRange と、花束がないときの notOrderable では、ProductCatalog で確かめていません。記録の書き方は、渡された文をそのまま書くので、名前、電話番号、改行を入れられると、個人情報や偽の行が記録に残ります。どうしますか？

A. 記録には、花束の番号の決まった形として読めた値だけを書く。花束の番号は、アプリが作るときにいつも UUID の正規の形（`ProductCatalog.newId`、小文字の 16 進と 4 つのハイフンの 36 文字）なので、記録の書き方（`OperationLog` に足す書き方）の中で、この形に合うかを確かめる。合わなければ、値の代わりに「読めない」の印（`bouquet=unreadable`）を書く。電話番号、名前、改行、長い文字は、この形に合わないので記録に入らない。試験では、改行、長い文字、電話番号の形、名前を花束の番号に入れて確定し、記録に `unreadable` だけが出て、入れた文字がないことを確かめる
B. ProductCatalog に問い合わせて、ある花束の番号だけを書く。断りのたびに花束を読む処理が増え、deliveryDateOutOfRange のように花束を読む前に断る順番（RD32）を変えることになる
C. 花束の番号を書かない。NFR11.19 の「花束の番号」を下げることになる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q9. [品質] 範囲の外の届け日の行を、placeOrder でどう比べるか

例の表の行の `expected` は 1 つだけです。けれども、範囲の外の届け日は、checkOrder では欄の誤り（deliveryDate の outOfRange）、placeOrder では CT4 のとおり答えの `deliveryDateOutOfRange` になります。比べ方 (1) の placeOrder では、どう比べますか？

A. 表の `expected` は checkOrder の答えとし、placeOrder の期待は試験の側で決まった手順で作る。`expected` から deliveryDate の outOfRange を除いた残りがあれば invalidInput とその残り、残りがなく outOfRange があれば `deliveryDateOutOfRange`、どちらもなければ `placed` を期待する（RD32 の順。placeOrder の invalidInput は outOfRange を含まない）。行ごとに新しい submissionKey を使う。(a) の「欄ごとに出てよい種類」の一覧には、FieldRule から作る組に、deliveryDate の outOfRange を足す（範囲は `getDeliveryRange` で決まり、FieldRule にはないため）
B. 行に placeOrder 用の期待（`placeOrderExpected`）を足し、手で書く。行ごとに 2 つの期待を書くことになり、食い違いの元になる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## Q10. [デザイン] 届け日を選び直した C2 で、操作の場所を届け日の欄に移す方法

今の誤りの一覧のひな型（`common/parts` の `errorList`）は、いつも `data-focus-on-load` を持ちます。全画面用の動きのファイルは、画面で最初に見つけた `data-focus-on-load` に移ります。範囲の外の文は一覧にも出るので、このままでは届け日の欄ではなく、先にある一覧に移ります。どうしますか？

A. StorefrontUI の部品のひな型（`storefrontui/parts`）に、操作の場所を移すかを引数で受け取る誤りの一覧を置く。U3 の衝突の部品（`common/parts` の 54 行目、`th:data-focus-on-load="${focused ? 'true' : null}"`）と同じ書き方にする。`purpose=chooseDeliveryDate` で開いた C2 では、一覧に移す印を付けず、届け日の選択欄にだけ `data-focus-on-load` を付ける。ほかの C2 は、今のとおり一覧に付ける。`common/parts` の `errorList` は、スタッフの画面が使うので変えない。全画面用の動きのファイルも変えない。画面の試験で、届け日のほかに 2 つの欄の誤りがあるときも、届け日の欄に移ることを確かめる
B. 全画面用の動きのファイルに、「届け日を選び直す」のときだけ別の場所を選ぶ処理を足す。画面ごとの決まりが動きのファイルに入り、JavaScript を止めたときと同じ画面から決められなくなる
X. Other (please specify)

[Answer]: A
依頼者の指示（d7787c0d「最終承認まで全部1で進めて」）により、おすすめを選びました

## 本人に聞くこと

決めずに、最終承認で依頼者に確かめていただく点です。

1. データのファイルの大きさ（NFR2.14、U3 の NFR2.11 の 300 MB）です。U3 で測った、写真付きの花束 50 種類のデータのファイルは 284.7 MB でした。上限いっぱいの受注 1,000 件（多くて 12 MB ほど）を足すと 297 MB ほどになり、上限に近くなります。測って 300 MB を超えたときに、上限を上げるか、測るデータの量を変えるかは、決めた基準を変えることになるので、測った結果を見て確かめます（[scalability-design.md](scalability-design.md) の SC13）。

ほかの点は、Q1 から Q10 のどの答えも、合意済みの受け渡しを減らさず（Q7 は CT4 に任意の項目を足すだけ）、決めた基準を下げず、新しいライブラリ、有料のサービス、データの作り直しを要りません。U4 は表の形を変えないので、データの移し替えも起きません。Q4 は、機能の設計の文を今のコードの動きに合わせるもので、受け付ける値は変わりません。
