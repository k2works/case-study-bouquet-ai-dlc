# 業務の決まり：U9 キャンセル

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U9 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR7、[ストーリー](../../../inception/user-stories/stories.md)（stories）の US7.1、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5 と CT6、[画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）の S2、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）の「確認の窓」、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

U1 の BR3.1 から BR9.4、U3 の消せるかの決まり、U5 の BR29.1 から BR32.2、U7 のログインの決まり、U8 の BR38.1 から BR42.3 は、そのまま続きます。番号は U8 の BR42 の続きです。`source` の Q1 から Q13 は質問の回答です。

## Rules

```yaml
rules:
  - id: BR43.1
    statement: 取り消せるかは、Ordering が、受注の状態と出荷日と、その操作で 1 回読んだ今の日時から決める
    category: calculation
    applies: Cancellation、CT5 の getOrder と cancelOrder
    trigger: 受注 1 件の内容を読むとき、取り消せるかを確かめるとき、取り消すとき
    logic: >
      今日は、今の日時を日本時間にしたときの日付とする（NFR14、U1 の BR9.3。日本時間の 0 時で区切る）。
      IF status が cancelled THEN alreadyCancelled。
      ELSE IF 今日が出荷日より前（今日 < 出荷日） THEN possible。
      ELSE tooLate（出荷日の当日と、出荷日を過ぎた受注）。
      出荷日の前日の 23 時 59 分 59 秒までは取り消せ、出荷日の 0 時からは取り消せない（Q2）。
      例：出荷日 12/21 の受注は、12/20 なら possible、12/21 と 12/22 なら tooLate（AC7.1.1、AC7.1.3）。出荷日 1/1 の受注は、12/31 の 23 時 59 分なら possible、1/1 の 0 時なら tooLate（年をまたぐ）。
      StaffUI は日付から計算せず、Ordering の答えだけで示し方を決める（CT5 の決まり）
    violation: なし（答えの値で示す）
    source: [FR7.1, AC7.1.1, AC7.1.3, NFR14, CT5 の決まり, Q2]
  - id: BR43.2
    statement: 取り消しは、受け付けた状態の受注だけを 1 回の書き込みで変え、同時に頼まれても 1 回だけ取り消す
    category: constraint
    applies: Order の status と cancelledAt、CT5 の cancelOrder
    trigger: 確認の窓で「はい、取り消す」を押したとき
    logic: >
      cancelOrder は、受注番号の受注のうち、status が accepted で、出荷日が今日より後のものだけを、status を cancelled、cancelledAt を now（秒に切り捨て）に変える。
      変えるのは、この 2 つの項目だけで、1 回の書き込みにする。版の番号は足さない（表の形を変えないため。Q8）。
      IF 1 件変わった THEN cancelled と、取り消したあとの内容を返す。
      IF 変わらなかった THEN 受注を読み直し、BR43.3 のとおり alreadyCancelled、tooLate、notFound のどれかを返す。
      2 人のスタッフか 2 つのタブが同時に取り消しても、1 回目だけが cancelled になり、もう一方は alreadyCancelled になる。cancelledAt は 1 回目の時刻のまま。
      同じ頼みを送り直しても、受注は変わらず alreadyCancelled になる（BR45.6）。
      取り消した受注を元に戻す操作は、Ordering にも画面にも作らない（FR7.3）。
      「取り消したあとの内容を返す」は BR43.5 で改めた。答えに内容は入れない
    violation: 書き込めないときは故障として返し、受注は変えない（BR45.5）
    source: [FR7.1, FR7.3, AC7.1.2, CT5 の cancelOrder, Q8]
  - id: BR43.5
    statement: cancelOrder は結果の種類と受注番号だけを返し、取り消したあとの内容を読まない
    category: constraint
    applies: CT5 の cancelOrder、CancelOutcome
    trigger: 確認の窓で「はい、取り消す」を押したとき
    logic: >
      1 件変わったときは、受注を読まずに cancelled を返す。
      0 件のときは、受注 1 件の内容（getOrder と同じ読み方）ではなく、その受注の status と出荷日だけを読み、BR43.3 のとおり alreadyCancelled、tooLate、notFound を決める。
      更新の文は 1 つで、すぐに確定する。0 件のときは何も変わっていないので、読み直しを更新と同じトランザクションに入れる必要はない。
      故障として返すのは、更新か、0 件のあとの読み直しが確定しなかったときだけとする。取り消しが済んだあとに「受注を取り消せませんでした」と示すことはない。
      取り消したあとの内容は、303 で移った先の S2 が getOrder で読む（BR45.5）。読めないときは BR45.5 の「取り消しは済んでいます」の文になる。
      CT5 は、cancelOrder の cancelled と alreadyCancelled から OrderDetail を除く（受け渡しの形を減らす変更で、表の形は変えない。U9 で初めて作る操作なので、今使っている部品はない）
    violation: なし
    source: [CT5 の cancelOrder, NFR Requirements の review-01 の R-01, NFR Requirements の Q14]
  - id: BR43.3
    statement: 取り消すときは、取り消せるかを Ordering がもう一度確かめる
    category: validation
    applies: CT5 の cancelOrder
    trigger: 確認の窓で「はい、取り消す」を押したとき
    logic: >
      確認の窓を開いたときに取り消せても、押したときに確かめ直す。
      IF 受注番号の形（「A-」と 4 桁以上の数字）に合わない、または受注がない THEN 保存先を変えずに notFound（形に合わないときは、保存先を読まない。U5 の BR31.4 と同じ）。
      IF すでに cancelled THEN alreadyCancelled と、今の内容。
      IF 窓を開いている間に日付が変わり、今日が出荷日になった THEN tooLate。受注は変えない。
      例：12/20 の 23 時 59 分に出荷日 12/21 の受注の窓を開き、12/21 の 0 時を過ぎてから「はい、取り消す」を押すと、取り消されず、期限を過ぎたことを示す（AC7.1.3）
    violation: 受注を変えない。答えの値で示す（BR45.5）
    source: [FR7.1, AC7.1.3, CT5 の決まり, Q7]
  - id: BR43.4
    statement: 取り消しは、今の受注の表の「状態」と「取り消した日時」だけで表し、表の形を変えない
    category: constraint
    applies: Ordering の受注の表
    trigger: 取り消すとき、受注を読むとき
    logic: >
      受注の表は U1 から status（accepted か cancelled）と cancelled_at（空でもよい）を持つ。U9 はこの 2 つの値を変えるだけで、列も表も足さない。表の形の番号は 6 のままとする。
      今の PC のデータは、そのまま使える。作り直しは要らない。
      取り消しの理由と、取り消したスタッフの名前は保存しない（列を足す表の形の変更になるため。Q1）
    violation: なし
    source: [CT5 の OrderDetail の cancelledAt, components の Order, Q1]

  - id: BR44.1
    statement: 取り消した受注は消さず、受注一覧に残す
    category: policy
    applies: CT5 の listOrders、S2 の一覧と件数
    trigger: 一覧を示すとき
    logic: >
      取り消した受注も、U5 の範囲（今日以降と過去）、並び、届け日と出荷日の絞り込み、選べる日の並び、50 件ずつの表示に、受け付けた受注と同じに入れる。status は見ない（CT5 の「取り消した受注も一覧に入れ、status で見分ける」）。
      件数の文（「今日以降に出荷する受注：6 件」）も、取り消した受注を含めて数える。文は変えない（Q10）。
      取り消した受注だけがある日も、選べる日に並べる
    violation: なし
    source: [FR7.3, AC7.1.2, CT5 の決まり, mockups の S2, Q10]
  - id: BR44.2
    statement: 取り消した受注の花材は、在庫推移の出庫予定に入れない
    category: calculation
    applies: CT6 の getDemand、InventoryProjection の在庫推移
    trigger: 在庫推移を計算するとき
    logic: >
      CT6 は U1 から、status が cancelled の受注を出庫予定の足し合わせに入れない（CT6 の決まり「取り消した受注は、U1 から除く」）。U9 はこの決まりを変えず、cancelOrder が status を変えることで、次に読む在庫推移から外れる。
      InventoryProjection と CT6 の形は変えない。
      例（AC7.1.2）：12/21 にバラ（赤）の出庫予定が 8 本（受注 A-0012 の 5 本と、ほかの受注の 3 本）あり、12/20 に A-0012 を取り消すと、12/21 のバラ（赤）の出庫予定は 3 本になる。
      開いたままの S3 は自動では変わらず、開き直すと変わる（interaction-spec の「新しい受注の反映」と同じ）
    violation: なし
    source: [FR7.3, AC7.1.2, CT6 の決まり, U1 の BR5.2]
  - id: BR44.3
    statement: 取り消した受注も、花材と花束が受注で使われているかの確かめでは数える
    category: constraint
    applies: CT5 の countOrdersUsing、CatalogRemoval
    trigger: 花材か花束を消せるかを確かめるとき
    logic: >
      U3 の決まり（FR1.6。取り消した受注も、過去の受注も、受注として数える）のまま。取り消しても、受注の花束の番号と必要な花材の行は残るので、数え方は変わらない
    violation: なし
    source: [FR1.6, CT5 の countOrdersUsing, unit-of-work の U3 の決まり]
  - id: BR44.4
    statement: 取り消した受注には、元に戻す操作も、もう一度取り消す操作も置かない
    category: policy
    applies: S2 の受注 1 件の内容
    trigger: 取り消した受注の内容を示すとき
    logic: >
      cancellation が alreadyCancelled の受注の内容には、「この受注を取り消す」のボタンも、元に戻すボタンも置かない。代わりに BR45.1 の文を示す。
      Ordering にも、cancelled を accepted に戻す操作を作らない（BR43.2）
    violation: なし
    source: [FR7.3, AC7.1.4, mockups の S2]

  - id: BR45.1
    statement: 受注 1 件の内容に、取り消せるかに合わせて、ボタンか理由か取り消した日時を示す
    category: policy
    applies: S2 の受注 1 件の内容
    trigger: 内容を示すとき
    logic: >
      IF cancellation が possible THEN 内容の見出しのそばに「この受注を取り消す」のボタン（危ない操作の形）を置く。
      IF tooLate THEN ボタンの代わりに「出荷日の前日を過ぎたため、取り消せません」と示す（mockups の S2）。過去の範囲の受注も同じ。
      IF alreadyCancelled THEN ボタンの代わりに「この受注は取り消しました」と示し、「受注」の項目の目印のあとに「取り消した日時」（例：12/20 15:30。U5 の受注日時と同じ書き方）を示す（Q5）。
      取り消した日時は、受け付けた受注には示さない
    violation: なし
    source: [FR7.1, FR7.3, AC7.1.3, AC7.1.4, mockups の S2, Q5, Q7]
  - id: BR45.2
    statement: 取り消した受注には、一覧と内容の目印の欄に「取り消し」と示す
    category: policy
    applies: S2 の一覧の目印の列と、受注 1 件の内容
    trigger: 一覧と内容を示すとき
    logic: >
      status が cancelled なら「取り消し」と文字で示す。色は design-system-mapping の「控えめな目印」（文字 `#3d4842`、背景 `#e4e8e5`）とし、色だけで見分けさせない。
      電話の受注を取り消したときは、U8 の BR40.3 のとおり「電話」を先に置き、読点で区切って「電話、取り消し」とする。「電話」は「知らせ」の色、「取り消し」は「控えめな目印」の色のまま、2 つの印を並べ、間に読点の文字を置く。読み上げでは「電話、取り消し」と読まれる。
      WEB の受け付けた受注は、今のとおり空にする（U5 の BR31.5）。
      行全体の色や薄さは変えない（Q6）
    violation: なし
    source: [FR7.3, AC7.1.2, mockups の S2, design-system-mapping, U5 の BR31.5, U8 の BR40.3, Q6]
  - id: BR45.3
    statement: 取り消す前に、受注番号、花束の名前、出荷日を示す確認の窓で確かめ、「はい、取り消す」を押すまで取り消さない
    category: policy
    applies: S2 の確認の窓
    trigger: 「この受注を取り消す」を押し、取り消せると確かめられたとき
    logic: >
      見出しは「受注を取り消しますか」。本文は「A-0012　春のバラの花束（出荷日 12/21（月））」と「取り消すと、元に戻せません。在庫推移の出庫予定からも除かれます」。
      ボタンは「取り消さずに戻る」と「はい、取り消す」（危ない操作の形）。花束の名前は注文時の名前（U5 のまま）。
      窓は U3 と同じ部品にする。開いたら「取り消さずに戻る」に操作の場所を置く。Tab は窓の中だけを回る。Esc か「取り消さずに戻る」で、何も変えずに閉じ、「この受注を取り消す」に操作の場所を戻す。窓の外を押しても閉じない（interaction-spec の「確認の窓」）。
      「取り消さずに戻る」では Ordering を呼ばない
    violation: なし（取り消さない）
    source: [FR7.2, AC7.1.1, interaction-spec の「確認の窓」, mockups の S2, Q12]
  - id: BR45.4
    statement: 確認の窓は、受け取る側が取り消せるかを確かめてから開き、スクリプトが動かなくても使える
    category: policy
    applies: S2、StaffUI
    trigger: 「この受注を取り消す」を押したとき
    logic: >
      「この受注を取り消す」は、CancelRequest を POST で送るボタンにする。StaffUI は getOrder でその受注を読み直す。
      IF possible THEN 同じ一覧と内容に、確認の窓を開いた状態で示す（U3 の「消す」と同じ形）。
      IF tooLate か alreadyCancelled THEN 窓を開かず、同じ一覧と、今の内容（BR45.1 の文）を示す。
      IF notFound THEN 一覧を示したまま「この受注は見つかりません」（U5 の BR31.4）。
      IF 一覧を読めない（listOrders の故障） THEN 窓を開かず、U5 の BR32.1 の一覧の故障と同じに示す（見出し、「受注を読み込めませんでした。もう一度お試しください」、問い合わせの番号だけ）。
      IF 一覧は読めて、内容を読めない（getOrder の故障） THEN 窓を開かず、一覧を示したまま、内容の場所に U5 の BR32.1 の「受注の内容を読み込めませんでした。もう一度お試しください」と問い合わせの番号を示す。
      どちらの故障も、受注は変えず、故障の行を記録に残す（BR47.1。Q15）。
      答えの HTTP の状態と操作の場所は、次のとおりにする（Q17）。
      possible：200。窓を開き、「取り消さずに戻る」に移す。
      tooLate、alreadyCancelled：200。窓を開かず、内容の BR45.1 の文に移す。
      notFound：404（U5 の BR31.4 に合わせる）。「この受注は見つかりません」に移す。
      一覧か内容の故障：500。故障の文に移す。
      「はい、取り消す」は、CancelRequest を POST で送り、cancelOrder を呼ぶ（BR43.3）。答えは BR45.5 のとおり。
      どちらの POST も、アドレスに個人情報を入れない。受注番号と一覧の選び方は本文で送る（Q3）
    violation: なし
    source: [FR7.2, AC7.1.1, NFR11, unit-of-work の U3 の決まり, U5 の BR31.4, U5 の BR32.1, Q3, Q15, Q17]
  - id: BR45.5
    statement: 取り消しの答えを、S2 の知らせと内容で示す
    category: policy
    applies: S2、CancelNotice
    trigger: cancelOrder の答えを受け取ったとき
    logic: >
      cancelled、alreadyCancelled、tooLate なら、HTTP の状態 303 で、送られた一覧の選び方と受注番号に cancel の値（done、already、tooLate）を足した S2 のアドレスに移す（Q4）。
      取り消しの知らせは、U8 の電話の知らせと同じく、件数の文（U5 の `data-part-status`）とは別の要素に出す（Q16）。
      置き場所は、一覧を読めたときは入れ替える部分の先頭（電話の知らせがあれば、その下）、一覧を読めないときは見出しのすぐ下とする。一部の入れ替えの答えには cancel の値がないので、範囲や絞り込みを変えると消える。
      要素には、開いたときに操作の場所を移す印（`data-focus-on-load`）と、アドレスから除く値の印（`data-drop-address-values="cancel"`）を付ける。
      役割と色は次のとおり。done は成功の色で role=status。already は案内の色で role=status。tooLate と故障と読めないときは誤りの色で role=alert。
      S2 は、内容を読めて、その受注の今の状態が値に合うとき（done と already は cancelled、tooLate は tooLate）だけ、次の文を示す。
      done：「受注 A-0012 を取り消しました。在庫推移の出庫予定からも除きました」。already：「受注 A-0012 は、すでに取り消されています」。tooLate：「出荷日の前日を過ぎたため、受注 A-0012 を取り消せませんでした」。
      内容を読めて、状態が値に合わないとき（アドレスを書き換えたときなど）は、知らせを示さない。
      一覧か内容を読めないとき（U5 の BR32.1）は、受注番号が決まった形なら、値に合わせて次の文を示す（U8 の BR39.4 の「受け付けています」と同じ考え。Q18）。
      done と already：「受注 A-0012 の取り消しは済んでいます。受注を読み込めないため、内容を示せません。もう一度取り消す必要はありません」。
      tooLate：「受注 A-0012 は取り消していません。出荷日の前日を過ぎていました。受注を読み込めないため、内容を示せません」。
      どちらも、Ordering が返した答えで移ったアドレスの値なので、状態は確かめられないが、送り直しても受注が 2 回変わることはない（BR43.2）。
      知らせを示したら、全画面用の動きのファイルが、アドレスから cancel だけを除く（U8 の BR39.4 と同じ仕組み）。受注番号は残すので、読み直すと、その受注を選んだ S2 になり、知らせは出ない。スクリプトが動かないときは、読み直すと同じ知らせが出るが、受注は変わらない。
      notFound なら、送られた一覧の選び方と受注番号の S2 のアドレスに 303 で移し、U5 の BR31.4 のとおり「この受注は見つかりません」を示す。
      このアドレスには cancel=notFound を足し、移った先の S2 は、内容が見つからないときだけ「この受注は見つかりません」に操作の場所を移し、cancel をアドレスから除く。notFound は知らせの文を作らない（NFR Design の Q13）。
      受注番号の値がない、2 つ以上ある、決まった形に合わないときは、Ordering を呼ばずに、HTTP の状態を 404 とし、移らずにその答えとして S2 を示す。送られた一覧の選び方で一覧を示し、内容は開かない。取り消しの知らせの要素に、案内の色、role=status で「この受注は見つかりません。一覧から受注を選び直してください」を示し、そこに操作の場所を移す。確かめの POST でも同じ答えにする（NFR Requirements の Q15）。
      cancelOrder が保存先の故障なら、受注は変えず（1 回の書き込みなので、途中までは残らない）、HTTP の状態を 500 とし、移らずにその答えとして S2 を示す。
      送られた一覧の選び方で一覧を読み、送られた受注番号の内容を読み直して示す（読めれば、BR45.1 のとおり、今の状態のボタンか文が出る）。
      取り消しの知らせの要素に「受注を取り消せませんでした。もう一度お試しください」と問い合わせの番号を示し、そこに操作の場所を移す。
      一覧も読めなければ、この知らせを見出しのすぐ下に置き、その下に U5 の BR32.1 の一覧の故障の文を示す。内容だけを読めなければ、内容の場所に BR32.1 の内容の故障の文を示す。番号は 1 回の操作で 1 つなので、どの文も同じ番号を示す（Q15）
    violation: なし
    source: [FR7.1, FR7.3, AC7.1.2, AC7.1.3, NFR11, U5 の BR31.4, U5 の BR32.1, U8 の BR39.4, Q4, Q7, Q15, Q16, Q18]
  - id: BR45.6
    statement: 「はい、取り消す」を続けて押しても、送り直しても、取り消しは 1 回だけにする
    category: constraint
    applies: 確認の窓、cancelOrder
    trigger: 「はい、取り消す」を押したとき
    logic: >
      送っている間は、ボタンを押せなくし、「取り消しています…」と示す（今の data-sending の仕組み）。
      それでも 2 回届いたとき、ブラウザーの「戻る」で窓に戻って押し直したときは、BR43.2 により 2 回目が alreadyCancelled になる。
      ただし、確かめの POST の答えは控えに残らない（no-store）ので、同じタブの「戻る」では再送信の確認が出て、窓には戻れない。再送信しても確かめの POST は読むだけで、取り消してある受注には窓を開かない。開いていた別のタブの窓から押したときに、2 回目が alreadyCancelled になる（NFR Design の Q14）
    violation: なし
    source: [corner-checklist の「Double submit」, BR43.2]
  - id: BR45.7
    statement: 取り消しのボタン、理由の文、確認の窓は、ほかのスタッフ用の画面と同じ幅とアクセシビリティの決まりで使えるようにする
    category: policy
    applies: S2 の内容と確認の窓
    trigger: 示すとき
    logic: >
      1,280 ピクセルから横に動かさずに使える。768 から 1,279 ピクセル、200% に拡大したときも、ボタンと窓が欄からはみ出さない。
      キーボードだけで、ボタンを押し、窓で選び、閉じられる。目印と理由は文字で示し、色だけで示さない。
      accessibility-checklist の M-17（取り消す前に確かめる）と、A-02、M-04、M-08、M-11、M-16 を当てはめる
    violation: なし
    source: [NFR9, accessibility-checklist, unit-of-work の共通の決まり, Q12]
  - id: BR45.8
    statement: S7 から送り直して取り消した受注が返ったときは、S2 の電話の知らせで、取り消されていることと、入力し直す方法を示す
    category: policy
    applies: S2 の電話の注文の知らせ（U8 の BR39.4 を変える）
    trigger: S7 の受け付けのあとに S2 を示し、選んだ受注が電話の受注で、status が cancelled のとき
    logic: >
      電話の注文を受け付け、その受注を取り消したあとに、スタッフがブラウザーの「戻る」で S7 の確認の画面に戻って「この内容で受け付ける」を押すと、同じ送り直しの印なので、placeOrder は取り消した受注を resent で返し、新しい受注は作らない（U8 の BR39.2 のまま。表の形も CT4 も変えない）。
      このとき S2 は、内容を読めて、channel が phone で、status が cancelled なら、U8 の「電話の注文 A-0012 を受け付けました」（と「先に送った内容」の文）の代わりに、誤りの色、role=alert で、「受注 A-0012 は取り消されています。この内容は受け付けていません。新しく受け付けるときは、「電話の注文を入力する」から入力し直してください」を示す。
      placed と resent のどちらの値でも、状態が cancelled ならこの文にする（受け付けてすぐにほかの人が取り消した場合も含む）。
      status が accepted なら、U8 の BR39.4 のまま。一覧か内容を読めないときも、U8 の BR39.4 のまま（状態が分からないので「受け付けています」の文）。
      U8 の BR39.4 を変える点は、S2 が知らせを選ぶときに、channel に加えて status も見ることだけ。知らせを選ぶ部品（StaffUI の電話の注文の知らせ）が、内容の status を受け取るようにする（Q14）
    violation: なし
    source: [FR6.1, FR7.3, U8 の BR39.2, U8 の BR39.4, corner-checklist の「Retries」, Q13, Q14]
  - id: BR45.9
    statement: 取り消しの 2 つのアドレスを GET で開いたときは、何も変えずに S2 に移す
    category: policy
    applies: StaffUI の取り消しの確かめと取り消しのアドレス
    trigger: 窓を開いた画面を読み直したとき、ログインし直したあとに戻ったとき、アドレスを直接開いたとき
    logic: >
      取り消しの確かめ（窓を開く）と、取り消し（はい、取り消す）のアドレスは POST だけで受け付ける。
      GET で開いたときは、受注を読まず、変えず、記録もせず、HTTP の状態 303 で、値のない S2（今日以降の 1 ページ目）に移す（U8 の S7 の確認と受け付けのアドレスと同じ。Q17）。
      ログインしていない人なら、U7 の入り口のまま、先にログインの画面に移す
    violation: なし
    source: [U8 の S7 のアドレスの扱い, U7 のログインの決まり, Q17]

  - id: BR46.1
    statement: 得意先の画面には、注文を取り消す操作を置かない
    category: authorization
    applies: StorefrontUI（C1 から C4）
    trigger: 得意先の画面を作るとき
    logic: >
      C1 から C4 に、取り消しのボタンもリンクも置かない。StorefrontUI は Ordering の cancelOrder を呼ばない。
      部品の境目の検査で、StorefrontUI から cancelOrder への呼び出しがないことを確かめる。画面の試験で、C1 から C4 に「取り消」の文字の操作がないことを確かめる（Q11）。
      取り消しのアドレスは、スタッフ用のアドレスの下に置き、ログインしていない人が送ると、取り消さずにログインの画面に移す（U7 の入り口のまま）
    violation: なし
    source: [FR7.4, AC7.1.5, CT5 の「得意先用の画面は、この受け渡しを使わない」, Q11]

  - id: BR47.1
    statement: 取り消しの操作を記録し、個人情報を入れない
    category: constraint
    applies: StaffUI の取り消しの受け取る側が書く記録（shared の operationlog）
    trigger: 取り消し、断り、故障を記録するとき
    logic: >
      行を書くのは、今の確定（placeOrder）と同じく、StaffUI の受け取る側（取り消しを受け取る部品）とする。Ordering は記録を書かず、答えか故障を返すだけ（Q19）。
      行の形は、今の行の形（`op=... kind=done`、`kind=refused reason=...`、`kind=fault`、`kind=slow`）に合わせ、結果ごとに次のとおりにする。
      cancelled：`op=cancelOrder kind=done order=A-0012`。
      alreadyCancelled：`op=cancelOrder kind=refused reason=alreadyCancelled order=A-0012`。
      tooLate：`op=cancelOrder kind=refused reason=tooLate order=A-0012`。
      notFound：`op=cancelOrder kind=refused reason=notFound order=A-0012`（形に合わなければ `order=unreadable`）。
      故障：`op=cancelOrder kind=fault` と原因（今の fault の行の形。問い合わせの番号は、今の行と同じく行に付く）。
      時間がかかったとき：今の確定と同じく、決めた時間を超えたときだけ `op=cancelOrder kind=slow elapsedMillis=… result=cancelled order=A-0012` を書く。時間の目安は NFR Requirements で決める（10 秒。NFR11.34）。
      result は cancelled、alreadyCancelled、tooLate、notFound、fault のどれか。故障したときも、故障の行に加えて result=fault で書く（今の確定と同じ。NFR Requirements の Q16）。
      受注番号がないか読めない「はい、取り消す」は、`op=cancelOrder kind=refused reason=notFound order=unreadable` を書く。確かめの POST では書かない（NFR Requirements の Q15）。
      受注番号は、決まった形（「A-」と 4 桁以上の数字）のときだけそのまま書き、違えば `unreadable` と書く（花束と花材の番号と同じ。U8 の BR42.2）。
      届け先と注文者の名前、住所、電話番号、メールアドレス、メッセージ、花束の名前は書かない。
      確かめの POST（窓を開く前の読み直し）は、読めたときは記録しない（U5 の BR32.2 と同じ）。読めなかったときは、読むだけの操作でも、今の S2 と同じ故障の行（`op=listOrders kind=fault` か `op=getOrder kind=fault`）を残す（Q9、Q15）。
      GET で開いたとき（BR45.9）は記録しない
    violation: なし
    source: [NFR8, NFR11, U1 の BR9.2, U5 の BR32.1, U5 の BR32.2, U8 の BR42.1, U8 の BR42.2, Q9, Q15, Q19]
  - id: BR47.2
    statement: 取り消しは、ログインしたスタッフが、S2 から送った頼みだけを受け付ける
    category: authorization
    applies: StaffUI の取り消しの 2 つの POST
    trigger: 頼みを受け取るとき
    logic: >
      ログインのセッションがなければ、取り消さずにログインの画面に移す（U7）。
      偽の送信を見分ける印（CSRF の印）がない、または違う頼みは、取り消さずに断る（今のスタッフ用の POST と同じ）。
      受注番号の値は、決まった形のときだけ保存先に渡す。入力された記号は、命令として動かさない（NFR7）。
      S2 の答えは、ブラウザーの控えに残させない（U1 の NFR8.3 のまま）
    violation: 取り消さない
    source: [NFR6, NFR7, NFR8, U7 のログインの決まり, corner-checklist の「Session expires mid-flow」]
```

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 取り消せるかと取り消し | BR43.1 から BR43.5 | 日本時間の日付と出荷日で決めること、1 回の書き込みで 1 回だけ、押したときの確かめ直し、表の形を変えないこと、答えに内容を入れないこと |
| 取り消したあと | BR44.1 から BR44.4 | 一覧に残すこと、出庫予定から外れること、消せるかの確かめで数えること、元に戻さないこと |
| S2 の示し方 | BR45.1 から BR45.9 | ボタンと理由と取り消した日時、「取り消し」の目印、確認の窓、窓を開く流れと故障と HTTP の状態、答えの知らせと置き場所と読めないとき、二度押し、幅とアクセシビリティ、S7 から送り直して取り消した受注が返ったときの知らせ、GET で開いたとき |
| 得意先の画面 | BR46.1 | 取り消しの操作を置かないこと |
| 記録と守り | BR47.1、BR47.2 | 結果ごとの記録の行と、行を書く部品、ログインと偽の送信の守り |

## 前提

- 今日を 12/20 とする例では、出荷日 12/21 の受注は取り消せ、12/21 からは取り消せません（AC7.1.1、AC7.1.3）
- 取り消しの理由と、取り消したスタッフは保存しません。保存するには表に列を足す必要があり、表の形を変える案は U9 では選びません（Q1）
- 得意先が、取り消された受注と同じ内容を C3 から送り直したとき（同じ送り直しの印）は、今のとおり同じ受注番号が返り、新しい受注はできません。取り消しは得意先の連絡を受けてスタッフが行うので、得意先の画面には取り消しを示しません（Q13）
- スタッフが S7 から同じ送り直しの印で送り直したときも、新しい受注はできません。S2 の電話の知らせで、取り消されていることと、「電話の注文を入力する」から入力し直すことを示します（BR45.8、Q14）

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の機能の設計 |
| 2026-12-24 | BR45.8 を足し、前提に S7 からの送り直しを足した | 見直し（review-01）の R-01（Major）。Q14 |
| 2026-12-24 | BR45.4 に、確かめの POST の故障、答えごとの HTTP の状態と操作の場所を足した。BR45.5 に、cancelOrder の故障で示す内容を足した | R-02（Major）、R-04。Q15、Q17 |
| 2026-12-24 | BR45.5 に、知らせの要素、置き場所、役割と色、読めないときの文を足した | R-03、R-05。Q16、Q18 |
| 2026-12-24 | BR45.9 を足した | R-04。Q17 |
| 2026-12-24 | BR47.1 に、結果ごとの行の形と、行を書く部品、確かめの故障の行を足した | R-02、R-06。Q15、Q19 |
| 2026-12-24 | BR43.5 を足し、BR43.2 の「取り消したあとの内容を返す」を BR43.5 で改めた。BR45.5 に受注番号を読めない POST の答えを、BR47.1 に故障のときの slow の行と、受注番号を読めないときの行を足した | NFR Requirements の見直し（review-01）の R-01（Major）、R-02、R-05。NFR Requirements の Q14 から Q16 |
| 2026-12-24 | BR45.5 に cancel=notFound を、BR45.6 に同じタブの「戻る」では窓に戻れないことを足した | NFR Design の見直し（review-01）の R-01（Major）、R-02（Major）。NFR Design の Q13、Q14 |
