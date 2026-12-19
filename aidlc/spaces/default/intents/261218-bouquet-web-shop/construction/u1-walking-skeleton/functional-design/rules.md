# 業務の決まり：U1 細く通す

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U1 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）、[ストーリー](../../../inception/user-stories/stories.md)（stories）、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

`source` の Q1 から Q4 は質問の回答、「要約」は、そのあとに確かめた要約の案の番号です。

## Rules

```yaml
rules:
  - id: BR1.1
    statement: 花材は、名前と品質維持日数がそろったときだけ登録できる
    category: validation
    applies: Material
    trigger: 花材を登録するとき
    logic: IF 名前が空か空白だけ、または品質維持日数が空 THEN 登録せず、欠けている欄をすべて返す。ELSE 登録した花材を返す
    violation: invalidInput（required）。文は「花材名を入力してください」「品質維持日数は 1 以上の整数で入力してください」
    source: [FR1.1, FR1.2, 要約 2]
  - id: BR1.2
    statement: 花材と花束の名前は、前後の空白を除いて保存する
    category: policy
    applies: [Material, Bouquet]
    trigger: 登録するとき
    logic: 前後の空白を除いてから、空かどうかを確かめて保存する。途中の空白は変えない
    violation: なし
    source: [FR1.2]
  - id: BR1.3
    statement: 花材と花束は、どの画面でも登録した順に並べる
    category: policy
    applies: [Material, Bouquet, InventoryProjection の結果]
    trigger: 一覧、選択欄、在庫推移を示すとき
    logic: registeredOrder の小さい順に並べる。U1 の在庫推移は、不足や廃棄で分けず、この順だけで並べる
    violation: なし
    source: [Q1]
  - id: BR1.4
    statement: 決まった形に合わない花材と花束は保存しない
    category: constraint
    applies: [Material, Bouquet]
    trigger: 登録するとき
    logic: >
      必須の欄はそろっているが、次のどれかのとき THEN 何も保存せず、故障として知らせる。
      品質維持日数、価格、構成の本数が 1 以上の整数でない。構成に同じ花材が 2 回ある。構成の花材が登録されていない。
      U3 で、欄ごとの誤り（invalidInput）に変える
    violation: 故障の知らせ。画面は「保存できませんでした。入力した内容を確かめてください」と示し、入力を残す
    source: [FR1.2, FR1.4, 要約 7]

  - id: BR2.1
    statement: 花束は、名前、価格、1 つ以上の花材がそろったときだけ登録できる
    category: validation
    applies: Bouquet
    trigger: 花束を登録するとき
    logic: IF 名前が空、価格が空、構成が 1 行もない、構成の行の花材か本数が空 THEN 登録せず、欠けている欄をすべて返す。ELSE 登録した花束を返す
    violation: invalidInput（required）。文は「花束名を入力してください」「価格は 1 以上の整数で入力してください」「花材を 1 つ以上入れてください」
    source: [FR1.3, FR1.4, 要約 2]
  - id: BR2.2
    statement: 得意先の商品一覧には、「出す」の花束だけを示す
    category: authorization
    applies: Bouquet
    trigger: 商品一覧を開くとき
    logic: IF listed が「はい」 THEN 名前と税込みの価格を示す。ELSE 示さず、得意先の画面に渡さない
    violation: なし
    source: [FR2.1]

  - id: BR3.1
    statement: 注文は、必須の欄がすべて入っているときだけ内容の確認に進める
    category: validation
    applies: 注文の入力
    trigger: 内容の確認に進むときと、確定するとき
    logic: >
      前後の空白を除いたあと、届け日、届け先の名前、住所、電話番号、注文者の名前、電話番号のどれかが空なら、空の欄をすべて返す。
      お届けメッセージと、注文者のメールアドレスは空でよい。空白だけのときは「なし」として扱う
    violation: invalidInput（required）。欄のすぐ下と画面の先頭に直し方を示し、ほかの入力を残す
    source: [FR2.4]
  - id: BR3.2
    statement: 届け日は、注文日の 3 日後から 30 日後までとし、両端を含む
    category: validation
    applies: 届け日
    trigger: 届け日を選ぶとき、内容の確認に進むとき、確定するとき
    logic: >
      注文日は now の日本時間の日付とする。IF 届け日が注文日の 3 日後より前か、30 日後より後 THEN 断る。
      注文日が 2026-12-19 なら、2026-12-22 から 2027-01-18 までの 28 日を選べる
    violation: checkOrder は invalidInput（outOfRange）、placeOrder は deliveryDateOutOfRange だけを返す
    source: [FR2.3, NFR14]
  - id: BR3.3
    statement: 出荷日は、届け日の前日とする
    category: calculation
    applies: Order
    trigger: 内容の確認に進むときと、確定するとき
    logic: shippingDate = deliveryDate の 1 日前。月と年をまたいでも同じ
    violation: なし
    source: [FR3.1, components の Ordering]
  - id: BR3.4
    statement: 確定の前に、入力した内容のすべてと価格を 1 画面で示す
    category: policy
    applies: 内容の確認
    trigger: 内容の確認に進むとき
    logic: 花束、価格、曜日付きの届け日、届け先、メッセージ、注文者の連絡先を示す。空の任意の欄は「なし」と示す。この時点では何も保存しない
    violation: なし
    source: [FR2.5]
  - id: BR3.5
    statement: 1 つの注文は、1 つの花束を 1 つの届け先に届ける。支払いの欄は置かない
    category: constraint
    applies: 注文の入力
    trigger: 注文の入力画面を開くとき
    logic: 選んだ花束の名前と価格を示し、届け先の欄を 1 組だけ置く。「お支払い方法は店からご案内します」と示す。支払い方法とカード情報の欄は置かない
    violation: なし
    source: [FR2.2, FR2.7]

  - id: BR4.1
    statement: 同じ注文を何度送っても、受注は 1 件だけとする
    category: constraint
    applies: Order
    trigger: 確定するとき
    logic: >
      IF 同じ submissionKey の受注がある THEN ほかの確かめをせず、その受注の受注番号、花束、届け日を返す。新しい受注は作らない。
      ほぼ同時に 2 回届いても、できる受注は 1 件で、どちらにも同じ受注番号を返す
    violation: なし
    source: [FR2.9]
  - id: BR4.2
    statement: 受け付けた内容と、送り直した内容が違うときは、直した内容が入っていないことを示す
    category: policy
    applies: 送り直し
    trigger: BR4.1 で、すでにある受注を返すとき
    logic: >
      IF 花束、届け日、届け先、メッセージ、注文者のどれかが、受け付けた受注と違う THEN 答えに「違う」の印（differsFromAccepted）を付ける。
      比べるのは、前後の空白を除いた値とする。受け付けた受注は変えない。違う欄の名前と値は返さない
    violation: 完了の画面に「先に送った内容で、注文を受け付けています。直した内容は入っていません。変えたいときは店へご連絡ください」と、受け付けた花束と届け日を示す
    source: [Q4, FR2.9]
  - id: BR4.3
    statement: 確定のときに、届け日、花束、価格、構成を確かめ直す
    category: validation
    applies: 確定
    trigger: 確定するとき（BR4.1 に当てはまらないとき）
    logic: >
      次の順に確かめ、最初に当てはまったものを返す。必須の欄が空なら invalidInput。届け日が範囲の外なら deliveryDateOutOfRange。
      花束がないか「出さない」なら notOrderable。価格か構成（花材と本数の組）が、確認の画面で示したものと違えば quoteChanged。
      構成の行の順番の違いと、花束と花材の名前だけの違いは、変わったとみなさない
    violation: 受注を作らない。U1 の画面は「注文は完了していません」と理由だけを示す。詳しい示し方は U4
    source: [FR2.10, 要約 8]
  - id: BR4.4
    statement: 受注番号は「A-0001」から 1 ずつ増やし、重ならない
    category: constraint
    applies: Order
    trigger: 受注を作るとき
    logic: 今までで一番大きい番号に 1 を足し、4 桁になるまで前を 0 で埋める。9999 の次は「A-10000」とする。取り消した受注の番号も使い回さない
    violation: なし
    source: [FR2.8, 要約 4]
  - id: BR4.5
    statement: 受注は、注文時の花束名、価格、花材の本数を写して持つ
    category: policy
    applies: Order
    trigger: 受注を作るとき
    logic: 花束の今の名前と価格、構成の花材と本数を写す。花束があとで変わっても、受注は変えない
    violation: なし
    source: [FR1.7, ADR-006]
  - id: BR4.6
    statement: 注文の確定は、すべて成功するか、何も変わらないかのどちらかになる
    category: constraint
    applies: Order
    trigger: 確定するとき
    logic: 送り直しの確かめ、確かめ直し、番号付け、保存を、ひとまとまりで行う。保存が終わってから受注番号を返す
    violation: 故障の知らせ。受注を残さず、画面の入力と submissionKey を残す
    source: [NFR3, 要約 6]
  - id: BR4.7
    statement: 花材が足りない見込みでも注文を受け付け、得意先には示さない
    category: policy
    applies: 注文
    trigger: 内容の確認に進むときと、確定するとき
    logic: 在庫と在庫推移を確かめない。答えにも画面にも、花材の不足を入れない
    violation: なし
    source: [FR2.6]

  - id: BR5.1
    statement: 受注一覧は、出荷日が今日以降の受注を、出荷日の近い順に並べる
    category: policy
    applies: Order
    trigger: 受注一覧を開くとき
    logic: >
      IF shippingDate が今日以降 THEN 示す。出荷日の近い順、同じ日は受注日時の早い順、受注日時も同じなら受注番号の小さい順に並べる。
      受注番号、受注日時、花束、届け日、出荷日、届け先の名前を示す。開くたびに読み直す
    violation: なし
    source: [FR3.1, FR3.2]
  - id: BR5.2
    statement: 出庫予定は、受注の注文時の本数を、花材と出荷日ごとに足し合わせる
    category: calculation
    applies: Order
    trigger: 在庫推移を計算するとき
    logic: 取り消しでない受注だけを、shippingDate と materialId の組ごとに足す。組がなければ 0 本と読む
    violation: なし
    source: [FR4.6, FR7.3]

  - id: BR6.1
    statement: 現在の在庫を保存すると、その花材の前の内容と入れ替わる
    category: policy
    applies: Stock
    trigger: 在庫を保存するとき
    logic: 前の行をすべて捨て、渡された行に置き換える。足し合わせない。確かめと入れ替えは、ひとまとまりで行う
    violation: 故障のときは、前の在庫のまま変えない
    source: [FR4.1, ストーリーのレビューの R-05, NFR3]
  - id: BR6.2
    statement: 在庫の行は、入荷日と本数が正しく、入荷日が重ならないときだけ保存する
    category: validation
    applies: Lot
    trigger: 在庫を保存するとき
    logic: >
      入荷日か本数が空なら required。本数が 0 以上の整数でなければ notNonNegativeInteger。入荷日が今日より後なら futureDate。
      同じ入荷日の行が 2 つ以上あれば、2 つ目からの行を duplicateDate。見つかった誤りを、行の番号を付けてすべて返す
    violation: >
      invalidInput。文は「入荷日を選んでください」「本数は 0 以上の整数で入力してください」
      「在庫の入荷日は、今日までの日を選んでください」「12/18 の行が 2 つあります。1 つにまとめてください」。元の在庫は変えない
    source: [FR4.16, Q3]
  - id: BR6.3
    statement: 在庫を保存した日時が、在庫を入力した日時になる
    category: calculation
    applies: Stock
    trigger: 在庫を保存するとき
    logic: countedAt と changedAt を now にし、version を 1 増やす。内容が前と同じでも行う
    violation: なし
    source: [FR4.1, NFR4, 要約 5]
  - id: BR6.4
    statement: 在庫を入力していないことと、0 本と入力したことを区別する
    category: policy
    applies: Stock
    trigger: 在庫を保存するときと、読むとき
    logic: 行を 1 つも渡さずに保存したときと、本数 0 で保存したときは、0 本の記録を作る。記録がない花材だけを「在庫が未入力」とする
    violation: なし
    source: [FR4.14, FR4.16]
  - id: BR6.5
    statement: 先に変更があった在庫は、上書きしない
    category: constraint
    applies: Stock
    trigger: 在庫を保存するとき
    logic: IF 画面を開いたときの版の番号が、今の番号と違う THEN 何も変えず、今の在庫と changedAt を返す。まだ記録がないときの番号は 0 とする
    violation: conflict。U1 の画面は「ほかの人が先に直していました。保存していません」と示し、入力を残す。並べて示すのは U2
    source: [NFR4]
  - id: BR6.6
    statement: 在庫の入力欄のそばに、今日の出荷の分を引く前の本数を入れるように常に示す
    category: policy
    applies: 在庫の入力画面
    trigger: 在庫の入力画面を開くとき
    logic: 「今日の出荷の分を引く前の本数を入れてください」と示す
    violation: なし
    source: [FR4.18]

  - id: BR7.1
    statement: 見込みは、在庫の合計から、在庫の入力日以降の出庫予定を 1 日ずつ引いて求める
    category: calculation
    applies: InventoryProjection の結果
    trigger: 在庫推移を開くとき
    logic: >
      残り = 行の本数の合計、不足 = 0 から始め、在庫の入力日から今日の 6 日後まで 1 日ずつ進める。
      要る本数 = 前の日の不足 + その日の出庫予定。IF 残りが要る本数以上 THEN 残り = 残り − 要る本数、不足 = 0。
      ELSE 不足 = 要る本数 − 残り、残り = 0。今日以降の 7 日分だけを返す。
      入力日より前の出荷日の受注は引かない。入荷予定と廃棄は、U6 まで計算に入れない
    violation: なし
    source: [FR4.6, FR4.9, FR4.10]
  - id: BR7.2
    statement: 在庫が未入力の花材は、見込みを計算しない
    category: policy
    applies: InventoryProjection の結果
    trigger: 在庫推移を開くとき
    logic: IF 在庫の記録がない THEN 「在庫が未入力」と、今日から 7 日間の出庫予定だけを返す。見込みと不足の本数は入れない
    violation: なし
    source: [FR4.14]
  - id: BR7.3
    statement: 在庫推移は、開くたびに計算し、保存しない
    category: policy
    applies: InventoryProjection の結果
    trigger: 在庫推移を開くとき
    logic: そのときの花材、受注、在庫を読んで計算する
    violation: なし
    source: [ADR-005]
  - id: BR7.4
    statement: 計算に入れていないものを、画面に示す
    category: policy
    applies: 在庫推移の画面
    trigger: U6 ができるまで、在庫推移を開くとき
    logic: 「廃棄と入荷予定は、まだ計算していません」と示す。返っていない項目を 0 本と示さない
    violation: なし
    source: [unit-of-work の U1, CT8]

  - id: BR8.1
    statement: スタッフ用の画面と操作は、ログインしたスタッフだけが使える
    category: authorization
    applies: スタッフ用のすべての画面と操作
    trigger: ログインの画面を除く、スタッフ用の画面を開くときと、操作を送るとき
    logic: IF ログイン中の状態がない、または確かめの答えが active でない THEN 内容を返さず、何も変えず、ログインの画面に移す。ELSE どの画面も使える
    violation: ログインの画面に移す
    source: [FR5.1, FR5.3, ADR-009]
  - id: BR8.2
    statement: ログインを断るときは、どちらが違うかを示さない
    category: policy
    applies: StaffAccess
    trigger: ログインするとき
    logic: >
      IF ログイン名の登録がない、パスワードが違う、active が「いいえ」のどれか THEN 同じ答え（rejected）を返す。
      登録のない名前でも、パスワードを照らし合わせるのと同じ手間をかけ、返るまでの時間で見分けられないようにする
    violation: 「ログイン名かパスワードが違います」
    source: [FR5.4]
  - id: BR8.3
    statement: ログアウトすると、そのログイン中の状態は使えなくなる
    category: policy
    applies: StaffSession
    trigger: ログアウトするとき
    logic: 受け取る側の記録を消す。すでになくても、同じ答えを返す
    violation: なし
    source: [FR5.2]
  - id: BR8.4
    statement: スタッフは、PC の管理用のコマンドだけで登録できる
    category: authorization
    applies: StaffAccount
    trigger: スタッフを登録するとき
    logic: >
      ログイン名、表示する名前、パスワードを受け取る。どれかが空なら登録せず、欠けている項目を示す。
      IF 同じログイン名がある THEN 何も変えず、故障として知らせる（U7 で「すでにある」の答えに変える）。画面からは登録できない
    violation: invalidInput（required）か、故障の知らせ
    source: [FR5.6, CT9]
  - id: BR8.5
    statement: パスワードは、元に戻せない形だけで保存し、どこにも示さない
    category: constraint
    applies: StaffAccount
    trigger: スタッフを登録するときと、ログインするとき
    logic: 元に戻せない形にしてから保存する。動作の記録、アドレス、コマンドの引数と表示に、元の文字を出さない。コマンドは、打った文字を見せない入力で受け取る
    violation: なし
    source: [NFR5]
  - id: BR8.6
    statement: パスワードは 12 文字以上とする
    category: validation
    applies: StaffAccount
    trigger: スタッフを登録するとき
    logic: IF 12 文字より短い THEN 登録しない。文字の種類は問わない。空白も 1 文字と数え、前後の空白も除かない
    violation: invalidInput（tooShort、limit は 12）。「パスワードは 12 文字以上にしてください」
    source: [Q2, 要約 3]
  - id: BR8.7
    statement: ログイン中かを確かめるたびに、最後に操作した日時を進める
    category: policy
    applies: StaffSession
    trigger: スタッフ用の画面を開くときと、操作を送るとき
    logic: active のとき、lastOperatedAt を now にする。30 分で終わらせるのは U7
    violation: なし
    source: [CT9, FR5.5]

  - id: BR9.1
    statement: 得意先の個人情報を、アドレスと動作の記録に出さない
    category: constraint
    applies: Order
    trigger: 注文を入力してから完了するまでと、受注を見るとき
    logic: 名前、住所、電話番号、メールアドレス、お届けメッセージを、アドレスにも、動作と故障の記録にも入れない。完了の画面を開き直しても、ほかの人の注文は見られない
    violation: なし
    source: [NFR8]
  - id: BR9.2
    statement: 失敗したときは、使う人には次にすることを、記録には日時、操作、原因を残す
    category: policy
    applies: すべての画面と操作
    trigger: 保存先が使えないなどの故障が起きたとき
    logic: 変更を残さず、画面で受け止める。入力を残し、もう一度試すように示す。記録に個人情報とパスワードを入れない
    violation: なし
    source: [NFR11, CT1]
  - id: BR9.3
    statement: 今の日時は、受け取る側の時計を日本時間で読んで渡す
    category: constraint
    applies: すべての業務の部品
    trigger: 今の日時が要る操作をするとき
    logic: 1 回の操作で時計を 1 回だけ読む。業務の部品は時計を読まない。ブラウザーから送られた日時は使わない。日付は日本時間の 0 時で区切る
    violation: なし
    source: [NFR14, ADR-008]
  - id: BR9.4
    statement: 入力は、受け取る側でも確かめ、文字は文字として示す
    category: validation
    applies: すべての入力
    trigger: 画面から値が届いたとき
    logic: 画面で確かめた値も、業務の部品で同じ決まりで確かめる。入力された記号は、命令として動かさず、そのままの文字で示す
    violation: 受け取る側の決まりの答えを返す
    source: [NFR7]
```

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 花材 | BR1.1 から BR1.4 | 必須、空白を除く、登録した順、合わない値は保存しない |
| 花束 | BR2.1、BR2.2 | 必須、「出す」だけを見せる |
| 注文の入力 | BR3.1 から BR3.5 | 必須、届け日の範囲、出荷日、内容の確認 |
| 注文の確定 | BR4.1 から BR4.7 | 1 件だけ、確かめ直し、受注番号、写し、ひとまとまり |
| 受注 | BR5.1、BR5.2 | 一覧の範囲と順番、出庫予定 |
| 在庫 | BR6.1 から BR6.6 | 入れ替え、行の検査、入力した日時、未入力と 0 本、同時の変更 |
| 在庫推移 | BR7.1 から BR7.4 | 見込みと不足、未入力、毎回計算 |
| ログイン | BR8.1 から BR8.7 | 入り口の確かめ、断り方、登録、パスワード |
| 共通 | BR9.1 から BR9.4 | 個人情報、失敗、日時、入力の確かめ |
