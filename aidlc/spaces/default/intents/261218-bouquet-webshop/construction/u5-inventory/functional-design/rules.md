# 業務の決まり（Rules）- U5 在庫と入荷予定の入力

U5 で足す決まりです。U1〜U4 の決まりは、そのまま守ります。番号は、U4 の続きの BR24 から始めます。「今日」は、操作の初めに 1 回だけ求めた日本時間の日付で、その操作の中では同じ日を使います（C0）。

```yaml
rules:
  - id: BR24.1
    statement: 数えた在庫の入力は、欄ごとに理由で示す
    category: validation
    applies_to: [ItemStock, StockLot]
    trigger: S-06 の「保存する」
    logic: 数えた日と、在庫の行を最後まで調べ、欄ごとに最初に当てはまった誤りを 1 つずつ、すべての欄の分を返す（C0）。同じ欄の中の順は、空、形、範囲、重なり、使える最後の日（BR24.2）。数えた日が誤りのときは、数えた日に頼る検査（入荷日が数えた日より前か、BR24.2）を行わず、数えた日の誤りだけを返す。理由は C0 の欄の理由で、数えた日は EMPTY、FORMAT、明日以降は TOO_LATE（detail に今日）。数量は、整数でないと FORMAT、負の数は OUT_OF_RANGE。入荷日は、空 EMPTY、形が違う FORMAT、数えた日以降は TOO_LATE（detail に数えた日の前日）、同じ入荷日が重なるときは 2 行目以降の行に DUPLICATE。行は 50 行まで、超えたら 51 行目に OUT_OF_RANGE（detail に 50）。行が 1 つもなければ、残りは 0 本として扱う（BR24.4）。数えた日は保存のたびに必須で、入荷予定だけの保存はできない。文章は interaction-spec の「入力の誤りの文章」による。50 行の上限と DUPLICATE の文章は interaction-spec にまだないので、Code Generation で足す
    violation: 保存せず INVALID_INPUT。画面の上に「n か所を直してください」、各欄の下に理由を出し、入力はすべて残す
    source: FR8.3, AC4.1.4
  - id: BR24.2
    statement: 使える最後の日を過ぎた在庫は、受け付けない
    category: validation
    applies_to: [StockLot]
    trigger: S-06 の「保存する」
    logic: 行ごとに、使える最後の日（入荷日 + 単品の今の品質維持日数。C3 が求める）を求め、数えた日より前なら断る。数量が 0 の行は在庫ではないので、この検査を受けない（品質維持日数を短くして古い行が過ぎたときは、その行を外すか 0 にすれば保存できる）。使える最後の日の計算は Catalog（C3）だけが行う（ADR-005）。例：品質維持日数 5、数えた日 12 月 21 日、入荷日 12 月 15 日なら、使える最後の日は 12 月 20 日で、断る
    violation: 保存せず INVALID_INPUT（その行の入荷日に OUT_OF_RANGE。detail に使える最後の日）
    source: FR8.8, AC4.1.3
  - id: BR24.3
    statement: 数え直して保存すると、前の在庫をすべて置き換える
    category: policy
    applies_to: [ItemStock, StockLot]
    trigger: S-06 の「保存する」
    logic: 保存した在庫の行が、その単品の在庫のすべてになる。前の行は足さず、残さない。数えた日は、前の数えた日より前でもよい（Q3）
    violation: なし
    source: FR8.7, AC4.1.2
  - id: BR24.4
    statement: 0 本の在庫を保存できる
    category: policy
    applies_to: [ItemStock]
    trigger: S-06 の「保存する」
    logic: 行が 1 つもない、またはすべての数量が 0 の保存は、有効。数えた日と更新した人を記録し、在庫推移は 0 本から始まる。行が 1 つもないときは、S-06 に「残りは 0 本として保存します」と出す
    violation: なし
    source: FR8.1, AC4.1.6
  - id: BR24.5
    statement: 今日の在庫がまだ入っていない単品に、印を出す
    category: policy
    applies_to: [ItemStock]
    trigger: S-06 を開く、単品の一覧を出す
    logic: IF 数えた日が今日でない（昨日以前、または一度も数えていない）THEN 単品の一覧に「今日は未入力」の印を付け、入力の画面に「今日の在庫がまだ入っていません」と出す。数えた日が今日なら出さない
    violation: なし
    source: FR8.5, AC4.1.5
  - id: BR24.6
    statement: 入荷日ごとの在庫に、使える最後の日を出す
    category: calculation
    applies_to: [StockLot]
    trigger: S-06 の表示、入荷日の入力
    logic: 使える最後の日 = 入荷日 + 単品の今の品質維持日数。保存した在庫の表示は、開くたびに、単品の今の値で求め直す。保存前の入力でも、入荷日を入れたその場で出す（求めるのは Catalog の C3 で、画面は計算しない。その場で出せない環境では、保存した後の表示で出す）。品質維持日数を直すと、次に開いたときの使える最後の日が変わる。更新した日時とスタッフの氏名も出す
    violation: なし
    source: FR8.4, AC4.1.1, AC1.2.2
  - id: BR25.1
    statement: 入荷予定の入力は、欄ごとに理由で示す
    category: validation
    applies_to: [ExpectedArrival]
    trigger: S-06 の「保存する」
    logic: 新しい件と、日付または数量を変えた件を調べ、欄ごとに最初に当てはまった誤りを 1 つずつ、すべての分を返す（C0）。同じ欄の順は、空、形、範囲。入荷する日は、空 EMPTY、形が違う FORMAT、昨日以前は TOO_EARLY（detail に今日）。数量は、整数でないと FORMAT、0 以下は OUT_OF_RANGE。件は、1 つの単品の保存の入力で 50 件まで（画面に出す件の数。数えた日より前で出していない件は数えない）で、超えた件に OUT_OF_RANGE（detail に 50）。変えていない過去の日付の件は調べない（BR25.2）
    violation: 保存せず INVALID_INPUT。入力はすべて残す
    source: FR8.2, FR8.10, AC4.2.1, AC4.2.2, AC4.2.5
  - id: BR25.2
    statement: 入荷予定は、あとから直せて、消せる。過去の日付の件は直せない
    category: policy
    applies_to: [ExpectedArrival]
    trigger: S-06 の「保存する」
    logic: 今日以降の件は、日付と数量を直せる。「削除する」で選んだ件だけが、保存のときに消える。入力にない件は消えず、残る（数えた日より前で画面に出していない件も、変わらない）。日付が今日より前の件は、直せない行として出し、削除もしない。誤って入れた過去の件は、在庫を数え直して数えた日をその後にすると、計算に入らなくなる
    violation: 過去の件を変える入力は、画面から送れない。直接送られたときは、その件を変えずに保存する。件の番号が、この単品の件でない、または存在しないときは、保存せず INVALID_INPUT（その行に FORMAT）
    source: FR8.9, AC4.2.4
  - id: BR25.3
    statement: 数えた日より前の入荷予定は、計算に入れず、消さずに残す
    category: constraint
    applies_to: [ExpectedArrival]
    trigger: 在庫の保存、C6 の読み取り、S-06 の表示
    logic: 数えた日より前の件は、データとして残す（Q2）。C6 は返さず、S-06 にも出さない。数えた日と同じ日の件は、返す、出す（FR8.2）。在庫の記録がない単品（一度も数えていない）は、件も持たないので、C6 は空を返す。数えた日を前の日に直して保存すると、これまで出ていなかった件が出て、計算に戻る（WF40）。見えない件は、保存で消えず、50 件の数にも入れない
    violation: なし
    source: FR8.7, FR8.2, C6, interaction-spec S-06
  - id: BR26.1
    statement: 在庫と入荷予定は、1 つの単品ごとに、まとめて保存する
    category: constraint
    applies_to: [ItemStock, StockLot, ExpectedArrival]
    trigger: S-06 の「保存する」
    logic: 在庫の行の置き換え、入荷予定の追加、修正、削除、更新者の記録を、1 つの保存のまとまりで行う。どれかに誤りがあれば、どれも保存しない。途中で失敗しても、何も残らない。版の番号の比べと書き込みは分けられない 1 つの操作で行う（読んでから書くまでの間にほかの人の保存が入らない）。記録のない単品（版 0）に 2 人が同時に初めて保存したときも、遅い方は失敗（`failed`）ではなく ALREADY_UPDATED として断る
    violation: 全体を取り消す
    source: NFR8, interaction-spec S-06
  - id: BR26.2
    statement: ほかの人が先に更新していたら、保存しない
    category: constraint
    applies_to: [ItemStock]
    trigger: S-06 の「保存する」
    logic: 画面を開いたときの版の番号と、今の版の番号が違えば保存しない。記録のない単品は版 0 で、画面を開いた後にほかの人が初めて保存していれば、違うものとして扱う。別の単品の保存とは、互いに待たず、断らない
    violation: ALREADY_UPDATED。更新した人の氏名と時刻を出し、入力は画面に残す。「最新の内容を見る」で最新の内容に入れ替え、自分の入力は直せない参考として残す
    source: FR8.6, AC4.3.1, AC4.3.2
  - id: BR26.3
    statement: 最後に更新した日時とスタッフを記録する
    category: policy
    applies_to: [ItemStock]
    trigger: 保存に成功したとき
    logic: 日時は保存のとき、スタッフは操作者の番号と、そのときの氏名の写し。氏名があとで変わっても、写しは変えない
    violation: なし
    source: FR8.5, AC4.1.1
  - id: BR26.4
    statement: 確かめる順番を決める
    category: policy
    applies_to: [ItemStock]
    trigger: S-06 の「保存する」
    logic: 1 操作者（仕入スタッフ）、2 単品がある（なければ NOT_FOUND）、3 版の番号（BR26.2）、4 入力の検査（BR24.1、BR25.1。BR24.2 の使える最後の日を含む）、5 保存（BR26.1）。版の違いは、入力の誤りより先に断る
    violation: それぞれの断り
    source: contract-summary C0（理由の種類）。順番はこの Unit の決め
  - id: BR27.1
    statement: 在庫と入荷予定の入力は、仕入スタッフだけが使える
    category: authorization
    applies_to: [ItemStock, ExpectedArrival]
    trigger: S-06 を開く、保存する
    logic: 仕入スタッフが使える。受注スタッフ、得意先、ログインしていない人は使えない。ほかの役割と同じ、使えない画面の応答にする（S-13、S-10、S-08）。S-06 のメニューの項目も、仕入スタッフだけに出す。在庫推移（U6）の画面は、受注スタッフも使える
    violation: U1 の入口が C0 の理由で断る。ログインしていないは NOT_LOGGED_IN または SESSION_EXPIRED、得意先は STAFF_ONLY、受注スタッフは ROLE_MISSING
    source: FR10.2, AC5.2.1, AC5.2.2, AC5.2.3
  - id: BR27.2
    statement: 存在しない単品の番号では、何も出さない
    category: validation
    applies_to: [ItemStock]
    trigger: S-06 の単品の選択、保存
    logic: ない番号、壊れた番号は、どちらも「見つかりません」と同じ応答にする。単品を選ばずに S-06 を開いたときは、一覧の先頭の単品を選んだ状態で出す。単品が 1 つもないときは「単品がありません。先に単品を登録してください」と出す
    violation: NOT_FOUND
    source: NFR5
  - id: BR27.3
    statement: 保存していない変更があるまま移るときは、確かめる
    category: policy
    applies_to: [ItemStock]
    trigger: S-06 で別の単品、メニューを選ぶ
    logic: 入力に変更があれば「保存していない変更があります」と小窓で出し、「この画面に残る」か「保存せずに移る」を選ばせる。変更がなければ、そのまま移る。画面が変更を見張れないとき（スクリプトなしの表示）は、確かめずに移る（変更は保存されない）
    violation: なし
    source: interaction-spec 補足
```

## 決まりの一覧

| 番号 | 決まり | 種類 |
| :--- | :--- | :--- |
| BR24.1 | 数えた在庫の入力は、欄ごとに理由で示す | validation |
| BR24.2 | 使える最後の日を過ぎた在庫は、受け付けない | validation |
| BR24.3 | 数え直して保存すると、前の在庫をすべて置き換える | policy |
| BR24.4 | 0 本の在庫を保存できる | policy |
| BR24.5 | 今日の在庫がまだ入っていない単品に、印を出す | policy |
| BR24.6 | 入荷日ごとの在庫に、使える最後の日を出す | calculation |
| BR25.1 | 入荷予定の入力は、欄ごとに理由で示す | validation |
| BR25.2 | 入荷予定は、あとから直せて、消せる。過去の日付の件は直せない | policy |
| BR25.3 | 数えた日より前の入荷予定は、計算に入れず、消さずに残す | constraint |
| BR26.1 | 在庫と入荷予定は、1 つの単品ごとに、まとめて保存する | constraint |
| BR26.2 | ほかの人が先に更新していたら、保存しない | constraint |
| BR26.3 | 最後に更新した日時とスタッフを記録する | policy |
| BR26.4 | 確かめる順番を決める | policy |
| BR27.1 | 在庫と入荷予定の入力は、仕入スタッフだけが使える | authorization |
| BR27.2 | 存在しない単品の番号では、何も出さない | validation |
| BR27.3 | 保存していない変更があるまま移るときは、確かめる | policy |

## Sources

- `requirements.md` の FR8、`stories.md` の US4.1〜US4.3、AC1.2.2、AC5.2.1〜AC5.2.3
- `inception/domain-design/components.md`（Inventory）、`inception/contract-design/contract-summary.md`（C0、C3、C6）
- `inception/refined-mockups/mockups.md` と `interaction-spec.md` の S-06
- `functional-design-questions.md`（Q1〜Q3）
