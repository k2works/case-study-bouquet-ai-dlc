# 業務の決まり：U2 在庫と入荷予定

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U2 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）、[ストーリー](../../../inception/user-stories/stories.md)（stories）、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

[U1 の決まり](../../u1-walking-skeleton/functional-design/rules.md)は、そのまま続きます。在庫の保存は「在庫」のまとまり、失敗、日時、入力の共通の決まりは「共通」のまとまりにあります。番号が重ならないように、U2 の決まりは 10 番台から始めます。

`source` の Q1 と Q2 は質問の回答、「要約」は、そのあとに確かめた要約です。

## Rules

```yaml
rules:
  - id: BR10.1
    statement: 入荷予定の行は、日と本数が正しいときだけ保存する
    category: validation
    applies: PlannedArrival
    trigger: 入荷予定を保存するとき
    logic: >
      日か本数が空なら required。本数が 0 以上の整数でなければ notNonNegativeInteger。
      新しい行か、日か本数を直した行の日が、今日より前なら pastDate。
      見つかった誤りを、行の番号を付けてすべて返す。1 つでもあれば、どの行も保存しない
    violation: >
      invalidInput。文は「入荷する日を選んでください」「本数は 0 以上の整数で入力してください」
      「入荷する日は、今日からの日を選んでください」。元の入荷予定は変えない
    source: [FR4.2, FR4.16, Q1]
  - id: BR10.2
    statement: 同じ日の行は、別々の予定として保存する
    category: policy
    applies: ArrivalPlan
    trigger: 入荷予定を保存するとき
    logic: 同じ日の行が 2 つ以上あっても、誤りにせず、足し合わせもしない。「入荷した」は 1 行ずつ行う
    violation: なし
    source: [FR4.2, Q1]
  - id: BR10.3
    statement: 入荷予定を保存すると、送った行の並びに置き換わる
    category: policy
    applies: ArrivalPlan
    trigger: 入荷予定を保存するとき
    logic: >
      番号のある行は、番号を変えずに日と本数を直す。番号のない行は、新しい番号を付けて足す。送られなかった行は消す。
      1 行もなければ、予定のない状態になる。changedAt を now にし、version を 1 増やす。在庫と countedAt は変えない
    violation: 故障のときは、前の入荷予定のまま変えない
    source: [FR4.2, NFR3, NFR4]
  - id: BR10.4
    statement: 日を過ぎた予定は、そのまま残すか、除くことだけができる
    category: constraint
    applies: PlannedArrival
    trigger: 入荷予定を保存するとき
    logic: IF 保存済みの行の日が今日より前 THEN 日も本数も前と同じなら受け付け、どちらかが違えば pastDate とする。開いたあとで日付が変わり、過ぎた行も同じに扱う
    violation: invalidInput。「入荷する日は、今日からの日を選んでください」。画面では、過ぎた行を文字で示し、欄を出さない
    source: [FR4.5, FR4.16, 要約]
  - id: BR10.5
    statement: 今日より前の日の予定は「入荷の確認待ち」と示す
    category: calculation
    applies: PlannedArrival
    trigger: 在庫と入荷予定の画面を開くとき
    logic: IF expectedOn が今日より前 THEN 日、本数、「入荷の確認待ち」を文字で示す。今日の予定は確認待ちにしない
    violation: なし
    source: [FR4.5]
  - id: BR10.6
    statement: ほかの人が在庫に移したか消した行は、入荷予定に保存し直さない
    category: constraint
    applies: PlannedArrival
    trigger: 入荷予定を保存するとき
    logic: IF 送られた行の番号が、今の入荷予定にない THEN その行を arrivalGone とし、何も保存しない。なくなった番号の行を、新しい行として足さない
    violation: invalidInput。画面では、先に変更があった知らせの中でその行に印を付け、保存し直すときに送らない（BR12.3）
    source: [NFR3, NFR4, Q2]

  - id: BR11.1
    statement: 「入荷した」は、予定の 1 行を消し、本数を在庫に足す
    category: policy
    applies: Stock、ArrivalPlan
    trigger: 入荷の窓で「在庫に移す」を押したとき
    logic: >
      在庫に足すことと予定を消すことを、ひとまとまりで行う。在庫に同じ入荷日の行があれば、その本数に足し、なければ新しい行を作る。
      本数が予定と違っても、予定は全部消え、残りの予定は作らない
    violation: 故障のときは、在庫も予定も変えない
    source: [FR4.3, NFR3, 要約]
  - id: BR11.2
    statement: 「入荷した」では、在庫を入力した日時を変えない
    category: constraint
    applies: Stock
    trigger: 「入荷した」を反映するとき
    logic: countedAt はそのまま残す。在庫に足したときは Stock の、予定を消したときは ArrivalPlan の、changedAt を now にして version を 1 増やす
    violation: なし
    source: [FR4.3, NFR4]
  - id: BR11.3
    statement: 入荷日が在庫の入力日と同じか前なら、もう数えたかの答えを求める
    category: policy
    applies: Stock
    trigger: 「入荷した」を反映するとき
    logic: >
      IF 本数が 1 以上で、arrivedOn が countedAt の日と同じか前 THEN 答えが要る。答えがなければ、何も変えずに countedAnswerRequired を返す。
      「もう数えた」なら予定だけを消し、在庫は変えない。「まだ数えていない」なら在庫に足して予定を消す。
      ELSE 尋ねず、在庫に足して予定を消す（0 本なら BR11.5 のとおり）。要らない答えが付いていても使わない
    violation: countedAnswerRequired。画面は「12/18 に在庫を入力したときに、この花材をもう数えましたか」と尋ねる
    source: [FR4.4]
  - id: BR11.4
    statement: 「入荷した」の入荷日と本数は、正しいときだけ受け付ける
    category: validation
    applies: Lot
    trigger: 「入荷した」を反映するとき
    logic: 入荷日か本数が空なら required。本数が 0 以上の整数でなければ notNonNegativeInteger。入荷日が今日より後なら futureDate。見つかった誤りをすべて返す。在庫に足した本数が、扱える整数の上限を超えるときも、本数の notNonNegativeInteger とする
    violation: >
      invalidInput。文は「入荷日を選んでください」「本数は 0 以上の整数で入力してください」
      「在庫の入荷日は、今日までの日を選んでください」。在庫も予定も変えない
    source: [FR4.3, FR4.16]
  - id: BR11.5
    statement: 0 本で移したときは、予定だけを消す
    category: policy
    applies: Stock
    trigger: 「入荷した」を反映するとき
    logic: IF 本数が 0 THEN 予定を消し、在庫の行、changedAt、version は変えない。もう数えたかは、どちらでも結果が同じなので尋ねない
    violation: なし
    source: [FR4.3, 要約]
  - id: BR11.6
    statement: 在庫が未入力の花材では、「入荷した」を受け付けない
    category: constraint
    applies: Stock
    trigger: 「入荷した」を押すときと、反映するとき
    logic: IF Stock の記録がない THEN 何も変えず stockNotEntered を返す。画面は窓を開かない
    violation: stockNotEntered。「先に、現在の在庫を入力してください」と示す
    source: [FR4.14, mockups の前提]
  - id: BR11.7
    statement: 1 つの予定は、1 回だけ在庫に移せる
    category: constraint
    applies: PlannedArrival
    trigger: 「入荷した」を反映するとき
    logic: IF その番号の予定が今ない THEN 何も変えず arrivalGone を返す。版の番号の違いより先に確かめる。続けて 2 回押しても、足すのは 1 回だけになる
    violation: arrivalGone。「この予定は、もう在庫に移されたか、消されています」と示し、今の内容を読み直す
    source: [NFR3, 要約]
  - id: BR11.8
    statement: 窓を開いている間に在庫か入荷予定が変わっていたら、移さない
    category: constraint
    applies: Stock、ArrivalPlan
    trigger: 「入荷した」を反映するとき
    logic: IF 在庫か入荷予定の版の番号が、画面を開いたときと違う THEN 何も変えず、違っていたほうの今の内容と changedAt を返す。両方違えば両方を返す
    violation: conflict。「ほかの人が先に直していました。在庫に移していません」と示し、窓を閉じて今の内容を示す。窓からやり直す
    source: [NFR4, 要約]

  - id: BR12.1
    statement: 在庫と入荷予定は、別々に先の変更を確かめる
    category: constraint
    applies: Stock、ArrivalPlan
    trigger: 在庫か入荷予定を保存するとき
    logic: 在庫の保存は Stock の、入荷予定の保存は ArrivalPlan の版の番号だけを比べる。違えば何も変えず、今の内容と changedAt を返す。記録がないときの番号は 0 とする
    violation: conflict
    source: [NFR4]
  - id: BR12.2
    statement: 先に変更があったときは、今の内容と自分の入力を並べて示し、選んでもらう
    category: policy
    applies: 在庫と入荷予定の画面
    trigger: 在庫か入荷予定の保存で conflict が返ったとき
    logic: >
      「保存していません」、先に直された日時、今の内容、自分の入力を並べて示す。
      「今の在庫を読み込む」（入荷予定では「今の入荷予定を読み込む」）なら、自分の入力を捨てて今の内容を欄に入れる。
      「自分の入力で保存し直す」なら、示した今の内容の版の番号で保存する。自分の入力にない行は消えることを、そばに示す。
      その間にまた変わっていたら、新しい今の内容で、もう一度知らせる
    violation: なし
    source: [NFR4]
  - id: BR12.3
    statement: 自分の入力のうち、もうない予定の行には印を付け、保存し直すときに送らない
    category: policy
    applies: 在庫と入荷予定の画面
    trigger: 入荷予定の保存で conflict が返ったとき
    logic: >
      自分の入力の行の番号が、今の内容になければ「12/19 の 20 本は、もう在庫に移されたか、消されています。この行は保存しません」と示す。
      日と本数は、画面を開いたときの値で示す。
      「自分の入力で保存し直す」では、その行を除いたほかの行だけを送る
    violation: なし
    source: [NFR3, NFR4, Q2]

  - id: BR13.1
    statement: 入力の誤りは、枠の先頭と、欄のすぐ下の両方に示す
    category: policy
    applies: 在庫と入荷予定の画面、入荷の窓
    trigger: 在庫、入荷予定、「入荷した」で invalidInput が返ったとき
    logic: 枠ごとに「2 か所を直してください」と、欄へ進む一覧を示し、一覧に操作の場所を移す。欄のすぐ下にも同じ文を示す。入力はそのまま残す
    violation: なし
    source: [FR4.16, NFR9]
  - id: BR13.2
    statement: 保存や「入荷した」をしても、ほかに入れた保存前の内容は消さない
    category: policy
    applies: 在庫と入荷予定の画面
    trigger: 片方の枠を保存したときと、「入荷した」を反映したとき
    logic: >
      片方の枠の保存では、もう片方の枠の入力と、覚えた版の番号を残す。「入荷した」では、入荷予定のほかの行の入力を残し、
      在庫と入荷予定の版の番号を、返ってきた新しい番号にする。失敗したときも、すべての入力を残す
    violation: なし
    source: [NFR11, 要約]
  - id: BR13.3
    statement: 保存していない入力があるときは、移る前に確かめる
    category: policy
    applies: 在庫と入荷予定の画面
    trigger: 花材の切り替え、画面の中のリンク、ログアウトを押したとき
    logic: >
      IF どちらかの枠が、読み込んだときの内容と違う THEN 「保存していない入力があります」の窓を出し、「この画面に残る」か「保存せずに移る」を選んでもらう。
      残るを選んだら、花材の選択欄も元に戻す。ブラウザーを閉じるときや戻るときは、ブラウザーの標準の確認に任せる
    violation: なし
    source: [interaction-spec の確認の窓, 要約]
  - id: BR13.4
    statement: 「入荷した」は、保存済みの行で、在庫の枠に保存前の入力がないときだけ押せる
    category: constraint
    applies: 在庫と入荷予定の画面
    trigger: 入荷予定の行を示すときと、欄を直したとき
    logic: >
      IF その行が新しいか、直している途中 THEN 押せなくし「保存すると押せます」と示す。
      IF 在庫の枠に保存していない入力がある THEN 押せなくし「現在の在庫を保存するか、入力を元に戻すと押せます」と示す。
      欄を元の値に戻せば、また押せる
    violation: なし
    source: [interaction-spec の入荷の窓]
  - id: BR13.5
    statement: 在庫を最後に入力した日が今日でなければ「入力が古い」と示す
    category: calculation
    applies: 在庫と入荷予定の画面
    trigger: 在庫と入荷予定の画面を開くとき
    logic: IF countedAt の日が今日より前 THEN 最後の入力の日時のそばに「入力が古い」と示す。「入荷した」のあとも、countedAt で決める
    violation: なし
    source: [FR4.13]
```

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 入荷予定 | BR10.1 から BR10.6 | 行の検査、同じ日の行、置き換え、過ぎた行、確認待ち、もうない行 |
| 入荷した | BR11.1 から BR11.8 | 在庫に足して予定を消す、入力した日時は変えない、もう数えたか、1 回だけ |
| 先の変更 | BR12.1 から BR12.3 | 別々に確かめる、並べて示す、もうない行は送らない |
| 画面 | BR13.1 から BR13.5 | 誤りの示し方、入力を残す、移る前の確かめ、押せる条件、入力が古い |
