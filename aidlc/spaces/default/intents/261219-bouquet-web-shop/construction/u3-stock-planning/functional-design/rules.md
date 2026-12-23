# U3 の業務の決まり

前提とした文書: `entities.md`（U3）、`requirements.md`（FR4、FR9、FR13）、`stories.md`（US1.5、US3.1 から US3.4、US4.6、US8.1、US8.2）、`contract-summary.md`（K5、K6）、`functional-design-questions.md`（Q1 から Q5 の回答は、すべて A）。

番号は、Unit ① と ② の続きの BR13 から付ける。日別の在庫予定の計算（BR5.x）は Unit ① の決まりで、U3 は変えない。

## 機械が読む一覧

```yaml
rules:
  - id: BR13.1
    statement: 使い始めの在庫は、入荷日と本数で登録する。入荷日は今日以前でなければならない
    category: validation
    applies_to: [StockLot]
    trigger: 使い始めの在庫を登録する
    logic: IF 入荷日が今日より後 THEN 断る。そうでなければ、origin が initial の入荷分を作り、期限を「入荷日 + 単品の品質維持可能日数」とし、kind が initial の増減を 1 件残す。本数は 1 以上
    violation: "invalid-input。「入荷日は今日以前の日を入れてください。」「本数は 1 以上を入れてください。」"
    source: [AC1.5.1, AC1.5.2, FR9.1]
  - id: BR13.2
    statement: 使い始めの入荷日が昨日以前でも、今日の行から数える
    category: calculation
    applies_to: [StockLot]
    trigger: 在庫予定を見る
    logic: 入荷日が過ぎた入荷分は、「1 日前の入荷分」として今日の行から始める。計算は BR5.x のとおり
    violation: なし
    source: [AC1.5.1]
  - id: BR13.3
    statement: 期限を過ぎた入荷分は、使える在庫に数えず、廃棄の記録を促す
    category: calculation
    applies_to: [StockLot]
    trigger: 在庫予定を見る、今日の作業を開く
    logic: IF 期限が今日より前で、残りが 1 以上 THEN 使える在庫に数えず、expiredUnrecorded に足す。S2 と S3-1 に示す
    violation: なし
    source: [AC1.5.3, FR4.9]
  - id: BR14.1
    statement: 廃棄は、入荷分と本数を選んで記録する。本数は 1 以上、残り以下
    category: validation
    applies_to: [StockLot, StockChange]
    trigger: 廃棄を記録する
    logic: IF 本数が残りを超える THEN 断り、残りを示す。そうでなければ、残りから本数を引き、kind が disposed の増減を 1 件残す。版が違えば、先に変わったこととして断る
    violation: "invalid-input。「残りは 90 本です。」、changed-by-other"
    source: [AC8.1.2, AC8.1.3, FR13.1]
  - id: BR14.2
    statement: 廃棄の画面は、期限を迎えたものと過ぎたものを見分けられる形で示す
    category: policy
    applies_to: [StockLot]
    trigger: 廃棄の画面を開く
    logic: 期限が今日の入荷分と、期限が過ぎた入荷分を、文字で区別して示す。期限が過ぎたものを先に、次に入荷日の古い順。50 件ずつ。残りが 0 のものは示さない
    violation: なし
    source: [AC8.1.1]
  - id: BR14.3
    statement: 廃棄の記録の日付は、記録した日（日本時間）に決まる。選べない
    category: policy
    applies_to: [StockChange]
    trigger: 廃棄、在庫数の修正を記録する
    logic: businessDate は記録した時刻の日本時間の日付とする。画面にも命令にも、日付を入れる欄はない
    violation: なし
    source: [Q4, FR13.1]
  - id: BR14.4
    statement: 廃棄は取り消せない。間違えたら、在庫数の修正で戻す
    category: policy
    applies_to: [StockChange]
    trigger: 廃棄を間違えて記録した
    logic: 取り消しの操作は作らない。在庫数の修正で、理由を「数え違い」にして本数を戻す。どちらの記録も残る
    violation: なし
    source: [Q3]
  - id: BR15.1
    statement: 在庫数の修正は、入荷分の残りを、数え直した本数に直す。理由は「傷み」か「数え違い」
    category: validation
    applies_to: [StockLot, StockChange]
    trigger: 在庫数を修正する
    logic: >
      新しい本数は 0 以上で、今の残りと同じならば断る。
      IF 理由が「傷み」 THEN 新しい本数は今の残りより少なくなければならず、kind が damaged の増減を残す。
      IF 理由が「数え違い」 THEN 増やしても減らしてもよく、kind が miscounted の増減を残す。
      理由が選ばれていなければ断る。版が違えば、先に変わったこととして断る。
    violation: "invalid-input。「理由を選んでください。」「傷みで増やすことはできません。」「本数が変わっていません。」、changed-by-other"
    source: [AC4.6.1, AC4.6.2, FR9.3, Q1, Q2]
  - id: BR15.2
    statement: 修正で、入荷した本数を超えて増やしてよい
    category: policy
    applies_to: [StockLot]
    trigger: 在庫数を修正する
    logic: receivedQuantity は変えない。remainingQuantity だけが、入荷した本数を超えることがある
    violation: なし
    source: [Q2]
  - id: BR15.3
    statement: 修正で不足が生じたら、不足の知らせが出る
    category: policy
    applies_to: [Shortage, TodayNotice]
    trigger: 在庫数の修正を保存した後に、S2 と S3-1 を開く
    logic: 不足は保存せず、読むたびに決めるため、修正の後に開けば、新しい不足が示される。修正の確定の画面に、不足が生じたことと、その単品の S3-1 へのリンクを示す
    violation: なし
    source: [AC4.6.3]
  - id: BR15.4
    statement: 修正の記録に、前と後の本数、理由、担当者、日時が残る
    category: constraint
    applies_to: [StockChange]
    trigger: 在庫数を修正する
    logic: StockChange に、quantityBefore、quantityAfter、kind、staffId を残し、操作の記録（K9）に、理由と本数を残す
    violation: なし
    source: [AC4.6.4, FR15.1]
  - id: BR15.5
    statement: 廃棄と修正と使い始めの登録は、ログインした社内の担当者なら誰でもできる
    category: authorization
    applies_to: [StockLot]
    trigger: 廃棄、修正、使い始めの登録の入口を呼ぶ
    logic: 管理者であることは求めない。ログインしていなければ、ログインの画面へ。記録には担当者を残す
    violation: なし
    source: [Q5]
  - id: BR15.6
    statement: 同じ入荷分への操作は、順番に行う。先に変わっていたら、後の人に知らせる
    category: constraint
    applies_to: [StockLot]
    trigger: 廃棄、修正を保存する
    logic: 入荷分の版を確かめ、違えば何も変えずに断る。同じ単品の操作は、K5 のとおり順番に行い、在庫を負にしない
    violation: "changed-by-other。「先に変わっています。最新の本数を確かめてください。」"
    source: [NFR7, NFR8]
  - id: BR16.1
    statement: 廃棄率は、期間の廃棄本数を、期間の入荷本数で割って、小数 1 桁で示す
    category: calculation
    applies_to: [DisposalRateReport]
    trigger: 廃棄率を集計する
    logic: 入荷本数は、origin が purchase の入荷分で、入荷日が期間の中にあるものの receivedQuantity の合計。廃棄本数は、origin が purchase の入荷分で、記録した日が期間の中にある disposed の本数と、damaged で減らした本数の合計。期間より前に入荷した入荷分の廃棄も、記録した日が期間の中なら数える（入荷本数には入らないため、率が 100% を超えることがある）。全体と、単品ごとに示す
    violation: なし
    source: [AC8.2.1, FR13.2]
  - id: BR16.2
    statement: 期間の入荷が 0 本なら、廃棄率は「計算できません」と示す
    category: calculation
    applies_to: [DisposalRateReport]
    trigger: 廃棄率を集計する
    logic: IF 入荷本数が 0 THEN 率は空にし、「計算できません」と示す。廃棄本数は示す
    violation: なし
    source: [AC8.2.2]
  - id: BR16.3
    statement: 使い始めに登録した在庫は、入荷本数にも廃棄本数にも含めない
    category: calculation
    applies_to: [DisposalRateReport]
    trigger: 廃棄率を集計する
    logic: origin が initial の入荷分は、廃棄しても修正しても、集計に入れない
    violation: なし
    source: [AC8.2.3]
  - id: BR16.4
    statement: 期間の両端の日を含める。日の境目は日本時間
    category: calculation
    applies_to: [DisposalRateReport]
    trigger: 廃棄率を集計する
    logic: from 以上、to 以下。from が to より後なら断る。数え違いは、集計に入れない
    violation: "invalid-input。「期間の始めは、終わりより前の日にしてください。」"
    source: [AC8.2.4, Q1]
  - id: BR17.1
    statement: 不足ごとに、発注の最終日を示す。今日が最終日以前なら「いつまでに発注が必要か」、過ぎていたら「発注しても間に合わない」と、影響を受ける受注を示す
    category: calculation
    applies_to: [Shortage]
    trigger: 在庫予定、今日の作業を開く
    logic: orderDeadline = 不足の日 − 単品の発注リードタイム。inTime = 今日が orderDeadline 以前。IF inTime が「いいえ」 THEN affectedOrders を示す。2 つは文字と記号で区別する
    violation: なし
    source: [AC3.3.1, AC3.3.2, AC3.3.3, FR4.10]
  - id: BR17.2
    statement: 影響を受ける受注は、不足の日にその単品を使う受注の注文番号で示す
    category: policy
    applies_to: [Shortage]
    trigger: 発注に間に合わない不足を示す
    logic: 注文番号の順。受注を開くリンクは、U5 が足す。U3 は番号だけを示す
    violation: なし
    source: [AC3.3.2, 補足]
  - id: BR17.3
    statement: 発注を記録して不足が消えたら、不足の一覧から消える
    category: calculation
    applies_to: [Shortage]
    trigger: U4 が putPlannedArrival を呼んだ後に開く
    logic: 不足は保存せず、読むたびに決めるため、入荷予定が足りれば消える。U3 は、決まりを足さない
    violation: なし
    source: [AC3.3.4]
  - id: BR17.4
    statement: 不足の一覧は、間に合わないものを先に、次に発注の最終日の近い順に返す
    category: policy
    applies_to: [Shortage]
    trigger: listShortages を呼ぶ（K6）
    logic: 同じ最終日は単品コード、日付の順。単品を指定しなければ全単品。days は 1 から 90
    violation: "invalid-input"
    source: [AC3.4.2, K6]
  - id: BR17.5
    statement: 試算（simulate）は、何も保存せず、K5 の getForecast と同じ計算を使う
    category: calculation
    applies_to: [Shortage]
    trigger: U4、U5 が simulate を呼ぶ（K6）
    logic: 変える内容（使用予定の追加、ある受注の使用予定の除外、入荷予定の置き換えと除外）を、読んだ予定の上に重ねて計算し、変える前と後の不足と廃棄の見込みを返す
    violation: なし
    source: [K6]
  - id: BR18.1
    statement: 今日の作業の不足は、間に合わないものを先頭に、残りを発注の最終日が近い順に示す
    category: policy
    applies_to: [TodayNotice]
    trigger: 今日の作業を開く
    logic: 同じ最終日は、単品コードの順。各不足に、単品名、日付、本数を示し、在庫予定へのリンクを付ける。種類ごとに 10 件まで示し、残りは各画面で見る
    violation: なし
    source: [AC3.4.1, AC3.4.2]
  - id: BR18.2
    statement: 得意先の注文で生じた不足は、読むたびに今日の作業に加わる
    category: policy
    applies_to: [TodayNotice]
    trigger: 今日の作業を開く
    logic: 不足は保存せず、使用予定を含めて決めるため、U5 が使用予定を登録すれば、加わる
    violation: なし
    source: [AC3.4.3, FR3.8]
  - id: BR18.3
    statement: 今日の作業は、知らせの種類を後から足せる形で作る
    category: policy
    applies_to: [TodayNotice]
    trigger: U4、U5、U7 が知らせを足す
    logic: >
      K10 の registerNoticeSource と registerTodayCount の形で作る。種類ごとに order を持ち、小さい順に並べる。
      U3 は、間に合わない不足（10）、間に合う不足（20）、期限（40）を作る。ほかの種類と今日の予定の件数は、U4、U5、U7 が足す。
      load は 10 件までを返し、total に全部の数を入れる。
    violation: なし
    source: [AC3.4.4, AC3.4.5, K10]
  - id: BR18.4
    statement: 1 つの種類が読み込めなくても、ほかの知らせは出す
    category: constraint
    applies_to: [TodayNotice]
    trigger: 今日の作業を開く
    logic: 失敗した種類は「読み込めませんでした」と示し、読み直すボタンを出す。失敗を黙って飲み込まず、記録に残す
    violation: なし
    source: [K10, NFR3]
  - id: BR19.1
    statement: 在庫予定の一覧は、初めは 14 日分で、日数を 90 日まで選べる。91 日は選べない
    category: validation
    applies_to: [Shortage]
    trigger: 在庫予定を開く、日数を変える
    logic: days は 1 から 90。範囲を外れたら断る。単品は、停止中も含め、単品コードの順に示す。100 種までは 1 画面
    violation: "invalid-input。「日数は 1 から 90 の間で選んでください。」"
    source: [AC3.1.1, AC3.1.3, FR4.1]
  - id: BR19.2
    statement: 不足のある日と、廃棄の見込みがある日を、文字と記号で目立たせる
    category: policy
    applies_to: [Shortage]
    trigger: 在庫予定を示す
    logic: 色だけで区別せず、不足は「不足」と記号、廃棄の見込みは「廃棄」と記号を付ける
    violation: なし
    source: [AC3.1.2, FR4.7]
  - id: BR19.3
    statement: 単品が 1 つもなければ、まだ登録がないことと、基本情報への案内を示す
    category: policy
    applies_to: [Shortage]
    trigger: 在庫予定を開く
    logic: 案内に、S8 への入口を付ける
    violation: なし
    source: [AC3.1.4]
  - id: BR19.4
    statement: 在庫予定から、廃棄の記録、在庫数の修正、廃棄率の集計に進める
    category: policy
    applies_to: [Shortage]
    trigger: 単品の日別の表を開く
    logic: 発注へのボタンは U4 が足す。U3 は、廃棄の記録（S3-2）、在庫数の修正（S3-3）、廃棄率の集計（S3-4）へのリンクを置く
    violation: なし
    source: [AC3.2.4, FR4.2]
  - id: BR20.1
    statement: 廃棄、修正、使い始めの登録は、操作の記録に残し、秘密の値や個人の情報を残さない
    category: constraint
    applies_to: [StockChange]
    trigger: 廃棄、修正、使い始めの登録
    logic: 操作の種類、単品コード、入荷分の番号、前と後の本数、理由を残す。担当者の氏名は残さず、担当者の ID だけにする
    violation: なし
    source: [FR15.1, NFR4]
```

## 規則の一覧

| 番号 | 中身 | 出どころ |
|---|---|---|
| BR13.1〜BR13.3 | 使い始めの在庫と、期限切れ | AC1.5.1〜AC1.5.3 |
| BR14.1〜BR14.4 | 廃棄 | AC8.1.1〜AC8.1.3、Q3、Q4 |
| BR15.1〜BR15.6 | 在庫数の修正、権限、同時の操作 | AC4.6.1〜AC4.6.4、Q1、Q2、Q5 |
| BR16.1〜BR16.4 | 廃棄率 | AC8.2.1〜AC8.2.4 |
| BR17.1〜BR17.5 | 不足と発注の最終日 | AC3.3.1〜AC3.3.4 |
| BR18.1〜BR18.4 | 今日の作業 | AC3.4.1〜AC3.4.5 |
| BR19.1〜BR19.4 | 在庫予定の一覧 | AC3.1.1〜AC3.1.4、AC3.2.4 |
| BR20.1 | 操作の記録 | FR15 |
