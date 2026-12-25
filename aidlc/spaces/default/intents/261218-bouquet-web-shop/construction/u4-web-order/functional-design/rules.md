# 業務の決まり：U4 WEB 注文

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U4 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）、[ストーリー](../../../inception/user-stories/stories.md)（stories）の US2.1 から US2.4、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4、[画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）の C1 から C4、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

U1 の BR3.1 から BR4.7 と BR9.1 から BR9.4 は、そのまま続きます。番号は U3 の BR22 の続きです。`source` の Q1 から Q7 は質問の回答です。

## Rules

```yaml
rules:
  - id: BR23.1
    statement: 名前は 50 文字まで、住所とお届けメッセージは 200 文字までとする
    category: validation
    applies: OrderInput の recipient.name、customer.name、recipient.address、message
    trigger: 内容の確認に進むときと、確定するとき
    logic: >
      前後の空白（BR23.6）を除き、改行の形を 1 つにそろえてから数える。見た目の 1 文字（Unicode の拡張書記素クラスター）を 1 と数え、改行も 1 文字と数える。
      IF 名前が 51 文字以上 THEN その欄の tooLong（limit 50）。IF 住所かメッセージが 201 文字以上 THEN その欄の tooLong（limit 200）。
      50 文字ちょうど、200 文字ちょうどは受け付ける。
      見た目の文字数が上限の中でも、符号の数（コードポイント）が上限の文字数の 4 倍（名前 200、住所とメッセージ 800）を超えれば tooLong とする（Q10）。結合する記号を重ねた長い値を保存させないため
    violation: invalidInput。文は、下の「欄ごとの誤りの文」の表のとおり。届け先と注文者で欄の名前を分ける（Q11）
    source: [FR2.11, AC2.2.5, CT4 の limits, mockups の C2, Q10, Q11]
  - id: BR23.2
    statement: 電話番号は、半角の数字とハイフンだけでできていて、数字が 10 個か 11 個のものとする
    category: validation
    applies: OrderInput の recipient.phone、customer.phone
    trigger: 内容の確認に進むときと、確定するとき
    logic: >
      前後の空白を除く。空なら U1 の BR3.1 の required。
      IF 半角の数字（0 から 9）とハイフン（-）のほかの文字を含む THEN badFormat。
      ELSE IF 数字の数が 10 でも 11 でもない THEN badFormat。
      ELSE IF 全体が 21 文字以上 THEN badFormat（Q10）。20 文字までなら、ハイフンの位置と数は見ない（Q2）。
      全角の数字、英字、空白、全角のハイフンを含むものは断る。入力されたとおり、ハイフンを含めて保存する
    violation: invalidInput。文は、下の「欄ごとの誤りの文」の表のとおり（届け先と注文者で分ける）
    source: [FR2.12, AC2.2.4, Q2, Q10, Q11, mockups の C2]
  - id: BR23.3
    statement: メールアドレスは、入力があるときだけ、254 文字までで、@ を 1 つ含み、その前後に 1 文字以上あり、空白を含まないものとする
    category: validation
    applies: OrderInput の customer.email
    trigger: 内容の確認に進むときと、確定するとき
    logic: >
      前後の空白（BR23.6）を除く。IF 空 THEN 確かめない（任意の欄）。
      ELSE IF 見た目の 255 文字以上か、符号の数が 1,016（254 の 4 倍）を超える THEN tooLong（limit 254）。
      ELSE IF @ が 1 つでない、@ の前か後が空、空白（BR23.6 の範囲。全角の空白、NBSP、タブ、改行を含む）か制御の文字（BR23.4）を含む THEN badFormat。
      全角の文字と「.」の有無は見ない（Q3）
    violation: invalidInput。文は「メールアドレスは 254 文字までです」「メールアドレスの形を確かめてください（例：mihon@example.com）」
    source: [FR2.12, AC2.2.7, Q3, mockups の C2]
  - id: BR23.4
    statement: 改行は住所とお届けメッセージだけで受け付け、制御の文字は受け付けない
    category: validation
    applies: OrderInput の文字の欄すべて
    trigger: 内容の確認に進むときと、確定するとき
    logic: >
      確かめる前に、どの欄も改行の形を 1 つにそろえる（CRLF と CR だけの改行を LF に。U1 の `OrderText.normalize` のまま。NFR Design の Q4）。そろえたあとには CR は残らない。
      IF 名前、電話番号、メールアドレスに LF がある THEN badFormat（CR だけの改行を送った場合も、そろえた LF でここに当たる）。
      制御の文字は、Unicode の分類 Cc（U+0000 から U+001F、U+007F から U+009F。タブ、U+0085 を含む）と、行と段落の区切り（Zl の U+2028、Zp の U+2029）とする（Q10）。
      IF どの欄にも、住所とメッセージの LF のほかの制御の文字がある THEN badFormat。
      幅のない文字（分類 Cf。U+200B、U+200D、U+FEFF など）は、文字として受け付ける（Q4）。電話番号とメールアドレスは BR23.2、BR23.3 の badFormat と同じ 1 つの誤りにまとめる。
      ただし、前後の空白を除いたあとで、前後に Zl か Zp が残ることはない（BR23.6 で除くため）
    violation: invalidInput。名前、住所、メッセージの文は、下の「欄ごとの誤りの文」の表のとおり
    source: [NFR7, Q4, Q10, Q11]
  - id: BR23.5
    statement: 入力の誤りは、欄ごとに 1 つ、見つかった欄の分をすべて、画面の上からの順に返す
    category: policy
    applies: checkOrder と placeOrder の invalidInput
    trigger: 誤りが見つかったとき
    logic: >
      1 つの欄で確かめる順は、required、tooLong、badFormat とし、最初に当てはまったものだけを返す。
      欄の順は、届け日、届け先の名前、住所、電話番号、お届けメッセージ、注文者の名前、電話番号、メールアドレスとする。
      お届けメッセージとメールアドレスが空でも誤りにしない。空白だけの欄は空とする（U1 の BR3.1）。
      決まりは Ordering の 1 か所に置き、U8 の電話注文も同じ決まりを使う
    violation: invalidInput。画面は C2 に、入力を残したまま、誤りの一覧と欄の下の文を示す
    source: [FR2.4, AC2.2.2, AC2.2.3, CT1, unit-of-work の U4 の決まり]
  - id: BR23.6
    statement: 前後から除く文字と、空白とみなす文字は、Unicode の White_Space の性質を持つ文字とする
    category: validation
    applies: OrderInput の文字の欄すべてと、画面での確かめ（BR28.1）
    trigger: 内容の確認に進むときと、確定するとき
    logic: >
      White_Space の性質を持つ文字（U+0009 から U+000D、U+0020、U+0085、U+00A0、U+1680、U+2000 から U+200A、U+2028、U+2029、U+202F、U+205F、U+3000）を、前後から除き、空白とみなす。
      U+FEFF と U+200B は White_Space でないので除かない（Cf として受け付ける）。
      Java の `String.strip` と `\s`、JavaScript の `trim` と `\s` は、この範囲と違うので使わない。両方の言語で、この性質を名指しして確かめる（Java は `\p{IsWhite_Space}`、JavaScript は `/\p{White_Space}/u`）。
      除いたあとが空なら、空の欄とする（U1 の BR3.1）。除いた値を数え、確かめ、保存する（U1 の正規化を、この範囲に広げる）
    violation: なし。空なら BR3.1 の required
    source: [NFR7, Q10, U1 の BR3.1]

  - id: BR24.1
    statement: 確定のときは、送り直しを見分けたあとで、入力の値の決まりをすべて確かめ直す
    category: validation
    applies: placeOrder
    trigger: 確定するとき
    logic: >
      U1 の BR4.3 の順に、入力の値の確かめを広げる。同じ submissionKey の受注があれば、ほかの確かめより先にそれを返す（U1 の BR4.1）。
      次に BR23.1 から BR23.5 をすべて確かめ、誤りがあれば invalidInput。続いて届け日、花束、価格と構成の順に確かめる（U1 の BR4.3）。
      届け日の範囲の外は、invalidInput に入れず、deliveryDateOutOfRange だけを返す（CT4）
    violation: 受注を作らない。画面の動きは BR24.3 から BR24.6
    source: [FR2.10, NFR7, Q1, CT4]
  - id: BR24.2
    statement: 確定のときに押さえる行は、受注番号の行、花束、構成の花材の順とする
    category: constraint
    applies: placeOrder
    trigger: 確定するとき
    logic: >
      最初に受注番号の行を押さえ、送り直しを見分ける。花束を押さえ、「出す」の花束なら、その構成の花材を番号の順に 1 行ずつ押さえる。
      在庫と入荷予定の行は押さえない。U3 の RD23 の順番の始めの 3 つと同じで、逆の順に押さえる操作はない。
      U4 で足す確かめは、保存先を読まないので、押さえる行と順番を変えない
    violation: なし
    source: [NFR3, U3 の RD23, U3 の RD24]
  - id: BR24.3
    statement: 確認している間に価格か構成が変わったときは、前と今を示し、今の内容で確定し直せるようにする
    category: policy
    applies: C3
    trigger: placeOrder が quoteChanged を返したとき
    logic: >
      「注文は完了していません」と「確認している間に、花束の内容が変わりました」を示す。
      IF 価格が違う THEN 前の価格と今の価格を示す。IF 構成が違う THEN 前と今の構成を、花材の名前と本数で並べて示す。
      変わっていない方は示さない。C3 の内容を今の内容に変え、今の Quote を見えない欄に入れ、「この内容で注文する」を押せるままにする。
      submissionKey は同じ値を使う。花束の名前だけが変わったときは、U1 の決まりのとおり受け付ける
    violation: なし
    source: [FR2.10, AC2.4.4, CT4, mockups の C3]
  - id: BR24.4
    statement: 確認している間に花束が「出さない」になったか消されたときは、C1 へ進む操作を示す
    category: policy
    applies: C3
    trigger: placeOrder が notOrderable を返したとき
    logic: 「注文は完了していません。この花束は、いま注文できません」と、C1 へ進む操作を示す。「この内容で注文する」は置かない
    violation: なし
    source: [FR2.10, AC2.4.4, mockups の C3]
  - id: BR24.5
    statement: 確認している間に届け日が範囲の外になったときは、ほかの入力を残して届け日を選び直してもらう
    category: policy
    applies: C3、C2
    trigger: placeOrder が deliveryDateOutOfRange を返したとき
    logic: >
      C3 に「注文は完了していません。届け日を選び直してください」と、「届け日を選び直す」を示す。「この内容で注文する」は置かない（BR25.2）。
      押すと、BR25.1 の戻る操作で、届け日のほかの入力をすべて残した C2 を開く。届け日は選ばれていない状態にし、今の選べる範囲と、欄の下に「届け日を選び直してください」を示す。
      操作の場所は届け日の欄に移す。0 時をまたいで、注文日が変わったときに起きる
    violation: なし
    source: [FR2.3, FR2.10, AC2.4.5, mockups の C3]
  - id: BR24.6
    statement: 確定のときに入力の誤りが見つかったときは、誤りを示した C2 に戻す
    category: policy
    applies: C3、C2
    trigger: placeOrder が invalidInput を返したとき
    logic: >
      C2 を、届いた入力を残したまま開き、BR23.5 の誤りの一覧と欄の下の文を示す。submissionKey は同じ値を使う。
      CT4 では、この答えに届け日の範囲の外は入らない。そこで StorefrontUI が、C2 を返す前に、この操作で 1 回読んだ `now` で `getDeliveryRange` を読み、
      IF 届いた届け日が範囲の外 THEN 届け日を選ばれていない状態にし、「届け日を選び直してください」を、誤りの一覧の最初の項目と、届け日の欄の下に示す。
      一覧の見出しの数（「N か所を直してください」）にも数える（Q12）。CT4 の答えは変えない
    violation: なし
    source: [Q1, Q12, NFR7, CT4]

  - id: BR25.1
    statement: 内容の確認から、入力をすべて残したまま入力の画面に戻って直せる
    category: policy
    applies: C3、C2
    trigger: C3 で「入力に戻って直す」か「届け日を選び直す」を押したとき
    logic: >
      戻る操作（editOrder）は、`/order/place` のフォームとは別の、ふつうのフォームで POST `/order/edit` に送る。
      このフォームに `data-replaces-screen` を付けず、全画面用の動きのファイルは送信を横取りしない。画面全体を送り替える（Q8）。
      C3 の見えない欄の入力を送り、受け取る側が、その入力を欄に入れた C2 を返す。届け日の選択も残す。
      submissionKey と花束は同じ値を使う。個人情報はアドレスに載せず、送る本文で渡す（NFR8）。何も保存しない。
      IF 花束がもう「出す」でない THEN C2 に「この花束は、いま注文できません」と、C1 へ進む操作を示す。
      IF 届け日が、この操作で 1 回読んだ `now` の範囲の外 THEN 届け日を選ばれていない状態にし、欄の下と誤りの一覧に「届け日を選び直してください」を示す。
      「届け日を選び直す」（chooseDeliveryDateAgain）は同じ操作で、ボタンの文と、開いた C2 で操作の場所を届け日の欄に移すことだけが違う。
      2 つのボタンは、押したボタンの名前と値（`name="purpose"`。値は `edit` か `chooseDeliveryDate`）で見分ける。ブラウザーは、JavaScript がなくても押したボタンの値を送る。
      知らない値か、値がないときは `edit` とする。この値は操作の場所だけを決め、ほかの動きを変えない（NFR Requirements の Q10）。
      `chooseDeliveryDate` で開いた C2 は、ほかの欄に誤りがあっても、届け日の欄に操作の場所を移す。誤りの一覧は示すが、そこには移さない（BR28.2 の例外）
      直してもう一度確認に進むと、直した欄だけが C3 で変わる
    violation: なし
    source: [FR2.5, AC2.3.2, AC2.3.3, AC2.4.5, Q5, Q8, interaction-spec の「画面の移動」]
  - id: BR25.2
    statement: C3 のボタンは、「この内容で注文する」「入力に戻って直す」の順に置き、どちらかを送っている間は、両方とも押せなくする
    category: policy
    applies: C3
    trigger: C3 を示すときと、ボタンを押したとき
    logic: >
      2 つのボタンを、この順に並べる。届け日が範囲の外で断られた C3 では、「この内容で注文する」を置かず、「届け日を選び直す」だけを置く（BR24.5）。
      C3 の 2 つのフォームを 1 つのまとまり（`data-sending-group`）に入れる。どちらかのフォームを送ったら、全画面用の動きのファイルが、まとまりの中のボタンをすべて押せなくし、押したボタンの文を、その `data-sending` の文に変える。
      文は、「この内容で注文する」が「送信しています…」（U1 のまま）、「入力に戻って直す」と「届け日を選び直す」が「入力の画面を開いています…」。
      `data-sending` のないボタンは、文を変えない（「undefined」と示さない）。
      確定の答えを受け取ったら（画面の入れ替え、断り、結果が分からない、のどれでも）、まとまりのボタンをすべて押せるように戻す。
      ブラウザーの「戻る」で C3 が保存された状態から開かれたとき（pageshow）も、まとまりのボタンを押せるように戻し、文をもとに戻す
    violation: なし
    source: [mockups の C3, Q8, U1 の BR4.1]
  - id: BR25.3
    statement: 入力の画面に戻れなかったときは、C3 のまま、もう一度試すように示す
    category: policy
    applies: C3
    trigger: 戻る操作（editOrder）の答えが故障の知らせだったときと、答えがないとき
    logic: >
      受け取る側が花束を読めないなどで C2 を作れなかったときは、届いた入力のままの C3 を返し、
      「入力の画面を開けませんでした。もう一度お試しください」と、記録と結び付ける番号を示す。C3 の内容、見えない欄、submissionKey は残し、2 つのボタンを押せるようにする。
      「注文は完了していません」とは示さない（確定を押していないため）。
      答えがないときは、画面全体の送り替えなので、ブラウザーの表示に任せる。何も保存しない操作なので、押し直しても受注はできない（BR26.3 と同じ扱い）。
      記録には、操作の名前と原因だけを入れる（BR28.3）
    violation: なし
    source: [NFR11, Q8, BR26.3]

  - id: BR26.1
    statement: 受注を保存できなかったときは、完了していないことと、入力が残っていることを示す
    category: policy
    applies: C3
    trigger: placeOrder の答えが故障の知らせだったとき
    logic: >
      「注文は完了していません。注文を送れませんでした。入力した内容は残っています。もう一度お試しください」と、記録と結び付ける番号を示す。
      C3 の内容、見えない欄の入力、submissionKey をそのまま残し、「この内容で注文する」をもう一度押せるようにする
    violation: なし
    source: [AC2.4.6, NFR11, Q6, mockups の C3]
  - id: BR26.2
    statement: 送った結果が分からないときは、完了していないとは言わず、同じ注文として送り直せるようにする
    category: policy
    applies: C3
    trigger: 確定を押してから 10 秒たっても答えがないとき、つながらないとき、答えが読めないとき
    logic: >
      「結果を確かめられませんでした。もう一度「この内容で注文する」を押してください。注文が重なることはありません」と示す（U1 のまま）。
      同じ submissionKey で送り直すので、届いていれば同じ受注番号の C4 が示され、届いていなければ新しく 1 件できる（U1 の BR4.1）。
      受け取る側からの故障の答えのときだけを BR26.1 とし、ほかはすべてこの決まりにする（Q6）
    violation: なし
    source: [FR2.9, AC2.4.2, Q6, interaction-spec の「注文の確定」]
  - id: BR26.3
    statement: 内容の確認に進めなかったときは、入力を残して、もう一度試すように示す
    category: policy
    applies: C2
    trigger: checkOrder の答えが故障の知らせだったとき
    logic: >
      「確認に進めませんでした。もう一度お試しください」と、記録と結び付ける番号を示し、入力を欄に残す（U1 のまま）。
      何も保存しない操作なので、もう一度押してよい。確認に進む操作は画面全体を送り替えるので、答えがないときはブラウザーの表示に任せる
    violation: なし
    source: [NFR11, U1 の code-summary の段階 3]

  - id: BR27.1
    statement: 「出す」の花束が 1 つもないときは、注文できる花束がないことを示す
    category: policy
    applies: C1
    trigger: 商品一覧を開いたとき
    logic: 読み込めて、「出す」の花束が 0 件なら「いま注文できる花束はありません」と示す。読み込めなかったとき（BR27.2）とは別の表示にする
    violation: なし
    source: [FR2.1, AC2.1.2, mockups の C1]
  - id: BR27.2
    statement: 花束を読み込めなかったときは、読み込み直す操作を示す
    category: policy
    applies: C1
    trigger: 商品一覧の読み込みが故障の知らせになったとき
    logic: 「花束を読み込めませんでした。もう一度お試しください」と、記録と結び付ける番号と、「もう一度読み込む」を示す。花束が 0 件とは示さない。記録を残す
    violation: なし
    source: [NFR11, mockups の C1]
  - id: BR27.3
    statement: 注文できない花束の注文の画面を開いたときは、C1 へ進む操作を示す
    category: policy
    applies: C2
    trigger: C2 を開いたときと、確認に進んだとき（checkOrder が notOrderable）
    logic: 花束がないか「出さない」なら、「この花束は、いま注文できません」と、C1 へ進む操作を示す。番号の形が正しくないときも同じにする
    violation: なし
    source: [FR2.10, mockups の C2]

  - id: BR28.1
    statement: 画面でも、受け取る側と同じ決まりで入力を確かめる
    category: validation
    applies: C2
    trigger: 「内容を確認する」を押したときと、誤りを示した欄を離れたとき
    logic: >
      StorefrontUI は、C2 を作るときに、CT4 の `getInputRules`（U4 で足す。Q9）で Ordering の決まりを読み、C2 の欄の属性として書き出す。
      渡すもの（属性で受け取る値）は、欄ごとに次のとおり。`data-rule-required`（必須かどうか）、`data-rule-max-length`（見た目の文字数の上限）、
      `data-rule-max-code-points`（符号の数の上限）、`data-rule-format`（`none`、`phone`、`email` の値の名前）、`data-rule-multiline`（LF を受け付けるか）、
      電話番号の欄だけ `data-rule-digits`（10 と 11）と `data-rule-max-length`（20）。誤りの文も、欄ごとに `data-message-required`、`data-message-too-long`、`data-message-bad-format` として書き出す（文は StorefrontUI が持つ。下の表）。
      全画面用の動きのファイルが持ってよいのは、確かめの手順だけとする。前後の空白を除く（BR23.6 の White_Space を `/\p{White_Space}/u` で）、CRLF を LF にそろえる、
      見た目の 1 文字を `Intl.Segmenter`（granularity は grapheme）で数え、符号の数を数える、制御の文字を `/[\p{Cc}\p{Zl}\p{Zp}]/u` で探す、
      format の名前ごとの手順（phone は数字とハイフンのほかの文字がないことと数字の数、email は @ が 1 つと前後が空でないことと空白がないこと）、BR23.5 の順で 1 つの欄に 1 つの誤りを選ぶ。
      数字、上限、文、欄の順は属性と画面の並びから読み、ファイルに書かない。正規表現を属性で渡さない（言語で意味が違うため）。
      「内容を確認する」を押したときと、誤りを示した欄を離れたときに確かめ、誤りがあれば送らない。欄の上限（maxlength）で入力を切らない。
      受け取る側は、画面で確かめた値も、いつも確かめ直す（U1 の BR9.4）。JavaScript が動かなくても、受け取る側の確かめで同じ文が出る。
      画面と受け取る側が同じであることは、1 つの入力の例の表（試験用の資料のファイル。欄、入力、誤りの種類、文）を、Ordering の試験と、画面の確かめの試験（ブラウザーで全画面用の動きのファイルを動かす）の両方で読み、同じ答えになることで確かめる。
      表には、境目の値（50 と 51 文字、20 と 21 文字の電話番号、10 と 12 個の数字）、全角の空白と NBSP だけの欄、前後の NBSP、U+FEFF、U+200B、U+2028、タブ、
      絵文字の合わせ字と国旗（1 文字）、結合する記号を重ねた文字、@ が 2 つのメールアドレスを入れる
    violation: なし
    source: [NFR7, Q7, Q9, Q10, interaction-spec の「共通の動き」]
  - id: BR28.2
    statement: 誤りは、画面の先頭の一覧と、欄のすぐ下の両方に、同じ文で示す
    category: policy
    applies: C2
    trigger: 誤りを示すとき
    logic: >
      画面の先頭に「N か所を直してください」と、誤りの欄へ進む一覧を、画面の上からの順に示し、そこに操作の場所を移す。
      ただし、「届け日を選び直す」で開いた C2 では、届け日の欄に操作の場所を移す（BR25.1）。
      欄のすぐ下に同じ文を示し、読み上げで欄と結び付ける。誤りの文に、入力された値を入れない。入力は消さない
    violation: なし
    source: [AC2.2.3, AC2.2.4, AC2.2.5, AC2.2.7, interaction-spec の「誤りの一覧」, NFR9]
  - id: BR28.3
    statement: 足した入力と誤りの表示でも、個人情報をアドレスと記録に出さず、文字は文字として示す
    category: constraint
    applies: C2、C3、C4 と、Ordering の記録
    trigger: 入力を受け取り、示し、記録するとき
    logic: >
      U1 の BR9.1 と BR9.4 を、U4 で足した欄、誤り、戻る操作にも当てはめる。
      戻る操作と届け日の選び直しは、送る本文で入力を渡し、アドレスに載せない。
      故障と断りと時間の記録に入れてよいのは、個人情報を含まない値だけとする。操作の名前、原因、断りの種類、花束の番号、受注番号、かかった時間、送り直しの印、違ったことの印がこれに当たる。
      花束の番号は、見えない欄で届いた文字なので、花束の番号の決まった形（UUID の正規の形）に合うときだけそのまま書き、合わないときは「読めない」の印（`unreadable`）を書く（NFR Design の Q8）。送り直しの印は、placeOrder の答えの `resent` から書く（Q7）。
      欄の値、誤りの文、submissionKey は入れない（submissionKey は、知っていれば受注を開ける値のため）。
      入力された記号は、命令として動かさず、そのままの文字で示す
    violation: なし
    source: [NFR7, NFR8, unit-of-work の U4 の決まり]
```

## 欄ごとの誤りの文

誤りの文の正本です（Q11）。届け先と注文者で、文の始めの欄の名前を分けます。画面の先頭の一覧と欄の下に、同じ文を示します（BR28.2）。StorefrontUI がこの文を持ち、C2 の欄の `data-message-*` 属性にも書き出します（BR28.1）。

| 欄 | required | tooLong | badFormat |
| :--- | :--- | :--- | :--- |
| 届け日 | 「届け日を選んでください」（U1） | — | — |
| 届け先のお名前 | 「届け先のお名前を入力してください」（U1） | 「届け先のお名前は 50 文字までです」 | 「届け先のお名前に使えない文字が入っています」 |
| 届け先の住所 | 「届け先の住所を入力してください」（U1） | 「届け先の住所は 200 文字までです」 | 「届け先の住所に使えない文字が入っています」 |
| 届け先の電話番号 | 「届け先の電話番号を入力してください」（U1） | — | 「届け先の電話番号は、半角の数字とハイフンで、10 桁か 11 桁の番号を入力してください（例：000-0000-0000）」 |
| お届けメッセージ | —（任意） | 「お届けメッセージは 200 文字までです」 | 「お届けメッセージに使えない文字が入っています」 |
| ご注文者のお名前 | 「ご注文者のお名前を入力してください」（U1） | 「ご注文者のお名前は 50 文字までです」 | 「ご注文者のお名前に使えない文字が入っています」 |
| ご注文者の電話番号 | 「ご注文者の電話番号を入力してください」（U1） | — | 「ご注文者の電話番号は、半角の数字とハイフンで、10 桁か 11 桁の番号を入力してください（例：000-0000-0000）」 |
| メールアドレス | —（任意） | 「メールアドレスは 254 文字までです」 | 「メールアドレスの形を確かめてください（例：mihon@example.com）」 |

届け日のほかの文は、範囲の外（checkOrder の outOfRange）が「届け日は、（範囲）までの日を選んでください」（U1）、確定や戻る操作で範囲の外になったときが「届け日を選び直してください」（BR24.5、BR24.6、BR25.1）です。符号の数の上限を超えたときも、tooLong の文を示します。電話番号の 21 文字以上は、badFormat の文を示します。

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 入力の値 | BR23.1 から BR23.6 | 文字数、電話番号、メールアドレス、改行と制御の文字、誤りの返し方、空白の範囲 |
| 確定の確かめ直し | BR24.1 から BR24.6 | 確かめる順番、押さえる行、価格と構成の違い、「出さない」、届け日の範囲、確定のときの入力の誤り |
| 戻って直す | BR25.1 から BR25.3 | C3 から C2 へ入力を残して戻る、ボタンの順と送っている間、戻れなかったとき |
| 送れなかったとき | BR26.1 から BR26.3 | 保存できなかった、結果が分からない、確認に進めなかった |
| 商品一覧と入口 | BR27.1 から BR27.3 | 花束がない、読み込めない、注文できない花束 |
| 画面での確かめ | BR28.1 から BR28.3 | 画面と受け取る側の同じ確かめ、誤りの示し方、個人情報 |
