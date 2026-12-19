# U1 の業務の決まり

前提とした文書: `unit-of-work.md`（U1）、`unit-of-work-story-map.md`、`components.md`、`requirements.md`（FR と NFR の番号）、`stories.md`（AC の番号）、`contract-summary.md`（K1 から K5）、`mockups.md`（画面の文）。Q 番号は `functional-design-questions.md` の回答、「補足」は、上流の文書に決まりがなく、この段階で AI が補った扱いを指す。BR3.2、BR3.3、BR3.6、BR5.9 は文書を作る前の確認で本人に示した。ほかは、この文書で初めて示す。

## 機械が読む決まり

```yaml
rules:
  # 1. 入力と登録に共通する決まり
  - id: BR1.1
    statement: 入力は、確かめる前に形をそろえる
    category: validation
    applies_to: [Supplier, Item, Product, StaffMember]
    trigger: 保存する、または命令を実行する
    logic: 文字は前後の空白を除く。数とコードは、全角の英数字とハイフンを半角に直す。単品コードと商品コードは大文字に、担当者 ID は小文字に直す。空白だけの入力は空とみなす。パスワードは何も直さない
    violation: なし
    source: [Q1, interaction-spec の「入力」]
  - id: BR1.2
    statement: 誤りは、全部の項目について一度に返す
    category: validation
    applies_to: [Supplier, Item, Product, StaffMember]
    trigger: 保存する
    logic: IF 1 つでも誤りがある THEN 何も保存せず、誤りのあるすべての項目の名前と、入れられる値を返す。入力した値は画面に残す
    violation: invalid-input
    source: [FR1, K1]
  - id: BR1.3
    statement: コードは半角の英字、数字、ハイフンで 1 から 20 文字とし、登録した後は変えられない
    category: validation
    applies_to: [Item, Product]
    trigger: 登録する
    logic: IF そろえた後に、ほかの文字がある、空である、または 20 文字を超える THEN 断る
    violation: invalid-input。「半角の英字、数字、ハイフンで、20文字までで入れてください。」
    source: [FR1.2, FR1.3, Q1]
  - id: BR1.4
    statement: 同じ種類の中で、コードは重ならない
    category: constraint
    applies_to: [Item, Product]
    trigger: 登録する
    logic: IF 同じコードがある THEN 断る。2 人が同時に登録しても、1 人だけが登録できる。停止中のものとも重ならない
    violation: "duplicate-code。「この単品コードは使われています: BA001 バラ 赤」"
    source: [FR1.2, FR1.3]
  - id: BR1.5
    statement: 先にほかの人が変えていたら、上書きしない
    category: constraint
    applies_to: [Supplier, Item, Product]
    trigger: 変更を保存する
    logic: IF 画面を開いたときの version が、今の version と違う THEN 保存せず、変えた人、時刻、今の値を返す。自分の入力は残す。保存できたら version を 1 増やす
    violation: changed-by-other
    source: [NFR8, K1]
  - id: BR1.6
    statement: 何も変えずに保存したら、何も記録しない
    category: policy
    applies_to: [Supplier, Item, Product]
    trigger: 変更を保存する
    logic: IF version が同じで、すべての値が今と同じ THEN version も操作の記録も変えず、「変更はありません。」と返す
    violation: なし
    source: [補足]
  - id: BR1.7
    statement: 登録と変更は、操作の記録と一緒に確定する
    category: constraint
    applies_to: [Supplier, Item, Product, StaffMember, StockLot, OperationEntry]
    trigger: 変更するすべての操作
    logic: IF どこかで失敗した THEN 記録も含めて何も変えず、「保存できませんでした。何も変わっていません。もう一度お試しください。」と返す
    violation: 仕組みの失敗。自動ではやり直さない
    source: [NFR7, NFR10, ADR-004, K1]
  - id: BR1.8
    statement: 一覧は 50 件ずつ、決まった順に示す
    category: policy
    applies_to: [Supplier, Item, Product]
    trigger: 一覧を開く
    logic: 単品と商品はコードの順、仕入先は名称の順、同じ名称なら登録した順とする。ない番号のページを開いたら、最後のページを示す
    violation: なし
    source: [interaction-spec の「画面ごとの状態」]

  # 2. 基本情報
  - id: BR2.1
    statement: 仕入先は、名称と連絡先を必ず持つ
    category: validation
    applies_to: [Supplier]
    trigger: 保存する
    logic: 名称は 1 から 50 文字、連絡先は 1 から 100 文字
    violation: invalid-input。空なら「名称を入れてください。」「連絡先を入れてください。発注のときに使います。」
    source: [FR1.1, Q2]
  - id: BR2.2
    statement: 単品の項目は、決まった範囲だけを受け付ける
    category: validation
    applies_to: [Item]
    trigger: 保存する
    logic: 名称は 1 から 50 文字。仕入先は登録済みの 1 つ。品質維持可能日数と発注リードタイムは 0 から 365 の整数。購入単位数は 1 から 10,000 の整数
    violation: invalid-input。「0 から 365 の整数で入れてください。」のように範囲を示す
    source: [FR1.2, Q2]
  - id: BR2.3
    statement: 商品の項目は、決まった範囲だけを受け付ける
    category: validation
    applies_to: [Product]
    trigger: 保存する
    logic: 名称は 1 から 50 文字。説明は 500 文字まで。税込価格は 0 から 1,000,000 の整数
    violation: invalid-input
    source: [FR1.3, Q2]
  - id: BR2.4
    statement: 商品の構成は、1 種類以上の単品と、1 から 999 の本数でできている
    category: validation
    applies_to: [Product]
    trigger: 保存する
    logic: IF 構成が空、本数が範囲の外、登録のない単品がある、または同じ単品が 2 回ある THEN 断る
    violation: invalid-input。「単品を 1種類以上入れてください。」「1 から 999 の整数で入れてください。」「同じ単品は 1行にまとめてください。」
    source: [FR1.3, Q2]
  - id: BR2.5
    statement: 同じ名称は登録できる
    category: policy
    applies_to: [Supplier, Item, Product]
    trigger: 保存する、選択肢を示す
    logic: 名称の重なりは断らない。一覧と選択肢には、単品と商品はコード、仕入先は連絡先を並べて示す
    violation: なし
    source: [Q5]
  - id: BR2.6
    statement: 使われた基本情報に印を付け、印は外さない
    category: policy
    applies_to: [Supplier, Item]
    trigger: 単品が仕入先を指す、商品の構成に単品が入る、入荷分か使用予定か入荷予定を作る
    logic: 同じまとまりの中で、使った仕入先と単品の isUsed を「はい」にする。指す先を変えたり、構成から外したりしても戻さない。印を付けることでは version を増やさない
    violation: なし
    source: [FR1.4, ADR-006, K4]
  - id: BR2.7
    statement: 単品の品質維持可能日数を変えても、入荷済みの分の期限は変わらない
    category: constraint
    applies_to: [Item, StockLot]
    trigger: 単品の変更を保存する
    logic: 入荷分の expiryDate を書き換えない。まだ入荷していない予定には、新しい日数を使う
    violation: なし
    source: [FR1.5]

  - id: BR2.8
    statement: 同じ追加のフォームから、仕入先を 2 件作らない
    category: constraint
    applies_to: [Supplier]
    trigger: 仕入先を登録する
    logic: >
      追加のフォームを開くときに、受け付ける側が supplierId を作り、見えない値としてフォームに持たせる。
      IF その supplierId の仕入先がすでにあり、名称と連絡先が同じ THEN 2 件目を作らず、登録できたものとして同じ仕入先を返す。
      IF すでにあり、名称か連絡先が違う THEN 断る。
    violation: invalid-input。「この仕入先は登録済みです。直すときは、一覧から直してください。」
    source: [interaction-spec の二重の操作の防止, 補足]

  # 3. 社内のログイン
  - id: BR3.1
    statement: 担当者 ID とパスワードがそろって正しいときだけログインできる
    category: authorization
    applies_to: [StaffMember, LoginSession]
    trigger: ログインする
    logic: IF その ID の担当者がいない、またはパスワードが違う THEN 同じ文で断る
    violation: login-failed。「担当者IDかパスワードが違います。」
    source: [FR2.2, FR2.6]
  - id: BR3.2
    statement: 5 回続けて失敗したら、15 分間ログインできない
    category: authorization
    applies_to: [StaffMember]
    trigger: ログインする
    logic: >
      IF 今が lockedUntil より前 THEN パスワードを確かめずに断り、回数も期限も変えない。
      IF 今が lockedUntil 以降 THEN lockedUntil を空、failedCount を 0 にしてから確かめる。
      IF パスワードが違う THEN failedCount を 1 増やし、5 になったら lockedUntil を今から 15 分後にする。5 回目の答えから、止めたことを案内する。
      同じ担当者へのログインは 1 つずつ順に数え、同時に試しても回数を取りこぼさない。
      数えた回数と lockedUntil は、断るときも必ず残す（BR3.14）。
    violation: login-locked。「15分間ログインできません。お急ぎのときは管理者に連絡してください。」
    source: [FR2.6, 補足]
  - id: BR3.3
    statement: ログインできたら、失敗の回数を 0 に戻す
    category: policy
    applies_to: [StaffMember]
    trigger: ログインに成功する
    logic: failedCount を 0、lockedUntil を空にする
    violation: なし
    source: [FR2.6, 補足]
  - id: BR3.4
    statement: 仮のパスワードは、出してから 24 時間たつと使えない
    category: authorization
    applies_to: [StaffMember]
    trigger: ログインする、受け付けるすべての操作
    logic: >
      ログインのとき: IF 仮のパスワードが正しく、今が temporaryExpiresAt 以降 THEN temporary-expired で断る。失敗の回数は増やさない。
      ログインした後: IF 仮のパスワードのまま、今が temporaryExpiresAt 以降 THEN そのログインを消し、K2 の session-expired で断る。details に、仮のパスワードの期限であることを入れる。
    violation: temporary-expired、session-expired。「仮のパスワードは、出してから 24時間を過ぎたため使えません。管理者に連絡してください。」
    source: [FR2.5, FR2.7]
  - id: BR3.5
    statement: 仮のパスワードで入った人は、新しいパスワードを決めるまで、ほかの操作ができない
    category: authorization
    applies_to: [LoginSession]
    trigger: 受け付けるすべての操作
    logic: IF credential が仮 THEN 新しいパスワードを決めることと、ログアウトだけを許し、ほかは S1-2 へ案内する
    violation: must-change-password
    source: [FR2.5, FR2.7, K2]
  - id: BR3.6
    statement: 新しいパスワードは 12 から 64 文字で、仮のパスワードとは違うものとする
    category: validation
    applies_to: [StaffMember]
    trigger: 新しいパスワードを決める
    logic: >
      文字の種類は問わず、空白も 1 文字と数える。前後の空白も除かない。
      IF 長さが範囲の外 THEN invalid-length（K9）で断る。IF 仮のパスワードと同じ THEN invalid-input（K1 の共通の断り）で断る。
      2 回の入力が同じかは、changePassword を呼ぶ前に、StaffWeb の受け付ける側が確かめる。違えば呼ばない。
    violation: invalid-length「12文字以上 64文字までで入れてください。」、invalid-input「仮のパスワードとは違うものにしてください。」、画面の確かめ「2つの入力が違います。」
    source: [FR2.7, 補足]
  - id: BR3.7
    statement: パスワードが変わったら、その人のほかのログインをすべて終える
    category: authorization
    applies_to: [LoginSession, StaffMember]
    trigger: 新しいパスワードを決める、仮のパスワードを出し直す
    logic: 自分で決めたときは、今の機器に新しいログインを作り、前のものを含むほかのログインを消す。出し直したときは、すべて消す
    violation: ほかの機器では、次の操作でログインを求める
    source: [Q7]
  - id: BR3.8
    statement: 操作がないまま 8 時間たったら、ログインを終える
    category: authorization
    applies_to: [LoginSession]
    trigger: 受け付けるすべての操作
    logic: >
      IF lastUsedAt から 8 時間以上たっている THEN そのログインを消して断る。そうでなければ lastUsedAt を今にする。
      残り時間を確かめるだけの問い合わせは、操作と数えず、lastUsedAt を変えない。
    violation: session-expired。「8時間操作がなかったため、ログインし直してください。記録していない入力は残っていません。」
    source: [NFR5, K2]
  - id: BR3.9
    statement: ログインしないで使える業務の操作はない
    category: authorization
    applies_to: [LoginSession, StaffMember]
    trigger: 受け付けるすべての操作
    logic: ログインの画面、ログインすること、動いているかの確かめのほかは、受け付ける側で毎回、ログイン、期限、使える担当者かの順に確かめる。service-suspended が返ったら、休止中であることを示す画面へ進める。この断りは U8 まで返らないが、受け取る側は U1 が作る
    violation: not-logged-in、session-expired、account-stopped、service-suspended「ただいま休止しています。管理者に連絡してください。」
    source: [FR2.2, NFR3, K2]
  - id: BR3.10
    statement: 使えない担当者は、次の操作から拒む
    category: authorization
    applies_to: [StaffMember]
    trigger: ログインする、受け付けるすべての操作
    logic: IF isActive が「いいえ」 THEN 断る。ログインのときは、パスワードが正しいときだけ、使えないことを示す
    violation: account-stopped。「この担当者IDは使えなくなりました。管理者に連絡してください。」
    source: [FR2.4, K2]
  - id: BR3.11
    statement: 最初の管理者は、管理者が 1 人もいないときだけ、この PC の命令で作れる
    category: constraint
    applies_to: [StaffMember]
    trigger: 最初の管理者を作る命令
    logic: >
      担当者 ID は半角の英字、数字、ハイフンで 1 から 20 文字、氏名は 1 から 50 文字とする。
      IF 管理者が 1 人でもいる THEN 作らない。同時に 2 回動かしても、1 人だけができる。
      できたら、仮のパスワードを 1 回だけ命令の画面に示し、24 時間で使えなくなることを添える。
    violation: admin-exists。「管理者がすでにいるため、作りませんでした。入れないときは、仮のパスワードを出し直す命令を使ってください。」
    source: [FR2.8]
  - id: BR3.12
    statement: 管理者の仮のパスワードは、この PC の命令で出し直せる
    category: authorization
    applies_to: [StaffMember, LoginSession]
    trigger: 管理者の仮のパスワードを出し直す命令
    logic: IF その ID が使える管理者である THEN 前のパスワードを使えなくし、新しい仮のパスワードを 1 回だけ示す。失敗の回数と停止も解く。画面からは行えない
    violation: not-found。「使える管理者の中に、その担当者IDがありません。」
    source: [Q4]
  - id: BR3.13
    statement: 仮のパスワードは、仕組みが無作為に作る 16 文字とする
    category: calculation
    applies_to: [StaffMember]
    trigger: 仮のパスワードを出す
    logic: 見分けにくい文字（0 と O、1 と l と I など）を除いた英数字から選ぶ。保存するのは、元に戻せない形だけとする
    violation: なし
    source: [NFR4, 補足]

  - id: BR3.14
    statement: 断っても残す変更は、先に確定してから断る
    category: constraint
    applies_to: [StaffMember, LoginSession]
    trigger: ログインの失敗を数える、使えなくなったログインを消す
    logic: >
      K1 の runInOneTransaction は、refused を返すと全部を元に戻す。そのため、Accounts は次の変更を 1 つのまとまりの done として確定し、確定した後で、呼んだ側に断りを返す。
      対象: failedCount と lockedUntil の変更、期限が切れたログインの削除、使えない担当者のログインの削除。
      確定できなかったときは、ログインを許さず、仕組みの失敗として扱う。
    violation: なし
    source: [FR2.6, NFR5, K1, 補足]

  # 4. 在庫と予定
  - id: BR4.1
    statement: 入荷分の期限は、入荷したときに決める
    category: calculation
    applies_to: [StockLot]
    trigger: 入荷分を足す
    logic: expiryDate は arrivalDate に、その時点の単品の品質維持可能日数を足した日とする
    violation: なし
    source: [FR4.3, FR1.5]
  - id: BR4.2
    statement: 入荷分は、今日以前の日付と 1 以上の本数だけを受け付ける
    category: validation
    applies_to: [StockLot]
    trigger: 入荷分を足す
    logic: IF 入荷日が明日以降 THEN future-arrival-date で断る。IF 本数が 1 より小さい、単品がない、origin が purchase なのに発注番号がない、または initial なのに発注番号がある THEN invalid-input で断る
    violation: future-arrival-date、invalid-input
    source: [FR6.2, K5]
  - id: BR4.3
    statement: 在庫を変えたら、増減の記録を必ず 1 件残す
    category: constraint
    applies_to: [StockLot, StockChange]
    trigger: 入荷分を足す
    logic: origin が purchase なら received、initial なら initial とし、0 本から入荷した本数になったことを残す
    violation: なし
    source: [K5]
  - id: BR4.4
    statement: 使用予定は注文番号ごと、入荷予定は発注番号ごとに置き換える
    category: policy
    applies_to: [PlannedUse, PlannedArrival]
    trigger: 予定を届ける
    logic: 同じ番号の前の予定をすべて消してから、新しい予定を入れる。同じ番号を消す呼び出しは、なくても失敗にしない
    violation: 本数が 1 より小さい、単品がない、または 1 つの注文の中で同じ単品が 2 回あるときは、何も置き換えずに invalid-input。本数を合わせるのは呼ぶ側とする
    source: [K5]
  - id: BR4.5
    statement: 同じ単品の在庫と予定を変える処理は、1 つずつ順に行う
    category: constraint
    applies_to: [StockLot, PlannedUse, PlannedArrival]
    trigger: 在庫か予定を変える
    logic: いくつもの単品を変えるときは、単品コードの順に押さえる
    violation: なし。後の処理は待つ
    source: [NFR7, K5]

  # 5. 在庫予定の計算
  - id: BR5.1
    statement: 計算に含めるのは、期限を過ぎていない在庫と、今日以降の予定だけとする
    category: calculation
    applies_to: [StockLot, PlannedUse, PlannedArrival]
    trigger: 在庫予定を計算する
    logic: >
      含める: 残りが 1 以上で expiryDate が今日以降の入荷分、expectedArrivalDate が今日以降の入荷予定、shipDate が今日以降の使用予定。
      含めない: 期限を過ぎた入荷分、予定日を過ぎた入荷予定、出荷日を過ぎた使用予定。
    violation: なし
    source: [FR4.5, FR4.6, FR4.8, FR4.9]
  - id: BR5.2
    statement: 入荷した日から、期限の日まで使える
    category: calculation
    applies_to: [StockLot, PlannedArrival]
    trigger: 在庫予定を計算する
    logic: 入荷予定の期限は、入荷予定日に今の品質維持可能日数を足した日とする。日数が 0 なら、入荷した日だけ使える
    violation: なし
    source: [FR4.3]
  - id: BR5.3
    statement: 入荷日の古い順に使う
    category: calculation
    applies_to: [StockLot, PlannedArrival]
    trigger: 在庫予定を計算する
    logic: 入荷日が同じなら、期限の早い順、次に入荷分の番号か発注番号の順とする
    violation: なし
    source: [FR4.4, 補足]
  - id: BR5.4
    statement: 期限の日の使用が終わった後の残りを、その日の廃棄の見込みとする
    category: calculation
    applies_to: [StockLot, PlannedArrival]
    trigger: 在庫予定を計算する
    logic: その日が期限の分の残りを wasted に足し、次の日からは在庫に含めない
    violation: なし
    source: [FR4.3]
  - id: BR5.5
    statement: 使える在庫が足りない本数を、その日の不足とする
    category: calculation
    applies_to: [PlannedUse]
    trigger: 在庫予定を計算する
    logic: shortage は、その日の使用の合計から、使えた本数を引いた数。次の日には持ち越さない
    violation: なし
    source: [FR4.2, K5]
  - id: BR5.6
    statement: 期限を過ぎて、廃棄が記録されていない本数を知らせる
    category: calculation
    applies_to: [StockLot]
    trigger: 在庫予定を計算する
    logic: expiryDate が今日より前で、残りが 1 以上の入荷分の残りを合計する
    violation: なし。「期限を過ぎた 20本が、廃棄として記録されていません。」
    source: [FR4.9]
  - id: BR5.7
    statement: 表の「入荷」と「使用」は、これからの予定だけを示す
    category: calculation
    applies_to: [PlannedUse, PlannedArrival]
    trigger: 在庫予定を計算する
    logic: 今日すでに入荷を記録した分は「入荷」に含めず、当日の入荷の「残り」に含める。結束が済んだ分は、予定が消えているため「使用」に含まれない
    violation: なし
    source: [FR4.2, FR4.5]
  - id: BR5.8
    statement: 在庫予定を見られる期間は、今日以降の 1 から 90 日分とする
    category: validation
    applies_to: [StockLot]
    trigger: 在庫予定を開く
    logic: >
      計算はいつも今日から始め、from から days 日分だけを返す。from は今日から 365 日後まで、days は 1 から 90 とする。
      from が先の日でも、それより前の入荷、使用、廃棄を計算してから返す。期限を過ぎて記録のない本数は、from によらず今日の時点の数とする。
      画面では from を今日とし、14、30、90 日から選ぶ。初めは 14 日とする。
    violation: from が今日より前か 365 日後より先、または days が範囲の外なら invalid-input。画面で正しくない日数が指定されたら、14 日で示す
    source: [FR4.1, Q3, K5]
  - id: BR5.9
    statement: 「今日」は日本時間の日付とする
    category: calculation
    applies_to: [StockLot, PlannedUse, PlannedArrival]
    trigger: 日付を使うすべての計算
    logic: 0 時に次の日へ変わる。確かめのために今日の日付を指定して起動したときは、その日付を使い、すべての画面の上に示す。ログインの期限と記録の日時には、いつも本当の時刻を使う
    violation: 指定した日付が正しくなければ、起動せずに理由を示す
    source: [NFR15, K1, 補足]

  # 6. 確認用のデータ
  - id: BR6.1
    statement: 確認用のデータは、この PC の命令だけで入れられる
    category: authorization
    applies_to: [StockLot, PlannedUse, PlannedArrival]
    trigger: 確認用のデータを入れる命令
    logic: >
      単品コードと、原文の表の「4 月 1 日」に当たる日（なければ今日。今日以前だけ）を受け取る。
      その前の日の入荷分 180 本と、6 日分の入荷予定（300、200、200、0、0、100）と使用予定（50、80、20、400、170、40）を入れる。0 本の日は予定を作らない。
      番号はすべて CHECK- で始める。品質維持可能日数が 3 でない、または基準の日が今日でなければ、原文の表と一致しないことを知らせてから入れる。
    violation: 単品がなければ not-found。日付が明日以降なら invalid-input
    source: [unit-of-work の U1, Q6]
  - id: BR6.2
    statement: 確認用のデータは、入れ直すか、消すことができる
    category: policy
    applies_to: [StockLot, StockChange, PlannedUse, PlannedArrival]
    trigger: 確認用のデータを入れる命令、消す命令
    logic: その単品の CHECK- の入荷分と増減の記録、使用予定、入荷予定をすべて消す。入れる命令では、消すことと入れることを 1 つのまとまりで行う。使われた印は外さない
    violation: なし
    source: [Q6, ADR-006]
  - id: BR6.3
    statement: 確認用のデータを、本物のデータに混ぜない
    category: constraint
    applies_to: [StockLot, PlannedUse, PlannedArrival]
    trigger: 確認用のデータを入れる命令、在庫予定を開く
    logic: IF その単品に CHECK- でない入荷分、使用予定、入荷予定がある THEN 入れない。確認用のデータがある単品の表の上には「確認用のデータを含みます。」と示す
    violation: real-data-exists。「この単品には本物のデータがあるため、入れませんでした。確認用の単品を登録して使ってください。」
    source: [Q6]

  # 7. 操作の記録
  - id: BR7.1
    statement: 社内の担当者の登録、変更と、この PC の命令を、操作の記録に残す
    category: policy
    applies_to: [OperationEntry]
    trigger: 登録、変更、パスワードを決めること、最初の管理者を作ること、仮のパスワードの出し直し、確認用のデータを入れるか消すこと
    logic: 担当者（命令なら仕組み）、日時、対象、内容を残す。変更では、変わった項目の前と後の値を残す。ログインとログアウトは残さない
    violation: 記録できなければ、操作も行わない
    source: [FR16.2, K3]
  - id: BR7.2
    statement: 操作の記録は、変えることも消すこともできない
    category: authorization
    applies_to: [OperationEntry]
    trigger: すべての操作
    logic: 足すこと以外の入口を、U1 は作らない
    violation: 入口がない
    source: [FR16.2, K3]
  - id: BR7.3
    statement: 操作の記録に、パスワードと連絡先の値を残さない
    category: constraint
    applies_to: [OperationEntry]
    trigger: 操作の記録を足す
    logic: パスワードは、決めたことだけを残す。仕入先の連絡先は、変えたことだけを残し、値は残さない。担当者は ID だけで示す
    violation: なし
    source: [FR16.2, NFR4, K3]
```

## まとめ

| 番号 | 内容 | もと |
|---|---|---|
| BR1.1〜BR1.8 | 入力の形、コード、重なり、先に変わったこと、まとめて確定すること、一覧 | FR1、NFR7、NFR8 |
| BR2.1〜BR2.8 | 仕入先、単品、商品の範囲と、使われた印 | FR1.1〜FR1.5 |
| BR3.1〜BR3.14 | ログイン、失敗、仮のパスワード、期限、最初の管理者 | FR2、NFR3、NFR4、NFR5 |
| BR4.1〜BR4.5 | 入荷分と予定の受け取り | FR1.5、FR4.3、FR6.2、NFR7 |
| BR5.1〜BR5.9 | 日別の在庫予定の計算 | FR4、NFR15 |
| BR6.1〜BR6.3 | 確認用のデータ | U1 の範囲 |
| BR7.1〜BR7.3 | 操作の記録 | FR16.2 |

## 境目の扱い

| 境目 | 扱い |
|---|---|
| 失敗の後、ちょうど 15 分 | ログインできる |
| 操作がないまま、ちょうど 8 時間 | ログインが終わる |
| 仮のパスワードを出してから、ちょうど 24 時間 | 使えない |
| 期限の日 | その日の使用まで使える。残りは、その日の廃棄になる |
| 品質維持可能日数 0 | 入荷した日に使い、残りはその日の廃棄になる |
