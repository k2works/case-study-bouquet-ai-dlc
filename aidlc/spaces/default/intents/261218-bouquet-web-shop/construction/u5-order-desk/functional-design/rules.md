# 業務の決まり：U5 受注の確認

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U5 で守る決まりです。もとにしたのは次の文書です。

- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR3.1 から FR3.4
- [ストーリー](../../../inception/user-stories/stories.md)（stories）の US3.1 から US3.3
- [部品の一覧](../../../inception/domain-design/components.md)（components）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT5
- [画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）の S2、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）の「切り替えと絞り込み（S2）」
- [判断の記録](../../../inception/domain-design/decisions.md)の ADR-006
- [質問の回答](functional-design-questions.md)

データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

U1 の BR3.3（出荷日は届け日の前日）、BR5.1（今日以降の一覧の並び）、BR9.1 から BR9.4 は、そのまま続きます。番号は U4 の BR28 の続きです。`source` の Q1 から Q9 は質問の回答です。

## Rules

```yaml
rules:
  - id: BR29.1
    statement: 受注一覧は、「今日以降」と「過去」のどちらか 1 つの範囲を示す
    category: policy
    applies: OrderQuery の scope
    trigger: S2 を開くときと、範囲を切り替えるとき
    logic: >
      今日は、受け取る側の時計を日本時間で読んだ日とする（U1 の BR9.3）。
      IF scope が upcoming THEN 出荷日が今日以降の受注。IF scope が past THEN 出荷日が昨日までの受注。
      scope を省いたときと、読めない値のときは upcoming とする。最初に開いたときは upcoming。
      取り消した受注も、どちらかの範囲に入れる（CT5。U5 ではまだできない）
    violation: なし
    source: [FR3.2, AC3.1.3, CT5 の rules]

  - id: BR29.2
    statement: 今日以降は出荷日の近い順、過去は出荷日の新しい順に並べ、同じ出荷日は受注日時の早い順にする
    category: policy
    applies: OrderPage の orders
    trigger: 一覧を返すとき
    logic: >
      upcoming は U1 の BR5.1 のまま（出荷日の近い順、受注日時の早い順、受注番号の小さい順）。
      past は、出荷日の新しい順、同じ出荷日は受注日時の早い順、受注日時も同じなら受注番号の小さい順。
      受注番号は数の順に比べる（A-9999 の次が A-10000。U1 のまま）
    violation: なし
    source: [FR3.2, AC3.1.2, mockups の S2 の「過去」, CT5 の rules]

  - id: BR29.3
    statement: 届け日と出荷日で絞り込み、両方を選んだときは両方に当てはまる受注だけを示す
    category: policy
    applies: OrderQuery の deliveryDate と shippingDate
    trigger: 一覧を返すとき
    logic: >
      届け日 D の絞り込みは、出荷日が D の前日の受注を探すことに読み替える（U1 の BR3.3、Q3）。
      IF 両方を選んだ AND 届け日が出荷日の次の日 THEN その出荷日の受注。
      IF 両方を選んだ AND 届け日が出荷日の次の日でない THEN 受注はない。
      絞り込みは範囲の中で行う。範囲に入るかは、どちらの日も出荷日で判定する。届け日は、その前日の出荷日で判定する（Q13）。
      例：今日が 12/19 の「今日以降」で届け日 12/19 を指定すると、出荷日は 12/18 なので範囲に入らず「すべて」として扱う。「過去」では範囲に入る。
      範囲に入らない日は「すべて」として扱い、誤りの文は出さない。日付として読めない値は、StaffUI が省いて渡す（Q5）。
      実際に使った日を、appliedDeliveryDate と appliedShippingDate で返す。「すべて」として扱った日は返さない（Q13）
    violation: なし（当てはまる受注がなければ BR29.6）
    source: [FR3.3, AC3.2.1, AC3.2.2, CT5 の rules, Q3, Q5, Q13]

  - id: BR29.4
    statement: 選べる届け日と出荷日は、その範囲に受注がある日だけを並べる
    category: policy
    applies: OrderPage の selectableDeliveryDates と selectableShippingDates
    trigger: 一覧を返すとき
    logic: >
      範囲（今日以降か過去）に入る受注の出荷日を、重ならないように並べる。届け日は、その次の日として並べる。
      並びは一覧と同じ向き（今日以降は近い順、過去は新しい順）。もう一方の絞り込みには左右されない。
      Ordering が返す並びには、受注がある日だけを入れる。
      選んだ日に受注がなくなったときは、StaffUI が、Ordering の返した appliedDeliveryDate か appliedShippingDate を、並びの決まった位置に足して選んだ状態で示す（Q5、Q13）。
      「すべて」として扱われた日は足さない。
      先頭に「すべて」を置く
    violation: なし
    source: [mockups の S2 の「絞り込み」, CT5, Q5, Q13]

  - id: BR29.5
    statement: 一覧は 50 件ずつに分け、件数は絞り込んだあとの全件数を示す
    category: policy
    applies: OrderQuery の page、OrderPage
    trigger: 一覧を返すとき
    logic: >
      1 ページは 50 件。page は 1 から数える。
      StaffUI は、S2 から listOrders を呼ぶときに page を必ず渡す。アドレスに page がない OR 数として読めない OR 0 以下 THEN 1 を渡す（Q11）。
      CT5 の「page を省くと全件を返す」は変えないが、S2 では使わない。
      Ordering は、IF page が 0 以下 THEN 1 ページ目。IF page が最後のページより大きい THEN 最後のページを示し、示したページの番号を返す（Q4）。
      受注が 0 件のときは 1 ページ目とする。
      例：今日以降の受注が 51 件あり、アドレスに page を付けずに開くと、1 から 50 件目を示し、「次の 50 件」だけを出す。
      50 件以下のときは、ページの移動を出さない。51 件以上のときは「前の 50 件」「次の 50 件」と「51 から 100 件 / 全 230 件」の形で示す。最初のページに「前の 50 件」、最後のページに「次の 50 件」を出さない。
      件数の文は、今日以降で絞り込みがなければ「今日以降に出荷する受注：N 件」（U1）、過去で絞り込みがなければ「過去に出荷した受注：N 件」、絞り込みがあれば「条件に合う受注：N 件」とする。
      知らせの場所（role="status"）は 1 つだけにし、選ぶ部品の並びの中に置く（Q12）。入る文は次のとおり。
      50 件以下のときは、件数の文だけ。
      51 件以上のときは、件数の文と、示している件の範囲。例：「条件に合う受注：230 件。51 から 100 件を示しています」。
      0 件のときは、件数の文の 0 件。例：「条件に合う受注：0 件」。0 件の理由の文（BR29.6）は、入れ替える部分の中に示す。
      受注が 0 件でも、範囲の切り替え、届け日と出荷日の選択欄、件数の文はいつも示す（U1 では 0 件のときに件数の文を消していた）
    violation: なし
    source: [FR3.3, AC3.2.1, mockups の S2 の「過去」と「絞り込み」, interaction-spec の S2, Q4, Q11, Q12]

  - id: BR29.6
    statement: 受注がないときは、理由に合わせた文を示す
    category: policy
    applies: S2
    trigger: 一覧の件数が 0 件のとき
    logic: >
      IF 絞り込みがある THEN 「条件に合う受注はありません」と「絞り込みを解く」。解くと、同じ範囲の絞り込みのない一覧に戻る。
      IF 絞り込みがなく、範囲が今日以降 THEN 「今日以降の受注はありません」（U1）。
      IF 絞り込みがなく、範囲が過去 THEN 「過去の受注はありません」
    violation: なし
    source: [FR3.3, AC3.2.3, mockups の S2]

  - id: BR30.1
    statement: 範囲、絞り込み、ページを変えたら、その場で一覧を変え、件数を読み上げで伝える
    category: policy
    applies: S2
    trigger: 範囲、届け日、出荷日を選んだとき、ページを移ったとき
    logic: >
      範囲を切り替えたら、届け日と出荷日を「すべて」に戻し、1 ページ目にする。
      絞り込みを変えたら、1 ページ目にする。
      どれを変えても、開いている内容を閉じる（選んだ受注番号を外す。Q6）。
      絞り込みのフォームは、範囲と届け日と出荷日だけを送る。page と order は送らないので、送ると 1 ページ目になり、内容は閉じる。
      範囲を切り替えると、届け日と出荷日の古い値も送られるが、もう一方の範囲の日は範囲に入らない（BR29.3）ので「すべて」として扱われる。答えの選択欄は「すべて」になる。
      全画面用の動きのファイルが動くときは、U6 の S3 と同じ仕組み（data-replaces-part）で一部だけを入れ替える（Q2、Q10）。
      入れ替えの外に残すもの：範囲の切り替え、届け日と出荷日の選択欄、「表示する」のボタン、知らせの場所、読み込み中と失敗の文。
      入れ替えの中に置くもの：一覧の表、ページの移動、0 件の文、受注 1 件の内容の場所。
      入れ替えたあとは、外に残した部品を答えに合わせる。ラジオボタンは選んだ状態を写す。選択欄は、要素を置き換えずに、答えの同じ名前の選択欄から並びと選んだ値を写す。知らせの場所は、答えの文を写す。
      操作の場所は、次のとおりにする（Q10）。
      範囲と選択欄を選んだときは、選んだ部品に残す。
      ページの移動のリンクを押したときは、一覧の表の枠（「受注の一覧」）に移す。
      受注番号を押したときは、内容の見出しに移す。見つからないときと読めないときは、その文に移す。
      「絞り込みを解く」を押したときは、届け日の選択欄に移す。
      読み込み中は「読み込んでいます」を示す。入れ替えられなければ「表示を変えられませんでした。もう一度お試しください」を示し、前の一覧を残す。外に残した部品（ラジオボタン、選択欄の並びと値）は、前の一覧に合う状態に戻す。
      答えに入れ替える部分がない（一覧を読めない。BR32.1）ときは、U6 と同じく main をまるごと入れ替える。
      スクリプトが動かないときは、「表示する」のボタンで送り、画面全体を開き直す。受注番号とページの移動は、ふつうのリンクとして開き直す。
      「今日以降」「過去」は、どちらか 1 つを選ぶ部品にし、左右の矢印で選べる
    violation: なし
    source: [interaction-spec の S2, U6 の S3, Q2, Q6, Q10]

  - id: BR30.2
    statement: 範囲、絞り込み、ページ、選んだ受注は、アドレスに持ち、個人情報はアドレスに入れない
    category: constraint
    applies: S2 のアドレス
    trigger: S2 を開くとき、リンクと絞り込みを作るとき
    logic: >
      アドレスに入れてよいのは、scope、deliveryDate、shippingDate、page、order（受注番号）だけとする。
      どれも GET で受け取り、何も保存しない。開き直すと、同じ一覧と内容を示す。
      届け先と注文者の名前、住所、電話番号、メールアドレス、メッセージは、アドレスにも記録にも入れない（U1 の BR9.1）
    violation: なし
    source: [NFR8, U1 の BR9.1, Q1]

  - id: BR31.1
    statement: 受注番号を押すと、一覧の下に受注 1 件の内容を示す
    category: policy
    applies: OrderDetail、S2
    trigger: 一覧の受注番号を押したとき
    logic: >
      受注番号は、今の範囲、絞り込み、ページに選んだ受注番号を足した S2 のアドレスへのリンクにする（Q1）。
      受け取る側は、Ordering の getOrder で内容を読み、一覧の下に示す。内容の見出しに操作の場所を移す。
      全画面用の動きのファイルが動くときは、このリンクで一部だけを入れ替える。内容の場所は入れ替えの中にある（BR30.1、Q10）。
      示す項目は、受注番号、花束（注文時の名前）、受注日時、届け日、出荷日、目印、届け先の名前・住所・電話番号、お届けメッセージ、ご注文者の名前・電話番号・メールアドレス、価格（注文時）、必要な花材（注文時）。
      選んだ受注は、一覧の行で分かるようにする（aria-current）。選んだ受注が今のページにないときも、内容は示す
    violation: なし
    source: [FR3.4, AC3.3.1, mockups の S2, interaction-spec の S2, Q1]

  - id: BR31.2
    statement: 空の任意の欄は「なし」と示し、入力された文字は文字として示す
    category: policy
    applies: OrderDetail の message、customer.email
    trigger: 内容を示すとき
    logic: >
      IF お届けメッセージが空 THEN 「なし」。IF メールアドレスが空 THEN 「なし」。
      住所とメッセージの改行は、改行として示す（U1 のまま）。区切りのない長い文字は、枠の幅で折り返す。
      入力された記号は、命令として動かさず、そのままの文字で示す（U1 の BR9.4）
    violation: なし
    source: [AC3.3.3, U1 の BR9.4, U4 の W32]

  - id: BR31.3
    statement: 必要な花材は、花材の今の名前と注文時の本数を示す
    category: calculation
    applies: OrderDetail の requiredMaterials
    trigger: 内容を示すとき
    logic: >
      本数は、受注に写した注文時の値（ADR-006）。花束の構成を直しても変わらない。
      花材の名前は、ProductCatalog の今の名前で補う（ADR-006）。
      並びは、花材の今の名前の文字の順、同じなら花材の番号の順（Q8）。
      花材は、受注に使われていれば消せない（U3 の BR21.1）ので、名前はいつも読める。
      IF それでも名前が読めない THEN 故障として扱い、BR32.1 のとおり示す
    violation: なし
    source: [FR3.4, AC3.3.2, ADR-006, U3 の BR21.1, Q8]

  - id: BR31.4
    statement: 選んだ受注が見つからないときは、一覧を示したまま、その旨を示す
    category: policy
    applies: OrderDetail
    trigger: getOrder が notFound を返したとき
    logic: >
      受注番号の形（「A-」と 4 桁以上の数字）に合わない値は、保存先を読まずに notFound とする。
      一覧を示したまま、内容の場所に「この受注は見つかりません」を示し、そこに操作の場所を移す。故障にしない（Q6）。
      HTTP の状態は 404 とする。答えには入れ替える部分があるので、一部だけを入れ替えて示す（Q14）
    violation: なし
    source: [CT5 の getOrder, Q6, Q14]

  - id: BR31.5
    statement: 目印の欄を一覧と内容に置き、目印のない受注は空にする
    category: policy
    applies: OrderSummary の channel と status
    trigger: 一覧と内容を示すとき
    logic: >
      一覧の表の最後に「目印」の列を置く。U5 でできる受注（web、accepted）には目印がないので、空の欄にする。
      電話（channel が phone）の「電話」は U8、取り消し（status が cancelled）の「取り消し」は U9 が足す（Q7）
    violation: なし
    source: [unit-of-work の U5, mockups の S2, Q7]

  - id: BR32.1
    statement: 一覧と内容を読めないときは、次にすることを示し、画面と記録を結び付ける番号を示す
    category: policy
    applies: S2
    trigger: Ordering か ProductCatalog の故障
    logic: >
      一覧を読めないときは、HTTP の状態を 500 とする。S2 の見出しと、「受注を読み込めませんでした。もう一度お試しください」と番号だけを示す。「受注はありません」とは示さない。
      このときは内容を読まない（getOrder を呼ばない）。範囲の切り替えと選択欄も示さない（選べる日が分からないため）。入れ替える部分も入れないので、全画面用の動きのファイルは main をまるごと入れ替え、古い一覧と選択欄は残らない（Q14）。
      内容を読めないときは、HTTP の状態を 500 とする。一覧を示したまま、内容の場所に「受注の内容を読み込めませんでした。もう一度お試しください」と番号を示す。答えには入れ替える部分があるので、一部だけを入れ替えて示す（Q14）。
      記録には、操作の名前（listOrders か getOrder）、原因、番号だけを残す（U1 の BR9.2）
    violation: なし
    source: [NFR11, U1 の BR9.2, Q14]

  - id: BR32.2
    statement: 一覧と内容を読んだことは記録せず、受注番号と絞り込みの値も記録に入れない
    category: constraint
    applies: S2、Ordering の記録
    trigger: 一覧と内容を読むとき
    logic: >
      読んだことは記録しない（Q9）。故障の記録（BR32.1）にも、受注番号、絞り込みの値、個人情報を入れない。
      S2 の答えは、ブラウザーの控えに残させない（U1 の NFR8.3 のまま）。
      ログインしていない人が S2 のアドレスを開くと、受注を示さず、ログインの画面に移す（U1 の入り口のまま）
    violation: なし
    source: [NFR8, U1 の BR9.1, FR5（ログインの受入条件）, Q9]
```

## 変更の記録

- 2026-12-24 見直し（review-01）の指摘 R-01 から R-05 を受けて、次の決まりを直した（Q10 から Q14）。
  - BR29.3：範囲に入るかを出荷日で判定することと、届け日が今日の例を足した。読めない値は StaffUI が省いて渡すことにし、実際に使った日を返すことを足した（R-04）
  - BR29.4：選んだ日を並びに足すのを StaffUI にした（R-04）
  - BR29.5：StaffUI が page を必ず渡すこと、51 件で page のない例、知らせの場所の文、0 件でも選ぶ部品と件数の文を示すことを足した（R-02、R-03）
  - BR30.1：入れ替えの中と外、選択欄を答えに合わせることと失敗したときに戻すこと、操作の場所の移し先、フォームが送る値を足した（R-01）
  - BR31.1：受注番号のリンクで一部を入れ替えることを足した（R-01）
  - BR31.4、BR32.1：HTTP の状態（404、500）と、一覧を読めないときに内容を読まないことを足した（R-05）
  - 戻すときは、この節の前の版（Q1 から Q9 だけで決めた版）の BR29.3 から BR32.1 に戻し、CT5 の「以下は U5 の機能の設計で足した決まり」も前の 5 行に戻す
