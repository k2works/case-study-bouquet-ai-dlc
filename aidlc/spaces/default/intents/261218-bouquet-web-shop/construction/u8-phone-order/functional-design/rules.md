# 業務の決まり：U8 電話注文

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U8 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR6、[ストーリー](../../../inception/user-stories/stories.md)（stories）の US6.1 と US2.2、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4 と CT5、[画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）の S2 と S7、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

U1 の BR3.1 から BR4.7 と BR9.1 から BR9.4、U4 の BR23.1 から BR28.3、U5 の BR29.1 から BR32.2、U7 のログインの決まりは、そのまま続きます。番号は U7 の BR37 の続きです。`source` の Q1 から Q13 は質問の回答です。

## Rules

```yaml
rules:
  - id: BR38.1
    statement: S7 の入力の欄、受け付ける値と受け付けない値、欄ごとの誤りの文は、WEB の C2 と同じにする
    category: validation
    applies: S7 の入力の画面と、StaffUI の受け付け
    trigger: S7 を開くとき、内容の確認に進むとき、受け付けるとき
    logic: >
      決まりは Ordering の 1 か所（U4 の BR23.1 から BR23.6）のまま使い、U8 では足さない。
      StaffUI は、C2 と同じく CT4 の `getInputRules` を読み、S7 の欄の属性（`data-rule-*`）として書き出す（U4 の BR28.1）。
      欄ごとの誤りの文は、U4 の rules.md の「欄ごとの誤りの文」の表と同じ文にし、StaffUI が持つ（StaffUI は StorefrontUI に頼れないため。Q1）。
      受け取る側の確かめは、Ordering の checkOrder と placeOrder が行う。画面で確かめた値も、いつも確かめ直す（U1 の BR9.4）。
      同じであることは、U4 の入力の例の表（試験用の資料のファイル）を、S7 の受け付けと C2 の受け付けの両方に通し、進めるかどうか、誤りの種類、文が同じになることで確かめる。
      表には、AC2.2.2 から AC2.2.5、AC2.2.7 の値（10 桁と 11 桁、9 桁と 12 桁の電話番号、英字と全角の数字、50 と 51 文字の名前、200 と 201 文字の住所とメッセージ、254 と 255 文字のメールアドレス、@ のないもの、@ が 2 つのもの、@ の前か後が空のもの、空白を含むもの）が入っている。
      あわせて、S7 の欄に書き出した `data-rule-*`（required、max-length、max-code-points、format、multiline、電話番号の digits）と `data-message-*`（required、too-long、bad-format）が、欄ごとに、`getInputRules` の答えと C2 の欄の同じ属性に一致することも確かめる（C2 の今の試験 `EntryRulesTest.writesRulesOnFields` と同じ確かめを S7 にも当て、2 つの画面の属性を比べる）。
      画面では属性の文が先に出るので、受け付けの答えだけでなく、属性も比べないと、StaffUI に写した文や決まりのずれに気づけないため（見直しの R-04）
    violation: invalidInput。S7 の入力の画面に、入力を残したまま、誤りの一覧と欄の下の文を示す（BR38.3）
    source: [FR6.1, AC6.1.4, NFR7, CT4 の getInputRules, unit-of-work の U8 の決まり, Q1]
  - id: BR38.2
    statement: 花束は、「出す」の花束だけから 1 つ選び、選ばなければ受け付けない
    category: validation
    applies: PhoneOrderInput の bouquetId
    trigger: S7 を開くとき、内容の確認に進むとき、受け付けるとき
    logic: >
      S7 の最初の欄を花束の選択欄にする。「出す」の花束だけを、C1 と同じ並び（U4 の C1 の並び）で、「名前（税込 価格）」の形で並べる。最初は「選んでください」を選んだ状態にする。
      IF 選ばれていない、または花束の番号が決まった形（UUID の正規の形）でない THEN 「花束を選んでください」を、誤りの一覧の最初と欄の下に示す。ほかの欄の誤りも、続けて示す。
      この確かめは、StaffUI が checkOrder を呼ぶ前に行う。花束が選ばれていないときも、ほかの欄の誤りを示すために checkOrder を呼び、答えを次のように読む。
      invalidInput なら、「花束を選んでください」を一覧の最初に置き、届いた誤りを続ける。notOrderable なら、「花束を選んでください」だけを示す（ほかの欄に誤りはない）。ok は返らない。
      選ばれていない花束に「この花束は、いま注文できません」は示さない（checkOrder は、ほかの欄に誤りがなく花束が空だと notOrderable を返すため。見直しの R-05）。
      花束が選ばれていないときは placeOrder を呼ばない（確認の画面に進めないため）。
      IF checkOrder か placeOrder が notOrderable THEN 花束を選ばれていない状態にし、ほかの入力を残して「この花束は、いま注文できません。別の花束を選んでください」を、誤りの一覧の最初と欄の下に示す。並びは、その操作で読み直した「出す」の花束にする。
      確認の画面から入力の画面に戻るときも、選んだ花束を残す
    violation: 内容の確認に進まない。受注を作らない
    source: [FR6.1, mockups の S7, Q6]
  - id: BR38.3
    statement: S7 の誤りは、画面の先頭の一覧と、欄のすぐ下の両方に、同じ文で、画面の上からの順に示す
    category: policy
    applies: S7 の入力の画面
    trigger: 誤りを示すとき
    logic: >
      欄の順は、花束、届け日、届け先の名前、住所、電話番号、お届けメッセージ、注文者の名前、電話番号、メールアドレスとする。1 つの欄に示す誤りは 1 つ（U4 の BR23.5）。
      画面の先頭に「N か所を直してください」と、誤りの欄へ進む一覧を示し、そこに操作の場所を移す。届け日を選び直すときは、届け日の欄に移す（U4 の BR25.1 と同じ）。
      欄のすぐ下に同じ文を示し、読み上げで欄と結び付ける。誤りの文に、入力された値を入れない。入力は消さない
    violation: なし
    source: [AC6.1.3, AC2.2.3, interaction-spec の「誤りの一覧」, NFR9, U4 の BR28.2]
  - id: BR38.4
    statement: 届け日の選べる範囲は WEB と同じにし、範囲の外の日では受け付けない
    category: validation
    applies: PhoneOrderInput の order.deliveryDate
    trigger: S7 を開くとき、内容の確認に進むとき、受け付けるとき
    logic: >
      選べる範囲は、CT4 の `getDeliveryRange` に、その操作で 1 回読んだ `now` を渡して決める（U1 の BR3.2、BR9.3）。S7 の届け日の欄には、C2 と同じく範囲の中の日だけを並べ、範囲を文で示す。
      IF 届いた届け日が範囲の外（checkOrder の outOfRange）THEN 受け付けず、「届け日は、12/22 から 1/18 までの日を選んでください」の形（最初の日と最後の日を「M/d」で示す。C2 と同じ文）を示す。
      IF 確定のときに範囲の外（placeOrder の deliveryDateOutOfRange。確認している間に 0 時をまたいだとき）THEN BR39.5 のとおり、届け日を選び直してもらう
    violation: deliveryDateOutOfRange か、checkOrder の invalidInput の outOfRange。受注を作らない
    source: [FR6.1, AC6.1.3, CT4, U1 の BR3.2]
  - id: BR38.5
    statement: 画面でも、受け取る側と同じ決まりで入力を確かめる
    category: validation
    applies: S7 の入力の画面
    trigger: 「内容を確認する」を押したときと、誤りを示した欄を離れたとき
    logic: >
      U4 の BR28.1 を S7 にも当てはめる。全画面用の動きのファイルは、欄の属性（`data-rule-*`、`data-message-*`）だけを読んで確かめ、S7 のための手順を持たない。
      花束の選択欄は `data-rule-required` と `data-message-required`（「花束を選んでください」）だけを持つ。
      JavaScript が動かなくても、受け取る側の確かめで同じ文が出る
    violation: なし
    source: [NFR7, U4 の BR28.1, Q1]

  - id: BR39.1
    statement: 内容の確認に進むと、C3 と同じ内容の確認の画面を示し、受け付けるか、入力に戻って直すかを選べるようにする
    category: policy
    applies: S7 の確認の画面
    trigger: 「内容を確認する」を押して、checkOrder が ok を返したとき
    logic: >
      花束、価格（税込）、届け日（曜日付き）、届け先の名前、住所、電話番号、お届けメッセージ、注文者の名前、電話番号、メールアドレスを示す。空の任意の欄は「なし」と示す（C3 と同じ）。
      ボタンは「この内容で受け付ける」「入力に戻って直す」の順に置く。どちらかを送っている間は、両方とも押せなくし、押したボタンの文を「送信しています…」か「入力の画面を開いています…」に変える（U4 の BR25.2 と同じ）。
      「入力に戻って直す」は、入力と submissionKey と選んだ花束を残した S7 の入力の画面を返す。何も保存しない（U4 の BR25.1 と同じ。アドレスに個人情報を載せず、送る本文で渡す）
    violation: なし
    source: [mockups の S7, Q12, U4 の BR25.1, U4 の BR25.2]
  - id: BR39.2
    statement: 送り直しても、電話の受注は 1 件だけにする
    category: constraint
    applies: PhoneOrderInput の submissionKey
    trigger: S7 の入力の画面を開いたときと、受け付けるとき
    logic: >
      StaffUI は、S7 の入力の画面を新しく開いたときに、推測できない submissionKey を 1 つ作る（StorefrontUI と同じ作り方。CT4）。
      確認の画面、入力に戻る操作、断られたあとの送り直し、結果が分からないときの送り直しで、同じ値を使う。
      作り方は StorefrontUI の `SubmissionKeys` と同じで、安全な乱数の 16 バイトを 16 進の小文字 32 桁にする。
      StaffUI は、checkOrder、入力に戻る操作、placeOrder の前に、届いた submissionKey が 16 進の小文字 32 桁（`[0-9a-f]{32}`）かを確かめる。
      IF 形が違う（空、欠けている、長さが違う、ほかの文字を含む）THEN Ordering を呼ばず、HTTP の状態 400 を返し、記録には操作の名前と欄の名前（`submissionKey`）だけを書く。値は書かない（C2 の `SubmissionKeyCheck` と同じ扱い。見直しの R-03）。
      Ordering の placeOrder は submissionKey の中身を確かめないので、この確かめがないと、空の値で受け付けた受注が、次の空の値の送りの「送り直し」とみなされ、新しい電話の注文ができなくなるため。
      Ordering は、同じ submissionKey の受注があれば、新しい受注を作らず、その受注を `resent` として返す（U1 の BR4.1、CT4）。
      受け付けて S2 に移ったあとに、もう一度「電話の注文を入力する」を押すと、新しい submissionKey で別の注文になる
    violation: 形が違えば 400。受注を作らない
    source: [unit-of-work の U8 の決まり, CT4 の submissionKey, U1 の BR4.1, review-01 の R-03]
  - id: BR39.3
    statement: 受け付けるときは、CT4 の placeOrder に channel の phone を渡し、WEB と同じ確かめをする
    category: validation
    applies: StaffUI の受け付けと、Ordering の placeOrder
    trigger: 「この内容で受け付ける」を押したとき
    logic: >
      StaffUI は、PhoneOrderInput の OrderInput、Quote、submissionKey、channel の `phone`、その操作で 1 回読んだ `now` を、placeOrder に渡す。
      Ordering は、U4 の BR24.1 の順（送り直しの見分け、入力の値、届け日、花束、価格と構成）で確かめ、U4 の BR24.2 の順に行を押さえる。channel によって確かめも押さえる行も変えない。
      channel の値は、StaffUI が固定で渡す。画面の欄や送る本文からは受け取らない
    violation: invalidInput、notOrderable、deliveryDateOutOfRange、quoteChanged。受注を作らない
    source: [FR6.1, FR6.2, CT4 の placeOrder, U4 の BR24.1, U4 の BR24.2]
  - id: BR39.4
    statement: 受け付けたら S2 に移り、受け付けた受注を選んだ状態で、受注番号の知らせを示す
    category: policy
    applies: S7 の確認の画面、S2
    trigger: placeOrder が placed を返したとき
    logic: >
      受け付けの答えは、S2 のアドレスへの移動にする（送り直しで「戻る」を押しても、同じ受注をもう一度送らないため。アドレスに入れるのは PhoneOrderOutcome だけで、名前は `order`（受注番号）、`phoneOrder`（`placed` か `resent`）、`differs`（違うときだけ `yes`））。
      S2 は「今日以降」の範囲、届け日と出荷日は「すべて」、受け付けた受注を選んだ状態で開き、内容を一覧の下に示す（U5 の W37）。
      一覧と内容を読めて、channel が phone なら、知らせの場所に「電話の注文 A-0014 を受け付けました」を示し、そこに操作の場所を移す。
      IF resent で、differsFromAccepted がはい THEN 「先に送った内容で、受け付けています。直した内容は入っていません」を続けて示す（受け付けた花束と届け日は、内容の場所で読める）。
      IF 一覧を読めない（U5 の BR32.1）THEN 受注番号が決まった形（「A-」と 4 桁以上の数字）なら、S2 の見出しのすぐ下、U5 の BR32.1 の文と番号の前に、「電話の注文 A-0014 は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください」を示し、そこに操作の場所を移す（Q14）。
      IF 一覧は読めて、内容を読めない THEN 一覧の知らせの場所に同じ文を示し、内容の場所には U5 の BR32.1 の文と番号を示す（Q14）。
      この 2 つは channel を確かめられないので、「受け付けました」ではなく「受け付けています」とする。受注番号の形が違えば、何も足さず U5 の動きのままにする。
      IF 読めたうえで、その受注番号の受注が見つからない、または channel が web THEN 知らせを示さず、U5 の動きのままにする（アドレスを書き換えて別の文を出させないため）。
      知らせの要素には `data-drop-address-values="phoneOrder differs"` を付け、全画面用の動きのファイルが、知らせを示したあとに `history.replaceState` で、アドレスからこの 2 つの値だけを除く。`order` は残すので、読み直すとその受注を選んだ S2 になり、知らせは出ない（Q16）。
      JavaScript が動かないときは、読み直すと同じ知らせがもう一度出る。同じ受注のことなので、受注は増えない。
      範囲、絞り込み、ページを変えたときも、アドレスに 2 つの値を入れないので、知らせは出ない
    violation: なし
    source: [AC6.1.1, mockups の S7, Q5, Q8, Q14, Q16, U5 の BR30.2, U5 の BR32.1, review-01 の R-01, review-01 の R-02]
  - id: BR39.5
    statement: 確認している間に価格、構成、花束、届け日が変わったときは、U4 と同じ扱いで、文の言葉をスタッフの操作に合わせる
    category: policy
    applies: S7 の確認の画面
    trigger: placeOrder が quoteChanged、notOrderable、deliveryDateOutOfRange、invalidInput を返したとき
    logic: >
      quoteChanged：「受け付けは完了していません。確認している間に、花束の内容が変わりました」と、変わった価格か構成の前と今を示し、今の内容で「この内容で受け付ける」を押せるままにする（U4 の BR24.3）。
      notOrderable：BR38.2 のとおり、花束を選び直してもらう。
      deliveryDateOutOfRange：「受け付けは完了していません。届け日を選び直してください」と「届け日を選び直す」を示し、「この内容で受け付ける」は置かない。押すと、届け日のほかの入力を残した入力の画面を、届け日を選ばれていない状態で開く（U4 の BR24.5）。
      invalidInput：入力を残した入力の画面に、誤りを示して戻す。届け日が範囲の外なら、「届け日を選び直してください」を一覧の最初と届け日の欄の下に示す（U4 の BR24.6）。
      どの場合も submissionKey は同じ値を使う
    violation: なし
    source: [FR6.1, AC6.1.3, CT4, Q8, U4 の BR24.3 から BR24.6]
  - id: BR39.6
    statement: 受け付けられなかったときと、結果が分からないときは、U4 と同じ扱いで、入力を残す
    category: policy
    applies: S7 の入力の画面と確認の画面
    trigger: checkOrder、placeOrder、入力に戻る操作が故障の知らせになったとき、または答えがないとき
    logic: >
      placeOrder が故障の知らせ：「受け付けは完了していません。受注を送れませんでした。入力した内容は残っています。もう一度お試しください」と、記録と結び付ける番号を示す。確認の画面の内容、見えない欄、submissionKey を残す（U4 の BR26.1）。
      10 秒たっても答えがない、つながらない、答えが読めない：「結果を確かめられませんでした。もう一度「この内容で受け付ける」を押してください。受注が重なることはありません」と示す（U4 の BR26.2）。
      checkOrder が故障の知らせ：「確認に進めませんでした。もう一度お試しください」と番号を示し、入力を残す（U4 の BR26.3）。
      入力に戻る操作が故障の知らせ：「入力の画面を開けませんでした。もう一度お試しください」と番号を示し、確認の画面のままにする（U4 の BR25.3）。
      「出す」の花束を読めず S7 を開けない：「花束を読み込めませんでした。もう一度お試しください」と番号を示す。花束が 0 件とは示さない（U4 の BR27.2 と同じ）
    violation: なし
    source: [NFR11, Q8, U4 の BR25.3, U4 の BR26.1 から BR26.3, U4 の BR27.2]
  - id: BR39.7
    statement: 「出す」の花束が 1 つもないときは、電話の注文を入力できないことと、次にすることを示す
    category: policy
    applies: S7 の入力の画面
    trigger: S7 を開いたとき
    logic: >
      読み込めて、「出す」の花束が 0 件なら、欄を示さず、「いま注文できる花束はありません」と「花束を出すには、花束の画面で「出す」にしてください」と、S6 へ進むリンクを示す。
      読み込めなかったとき（BR39.6）とは別の表示にする
    violation: なし
    source: [FR6.1, Q6, U4 の BR27.1]
  - id: BR39.8
    statement: 同じ電話の注文を 2 件作らないよう、受け付けたかどうか分からないときの進め方を示す
    category: policy
    applies: S7 の入力の画面と確認の画面、S2
    trigger: S7 を開くときと、受け付けの答えを受け取ったとき
    logic: >
      受け付けたら、S2 は、一覧か内容を読めなくても受注番号を示す（BR39.4、Q14）。
      受け付けの答えが分からないときは、確認の画面に残り、同じ submissionKey で押し直してもらう。ブラウザーの「戻る」で確認の画面に戻って押し直しても、同じ受注番号が返る（BR39.2、BR39.6）。
      S7 の入力の画面の先頭に「受け付けたかどうか分からないときは、新しく入力する前に、受注一覧で受注番号を確かめてください」を示す。
      新しく「電話の注文を入力する」を押したときは、新しい submissionKey になり、同じ内容でも別の受注になる。同じ届け先に同じ花束を 2 つ頼む電話もあるので、内容で同じ注文とはみなさない（Q15）
    violation: なし
    source: [unit-of-work の U8 の決まり, Q15, review-01 の R-01]

  - id: BR40.1
    statement: S7 から受け付けた受注の channel は phone とし、あとから変えない
    category: constraint
    applies: Order の channel
    trigger: 受注を作るとき
    logic: >
      S7 から受け付けた受注は phone、C3 から受け付けた受注は web とする。受注を作ったあとに channel を変える操作はない。
      送り直しで先の受注を返すときは、先の受注の channel のまま返す
    violation: なし
    source: [FR6.2, CT4 の channel, U1 の entities の Order]
  - id: BR40.2
    statement: 電話の受注は、WEB の受注と同じように、受注一覧と在庫推移に入る
    category: derivation
    applies: Order、RequiredMaterial、InventoryProjection
    trigger: 電話の受注を作ったあと、S2 と S3 を開くか開き直したとき
    logic: >
      必要な花材は、WEB と同じく、受け付けたときの花束の構成から作り、出荷日（届け日の前日）の出庫予定に入る（U1 の BR3.3、BR4.5、BR5.2、BR7.1 のまま）。
      受注一覧の範囲、並び、絞り込み、50 件ずつの表示は、channel を見ない（U5 の BR29.1 から BR29.5 のまま）。
      例（AC6.1.2）：今日が 12/19、バラ（赤）5 本の花束を届け日 12/22 で電話で受け付けると、12/21 のバラ（赤）の出庫予定が 5 本増える。開いたままの S3 は自動では変わらず、開き直すと変わる（interaction-spec の「新しい受注の反映」）
    violation: なし
    source: [FR6.2, AC6.1.2, U1 の BR3.3, U1 の BR4.5, U1 の BR5.2, U1 の BR7.1]
  - id: BR40.3
    statement: 電話の受注には、一覧と内容の目印の欄に「電話」と示す
    category: policy
    applies: S2 の一覧の目印の列と、受注 1 件の内容
    trigger: 一覧と内容を示すとき
    logic: >
      channel が phone なら「電話」と文字で示す。色は design-system-mapping の「知らせ」（文字 `#1d4f7c`、背景 `#e8f1f9`）とし、色だけで見分けさせない。
      channel が web なら、今のとおり空にする（U5 の BR31.5）。
      U9 の「取り消し」と並ぶときは、「電話」を先に置き、読点で区切る（「電話、取り消し」）。
      読み上げでも「電話」と読まれるよう、文字を画像や記号にしない
    violation: なし
    source: [FR6.2, AC6.1.1, mockups の S2, design-system-mapping, U5 の BR31.5, Q4]

  - id: BR41.1
    statement: S2 に「電話の注文を入力する」のボタンを置き、押すと S7 を開く
    category: policy
    applies: S2、S7
    trigger: S2 を示すとき
    logic: >
      S2 の見出しのそばに「電話の注文を入力する」を置く。一覧を読めないとき（U5 の BR32.1）も置く（電話の注文は一覧を読めなくても受けられるため）。
      押すと、新しい submissionKey で S7 の入力の画面を開く（BR39.2）。S7 の「受注一覧に戻る」で S2 に戻る。
      ログインしていない人が S7 のアドレスを開くと、S7 を示さず、ログインの画面に移す（U7 の入り口のまま）
    violation: なし
    source: [unit-of-work の U8, mockups の S2, mockups の S7, interaction-spec の「画面の移動」]
  - id: BR41.2
    statement: S7 の言葉は、得意先の画面と同じ「受け付ける」を使い、「登録」を使わない
    category: policy
    applies: S2 のボタン、S7 の見出し、ボタン、知らせ
    trigger: 文を示すとき
    logic: >
      S2 のボタンと S7 の見出しは「電話の注文を入力する」、確認の画面の見出しは「電話の注文の内容を確かめる」、確定のボタンは「この内容で受け付ける」、戻るボタンは「入力に戻って直す」、
      S2 の知らせは「電話の注文 A-0014 を受け付けました」とする。言葉の決まり（design-system-mapping）の「登録・更新・削除の使い分け」をしない。
      画面の設計の見本の「電話注文の登録」「登録しました」は、この文に替える（functional-spec.md の「承認済みの文書に合わせて直したこと」）
    violation: なし
    source: [design-system-mapping の「言葉の決まり」, mockups の見直しの R-06, Q2]
  - id: BR41.3
    statement: S7 に、支払いの案内の文を示す
    category: policy
    applies: S7 の入力の画面と確認の画面
    trigger: S7 を示すとき
    logic: >
      「お支払い方法は、電話でご案内ください」を、お届けメッセージの欄のあとに示す（画面の設計の見本のまま）。スタッフへの案内の文で、保存も確かめもしない。
      カード情報の欄、花束や届け先を 2 つ以上入れる欄は置かない（AC2.2.6 と同じ）
    violation: なし
    source: [mockups の S7, mockups の見直しの R-06, AC2.2.6, Q3]
  - id: BR41.4
    statement: S7 で入力があるときに、ほかの画面へ移ろうとすると、保存していない入力があることを確かめる
    category: policy
    applies: S7 の入力の画面と確認の画面
    trigger: メニュー、「受注一覧に戻る」、ログアウトで移ろうとしたとき
    logic: >
      どれかの欄に入力があるか、花束を選んでいるときは、U2 の確認の窓（「保存していない入力があります」「移ると、入力した内容は消えます」、ボタンは「この画面に残る」「保存せずに移る」）を示す。
      確認の画面は、入力があるとみなす。「内容を確認する」「この内容で受け付ける」「入力に戻って直す」「届け日を選び直す」では確かめない。
      30 分操作がなくて移るときは、U7 のとおり確かめずに移り、入力は残らない
    violation: なし
    source: [interaction-spec の「保存していない入力」, unit-of-work-story-map, Q9]
  - id: BR41.5
    statement: S7 は、ほかのスタッフ用の画面と同じ幅の決まりで使えるようにする
    category: policy
    applies: S7
    trigger: S7 を示すとき
    logic: >
      1,280 ピクセルから横に動かさずに使える。768 から 1,279 ピクセルでも、欄を縦 1 列に並べて、横に動かさずに使える。767 ピクセルまでは、読めて操作できればよい。
      200% に拡大したときは、狭い幅の並びに切り替わる。accessibility-checklist の A-02、M-04、M-08、M-11、M-16 を当てはめる
    violation: なし
    source: [unit-of-work の共通の決まり, accessibility-checklist, Q13]

  - id: BR42.1
    statement: 受け付けの記録に、どの経路の受注かを入れ、個人情報を入れない
    category: constraint
    applies: Ordering の記録（`op=placeOrder` の行）
    trigger: 受け付け、断り、故障、時間を記録するとき
    logic: >
      placeOrder の記録の行に `channel=web` か `channel=phone` を足す。WEB の行にも付ける。
      ほかに入れてよいのは、U4 の BR28.3 のとおり、操作の名前、原因、断りの種類、花束の番号（決まった形でなければ `unreadable`）、受注番号、かかった時間、送り直しの印、違ったことの印だけとする。
      欄の値、誤りの文、submissionKey、受けたスタッフの名前は入れない。
      U4 の記録の試験のうち、行の形を比べているものは、Code Generation で名前を挙げて書き直す
    violation: なし
    source: [NFR8, NFR11, U4 の BR28.3, Q10]
  - id: BR42.2
    statement: 記録に書く花材の番号も、決まった形のときだけそのまま書く
    category: constraint
    applies: 記録の部品（shared の operationlog）の、花材の番号を書く行すべて
    trigger: 花材の番号を記録に書くとき
    logic: >
      花材の番号が決まった形（UUID の正規の形）に合うときだけそのまま書き、合わないときは `unreadable` と書く（花束の番号と同じ。U4 の NFR Design の Q8）。
      U8 の受け付けの記録だけでなく、今ある在庫、入荷、花材の記録（`done`、`received`、`conflict` の行）にも当てはめる。記録の文字だけが変わり、画面と保存の動きは変わらない
    violation: なし
    source: [NFR8, U4 のコードの見直しの R-06, Q11]
  - id: BR42.3
    statement: S7 の入力は、アドレスと記録に出さず、ブラウザーの控えに残させない
    category: constraint
    applies: S7、S2 への移動、StaffUI の記録
    trigger: 入力を受け取り、示し、移るとき
    logic: >
      U1 の BR9.1 と BR9.4、U4 の BR28.3 を S7 にも当てはめる。入力は送る本文で渡し、アドレスに載せない。S2 へ移るアドレスには PhoneOrderOutcome だけを入れる。
      S7 の答えは、ブラウザーの控えに残させない（U1 の NFR8.3 と同じ）。入力された記号は、命令として動かさず、そのままの文字で示す。
      電話の受注の個人情報も、架空のものだけを試験に使う
    violation: なし
    source: [NFR7, NFR8, U4 の BR28.3, project.md の禁止]
```

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 入力の値 | BR38.1 から BR38.5 | WEB と同じ欄と文、花束の選択、誤りの示し方、届け日の範囲、画面での確かめ |
| 確認と受け付け | BR39.1 から BR39.8 | 確認の画面、送り直しで 1 件と印の形、channel の phone、S2 の知らせ（読めないときを含む）、断り、故障、花束がないとき、2 件作らない進め方 |
| 電話の目印 | BR40.1 から BR40.3 | channel を変えない、一覧と在庫推移に入る、「電話」の目印 |
| 入口と言葉 | BR41.1 から BR41.5 | S2 のボタン、「受け付ける」の言葉、支払いの案内、保存していない入力、幅 |
| 記録と個人情報 | BR42.1 から BR42.3 | 記録の channel、花材の番号の確かめ、アドレスと控え |

## 前提

- BR41.3 の支払いの案内の文は、要件にない文です。画面の設計の見本にあるので残し、最後の承認で確かめていただきます（Q3）
- 受けたスタッフの名前は保存しません。保存するには表に列を足す必要があり、表の形を変える案は U8 では選びません（Q7）
- 今日を 12/19 とする例では、届け日の選べる範囲は 12/22 からです（U1 の BR3.2。注文日の 3 日後から）。12/21 は範囲の外です（AC6.1.3）

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | BR39.4 に、一覧か内容を読めないときの文と、アドレスの値の名前と、読み直しで知らせを出さない仕組みを足した。BR39.8 を足した | 見直し（review-01）の R-01（Major）、R-02。Q14 から Q16 |
| 2026-12-24 | BR39.2 に、submissionKey の作り方と形の確かめ（違えば 400）を足した | R-03 |
| 2026-12-24 | BR38.1 に、S7 と C2 の欄の `data-rule-*` と `data-message-*` を比べる確かめを足した | R-04 |
| 2026-12-24 | BR38.2 に、花束が選ばれていないときは、checkOrder の notOrderable より「花束を選んでください」を先にすることを足した | R-05 |
