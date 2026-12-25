# 業務の決まり：U6 在庫推移

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U6 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR4 と「計算の手順」、[ストーリー](../../../inception/user-stories/stories.md)（stories）、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT8、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順と計算の例は [functional-spec.md](functional-spec.md) にあります。

[U1](../../u1-walking-skeleton/functional-design/rules.md) と [U2](../../u2-inventory/functional-design/rules.md) の決まりは続きます。ただし、U1 の「在庫推移」のまとまりのうち、簡単な計算と、計算していないものの知らせの 2 つは、この文書の決まりに置き換わります。未入力の花材を計算しないことと、結果を保存しないことは変わりません。番号が重ならないように、14 番台から始めます。

`source` の Q1 と Q2 は質問の回答、「要約」は、そのあとに確かめた要約です。

## Rules

```yaml
rules:
  - id: BR14.1
    statement: 見込みは、在庫の入力日から 1 日ずつ、廃棄、入荷、出庫、持ち越しの順に計算する
    category: calculation
    applies: DayFigure
    trigger: 在庫推移を開くとき
    logic: >
      在庫の入力日から、示す最後の日まで、日を飛ばさずに次の順で進める。
      (1) 使えなくなった入荷分の残りを除く（BR14.3）。(2) その日に入荷する分を足す（BR14.2）。
      (3) 前の日の不足とその日の出庫予定を足した本数を、入荷分から引く（BR14.4）。
      (4) 引ききれなければ、残った数をその日の不足とし、次の日へ持ち越す（BR14.5）。引ききれれば、残りの合計が見込みになる。
      返すのは今日以降の日だけとする
    violation: なし
    source: [FR4.6, FR4.10, 計算の手順]
  - id: BR14.2
    statement: 入荷する分は、その日に足す
    category: calculation
    applies: DayFigure
    trigger: 1 日を計算するとき
    logic: >
      在庫の行は、IF 入荷日が在庫の入力日と同じか前 THEN 計算の初めからあるものとする。ELSE 実際の入荷日に足す。
      入荷予定の行は、IF 入荷する日が今日以降 THEN その日に足し、その日の入荷予定の本数に入れる。ELSE 足さない（BR15.2）。
      在庫の行の本数は、入荷予定の本数には入れない。同じ日の入荷予定は、本数を合わせる
    violation: なし
    source: [FR4.2, FR4.3, FR4.5, 計算の手順]
  - id: BR14.3
    statement: 入荷分は使える最後の日まで使え、残りは次の日の廃棄になる
    category: calculation
    applies: DayFigure
    trigger: 1 日を計算するとき
    logic: >
      使える最後の日 = 入荷日 + 品質維持日数。品質維持日数は、今の登録の値を、すでにある入荷分にも使う。
      IF 使える最後の日が、計算している日より前 THEN その残りをすべて除き、その日の廃棄とする。
      在庫を入力した時点ですでに使えない分は、入力日の廃棄になる
    violation: なし
    source: [FR4.8, FR1.8, 計算の手順]
  - id: BR14.4
    statement: 出庫予定は、入荷日の古い入荷分から引く
    category: calculation
    applies: DayFigure
    trigger: 1 日を計算するとき
    logic: >
      前の日の不足とその日の出庫予定の合計を、その日に残っている入荷分から、入荷日の早い順に引く。
      出荷日が在庫の入力日より前の受注は引かない。今の在庫が、その出荷のあとに数えた本数だから
    violation: なし
    source: [FR4.6, FR4.7]
  - id: BR14.5
    statement: 足りない本数は、次の日へ持ち越し、次の入荷で埋める
    category: calculation
    applies: DayFigure
    trigger: 1 日を計算するとき
    logic: >
      IF 入荷分をすべて使っても引ききれない THEN 見込みを 0、残った数を不足とする。ELSE 不足は 0。
      在庫の入力日から昨日までに足りなかった分も持ち越し、今日の不足に含める
    violation: なし
    source: [FR4.9, 要約]

  - id: BR15.1
    statement: 今日より前に廃棄になった分は「期限切れ」とし、今日以降の廃棄予定に入れない
    category: calculation
    applies: MaterialProjection
    trigger: 在庫推移を開くとき
    logic: >
      期限切れ = 在庫の入力日から昨日までの各日に、廃棄として除いた本数の合計。
      今日除いた本数は、期限切れではなく、今日の廃棄予定とする。IF 期限切れが 1 以上 THEN「期限切れ 8 本」と示す
    violation: なし
    source: [FR4.15]
  - id: BR15.2
    statement: 日を過ぎた入荷予定は、見込みに足さず「入荷の確認待ち」とする
    category: calculation
    applies: UnconfirmedArrival
    trigger: 在庫推移を開くとき
    logic: >
      IF 入荷する日が今日より前で、本数が 1 以上 THEN 1 行ずつ、本数と日付を「入荷の確認待ち 15 本（12/18）」と示す。
      在庫が未入力の花材でも示す。0 本の予定は示さない
    violation: なし
    source: [FR4.5, 要約]
  - id: BR15.3
    statement: 在庫を最後に入力した日が今日でなければ「入力が古い」とする
    category: calculation
    applies: MaterialProjection
    trigger: 在庫推移を開くとき
    logic: IF countedAt の日が今日でない THEN 入力が古い。「入荷した」のあとも countedAt で決める。未入力の花材には付けない
    violation: なし
    source: [FR4.13]
  - id: BR15.4
    statement: 内訳の「現在の在庫」は、今日の朝の時点で残っているはずの本数とする
    category: calculation
    applies: LotFigure
    trigger: 在庫推移を開くとき
    logic: >
      昨日までの計算を終えたあとの、入荷分ごとの残りとする。期限切れは除き、今日の廃棄と今日の出庫はまだ引かない。
      今日の入荷日で「入荷した」を押した分も入れる。残りが 0 の入荷分は入れない。
      IF 使える最後の日が今日より前 THEN「今日廃棄」と文字で示す
    violation: なし
    source: [FR4.12, Q1, 要約]
  - id: BR15.5
    statement: 内訳の「入荷予定」は、示している期間に届く分を、日ごとに合わせて示す
    category: calculation
    applies: LotFigure
    trigger: 在庫推移を開くとき
    logic: 入荷する日が今日から期間の最後の日までの予定を、同じ日は 1 行に合わせ、使える最後の日を付ける。合計が 0 本の日は入れない
    violation: なし
    source: [FR4.12, 要約]
  - id: BR15.6
    statement: 在庫が未入力の花材は、出庫予定だけを示す
    category: policy
    applies: MaterialProjection
    trigger: 在庫推移を開くとき
    logic: >
      IF 在庫の記録がない THEN「在庫が未入力」と、期間の中の出庫予定だけを示す。見込み、不足、廃棄予定、入荷予定、期限切れ、入荷分は計算せず、0 本とも示さない。
      内訳では、日ごとの出庫予定のほかは「計算できません」と示す
    violation: なし
    source: [FR4.14, 要約]

  - id: BR16.1
    statement: 花材は、不足、廃棄、そのほかの順に並べる
    category: policy
    applies: ProjectionResult
    trigger: 在庫推移を開くときと、期間を変えたとき
    logic: >
      IF 示している期間に不足が 1 日でもある THEN 不足のまとまり。ELSE IF 廃棄予定が 1 日でもある THEN 廃棄のまとまり。ELSE そのほか。
      両方ある花材は、不足のまとまりに入れる。期限切れだけの花材と、在庫が未入力の花材は、そのほかに入れる。同じまとまりの中は、花材を登録した順にする
    violation: なし
    source: [FR4.11, mockups の S3, 要約]
  - id: BR16.2
    statement: 「不足か廃棄のある花材だけ」に絞り込める
    category: policy
    applies: ProjectionResult
    trigger: 絞り込みを選んだとき
    logic: >
      不足のまとまりと、廃棄のまとまりの花材だけを残す。残る花材がなければ「不足も廃棄もありません」と「絞り込みを解く」を示す
    violation: 絞り込みを表す決まった値のほかが届いたら、絞り込みなしとして扱う
    source: [FR4.11]
  - id: BR16.3
    statement: 絞り込みで外れた、在庫が未入力で出庫予定のある花材の数を示す
    category: policy
    applies: ProjectionResult
    trigger: 絞り込みを選んだとき
    logic: >
      IF 在庫が未入力で、期間の中の出庫予定が 1 本以上ある花材がある THEN 表の上に「ほかに、在庫が未入力で出庫予定のある花材が 1 種類あります」と示す。
      残る花材がないときも示す。絞り込んでいないときは、その花材が一覧にあるので示さない
    violation: なし
    source: [FR4.14, Q2]
  - id: BR16.4
    statement: 期間は 7 日間で、30 日間まで延ばせる
    category: policy
    applies: ProjectionResult
    trigger: 在庫推移を開くときと、期間を選んだとき
    logic: >
      今日を 1 日目とする。初めは 7 日間とし、選べるのは 7 日間と 30 日間だけとする。期間を変えても、同じ日の本数は変わらない。
      並び順と絞り込みは、示している期間で決め直す
    violation: 7 と 30 のほかの値が届いたら、7 日間として扱う
    source: [FR4.10, 要約]

  - id: BR17.1
    statement: 不足と廃棄は、文字と本数で示す
    category: policy
    applies: 在庫推移の画面
    trigger: 在庫推移を示すとき
    logic: >
      見込みの欄は、本数か「不足 4」のどちらかを示す。IF その日の廃棄予定が 1 以上 THEN その下に「廃棄 10」を足す。不足と廃棄が同じ日にあれば、両方を示す。
      色だけで区別しない
    violation: なし
    source: [FR4.11, NFR9, interaction-spec の在庫推移の表]
  - id: BR17.2
    statement: 花材を選ぶと、その花材の内訳を表の下に示す
    category: policy
    applies: 在庫推移の画面
    trigger: 花材名を押したとき
    logic: >
      日ごとの廃棄予定、入荷予定、出庫予定、見込みと、入荷分ごとの入荷日、種類、本数、使える最後の日を示す。0 本は「0」と示し、空欄にしない。
      期限切れがあれば示す。一度に示すのは 1 つの花材だけとし、別の花材を選ぶと入れ替える。同じ花材をもう一度押すと閉じる。
      期間や絞り込みを変えて、選んだ花材が一覧から消えたら閉じる
    violation: 一覧にない花材の番号が届いたら、内訳を示さない
    source: [FR4.12, interaction-spec の在庫推移の表, 要約]
  - id: BR17.3
    statement: 期間、絞り込み、選んだ花材は、画面のアドレスに残す
    category: policy
    applies: 在庫推移の画面
    trigger: 期間、絞り込み、花材を選んだとき
    logic: >
      選ぶとすぐに表示を変える。開き直すと、同じ選び方で、新しく計算した結果を示す。メニューから開いたときは、7 日間、絞り込みなし、花材なしに戻す。
      アドレスに入れるのは、期間、絞り込み、花材の番号だけとする
    violation: なし
    source: [NFR8, 要約]
  - id: BR17.4
    statement: 発注する操作と、発注数の提案を置かない
    category: constraint
    applies: 在庫推移の画面
    trigger: 在庫推移を示すとき
    logic: 見込みと内訳だけを示す。何本を発注するかは示さない
    violation: なし
    source: [FR4.17]
  - id: BR17.5
    statement: 直す必要があるところから、その花材の在庫と入荷予定の画面へ進める
    category: policy
    applies: 在庫推移の画面
    trigger: 「入荷の確認待ち」か「在庫を入力する」を押したとき
    logic: その花材を選んだ状態で、在庫と入荷予定の画面を開く。在庫推移からは、在庫も入荷予定も変えない
    violation: なし
    source: [mockups の S3]
```

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 計算 | BR14.1 から BR14.5 | 廃棄、入荷、出庫、持ち越しの順。古い入荷分から使う |
| 判定と内訳 | BR15.1 から BR15.6 | 期限切れ、入荷の確認待ち、入力が古い、朝の時点の本数、未入力 |
| 並びと期間 | BR16.1 から BR16.4 | 不足、廃棄、そのほかの順。絞り込み、未入力の知らせ、7 日間と 30 日間 |
| 画面 | BR17.1 から BR17.5 | 文字での示し方、内訳、アドレス、発注しない、次に進む先 |
