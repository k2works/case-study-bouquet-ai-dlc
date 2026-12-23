# U4 の業務の決まり

前提とした文書: `entities.md`（U4）、`requirements.md`（FR4.8、FR5、FR6.1、FR6.2、FR11）、`stories.md`（US1.4 の AC1.4.4、US3.4 の AC3.4.4 と AC3.4.5、US4.1 から US4.5、US4.7）、`contract-summary.md`（K5、K6、K10）、`functional-design-questions.md`（Q1 から Q5 の回答は、すべて A）。

番号は、Unit ③ の BR20 の続きの BR21 から付ける。日別の在庫予定の計算（BR5.x）と、不足と試算（BR17.x）は、Unit ① と ③ の決まりで、U4 は変えない。FR6.3（使い始めの在庫の登録）は U3 の範囲で、U4 は扱わない。US4.7（発注の前に余りと廃棄の見込みを見る）は Could だが、delivery-planning の Q5 で「作る」と決まり、Bolt 4 の完了の条件にも入っているため、この単位の範囲に入れる（BR28.1 から BR28.4）。

**NFR Design での変更**: BR24.4 の手順 0 を、NFR Design の見直しで「最初に条件つき更新」から「単品を押さえた後、発注の行を押さえて確かめ（更新しない）、最後に 1 回の更新で状態と入荷分の番号を書く」に直した。1 回だけにする保証は残る。理由は、入荷分の番号が `receiveLot` の後でしか分からず、表の制約と合わせるためである（`nfr-design/reliability-design.md`）。

仮の値が 3 つある。いずれも要件にない設計者の仮置きで、同じ扱い（末尾の「未決の問い」に残し、確かめるまで 1 か所の定数で持つ）にする。
- 本数の上限 100000 本（BR21.9）
- 発注番号の形、「P」と 6 桁の連番と、P999999 の次の扱い（BR21.6）
- 入荷予定日の上限、今日 + 90 日（BR21.4、BR25.1）。K5 と K6 が 90 日分だけ読むための設計上の上限で、AC4.1.3 にない断りである

## 機械が読む一覧

```yaml
rules:
  - id: BR21.1
    statement: 発注は、単品、必要な本数、入荷予定日を入れて記録する。必要な本数は 1 以上
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する
    logic: IF 単品がない、必要な本数が 1 未満または整数でない（上限は BR21.9）、入荷予定日がない THEN 断る。そうでなければ、仕入先は単品から決め、BR21.2 から BR21.4 で本数と日付を確かめて記録する。状態は「入荷待ち」。orderedDate は記録した日（日本時間）で、選べない
    violation: "invalid-input。「必要な本数は 1 以上の整数を入れてください。」"
    source: [AC4.1.1, FR5.1]
  - id: BR21.2
    statement: 発注する本数は、必要な本数以上でいちばん小さい、購入単位数の倍数とする
    category: calculation
    applies_to: [PurchaseOrder]
    trigger: 必要な本数を入れる
    logic: 最小の本数 = 購入単位数 × 切り上げ（必要な本数 ÷ 購入単位数）。画面は、必要な本数を入れたときに、この本数を初めから入れておく。購入単位数 100 なら、50 と 100 は 100、101 は 200
    violation: なし
    source: [AC4.1.1, FR5.2]
  - id: BR21.3
    statement: 人が、より多い倍数に変えられる。倍数でない本数、最小より少ない本数は記録しない
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 発注する本数を変えて記録する
    logic: IF 本数が購入単位数の倍数でない THEN 断る。IF 本数が BR21.2 の最小の本数より少ない THEN 断る。そうでなければ、変えた本数で記録する。上限は BR21.9
    violation: "invalid-input。「発注する本数は 100 の倍数にしてください。」「必要な本数に足りません。最小は 200 本です。」"
    source: [AC4.1.2, FR5.2]
  - id: BR21.4
    statement: 入荷予定日は、今日 + 単品の発注リードタイム以降、今日 + 90 日以内だけを受け付ける
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する
    logic: IF 入荷予定日が今日 + 単品の発注リードタイム日より前 THEN 記録せず、最短の日を示す。IF 入荷予定日が今日 + 90 日より後 THEN 記録せず、「在庫予定は 90 日先まで見ます。年や月の打ち間違いがないか確かめてください。」と示す（K5 と K6 が 90 日分だけ読み、その外の入荷予定は不足を消さないまま残るため）。今日は日本時間の日付。リードタイムが 90 日を超える単品（最大 365 日）では、最短の日が 90 日の外になるので、上限を最短の日にそろえる（最短の日までは受け付ける）
    violation: "invalid-input。「入荷予定日は 4 月 4 日以降にしてください。」「入荷予定日は 6 月 30 日までにしてください。」"
    source: [AC4.1.3, FR5.3]
  - id: BR21.5
    statement: 仕入先は単品から決まり、記録したときの仕入先の名前と連絡先、購入単位数を、発注に控えとして残す
    category: policy
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する
    logic: supplierId、supplierName、supplierContact、purchaseUnit を、記録のときの単品と仕入先から写して残す。後から単品の仕入先や購入単位数、仕入先の名前や連絡先が変わっても、発注の控えは変えない。一覧と連絡の案内は、控えを示す
    violation: なし
    source: [Q5, FR5.1]
  - id: BR21.6
    statement: 発注番号は仕組みが決め、重ならず、取り消しても再び使わない
    category: constraint
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する
    logic: >
      「P」と 6 桁の連番（P000001 から）。画面で入れる欄はない。
      番号は、発注の表と同じ保管場所にある数え場所から、発注の記録と同じ処理で 1 ずつ取り、処理が失敗したら戻す。取り消した発注の番号は、数え場所を戻さないので、再び使わない。
      数え場所は、控えから戻した後も、発注の表にある最大の番号より後ろへ進めてから使う（戻して、すでに使った番号を重ねない）。
      P999999 の次は、発注を断り、「発注番号が上限に達しました。」と示す（仮。実運用では起こりにくいため、桁を増やす決めは、起きたときに別に行う）。
    violation: "invalid-input。「発注番号が上限に達しました。」"
    source: [FR5.1, NFR7]
  - id: BR21.7
    statement: 発注は、記録したときに入荷予定に加わり、仕入先へは送らない。人が連絡することと連絡先を示す
    category: policy
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する
    logic: 同じ処理（境界は BR27.4）で、K5 の putPlannedArrival を呼び、purchaseNumber、単品、入荷予定日、発注する本数を入荷予定として置く。仕入先へ自動では送らない。記録した後の画面に、「仕入先へは人が連絡してください」と、仕入先の名前と連絡先（控え）を示す。途中で失敗したら、発注も入荷予定も、記録の前のままにする
    violation: "失敗したことを示し、もう一度記録できる"
    source: [AC4.1.4, FR5.5, NFR7]
  - id: BR21.8
    statement: 同じ単品の入荷待ちと未入荷の発注があっても、止めずに記録できる。確かめられるように一覧を示す
    category: policy
    applies_to: [PurchaseOrder]
    trigger: 発注の画面を開く、同じ単品を選ぶ
    logic: 同じ単品の入荷待ちと未入荷の発注の、発注番号、本数、入荷予定日を、発注の画面に示す。記録は断らない（Q4 の A）
    violation: なし
    source: [Q4, FR5.1]
  - id: BR21.9
    statement: 必要な本数と発注する本数と入荷した本数の上限は 100000 本（仮）。切り上げた本数が上限を超えるときは記録しない
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する、入荷を記録する
    logic: >
      上限 100000 本は、要件にない設計者の仮置きで、事業責任者か仕入担当に確かめるまで仮の値とし、1 か所の定数で持つ。
      IF 必要な本数が 100000 を超える THEN 断る。
      IF BR21.2 の最小の本数（切り上げた本数）が 100000 を超える THEN 断り、その単品で入れられる必要な本数の最大（購入単位数 × 切り捨て（100000 ÷ 購入単位数））を示す。例えば購入単位数 300 なら、必要な本数は 99900 まで。
      人が変えた発注する本数が 100000 を超えても断る。
      初めの値の画面は、必要な本数が最大を超えているときは、最大の本数を示して、入れ直してもらう。
      購入単位数は、U1 の Item で 10000 までと決まっているので、最大の必要な本数は、いつも 10 以上になり、0 にはならない。U2 が購入単位数の上限を変えるときは、100000 以下を保つ（この決まりが崩れたら、購入単位数が 100000 を超える単品の発注は、「購入単位数が大きすぎます」と断る）。
      入荷した本数が 100000 を超えるときも断る。
    violation: "invalid-input。「必要な本数は 99900 本までです（購入単位数 300）。」「入荷した本数は 100000 本までです。」"
    source: [AC4.1.1, FR5.2, FR6.2]
  - id: BR21.10
    statement: 発注の記録は、送信ごとの番号を受け取り、同じ番号の送信は 1 件だけにする
    category: constraint
    applies_to: [PurchaseOrder]
    trigger: 発注を記録する
    logic: >
      発注の記録の画面は、開くたびに送信ごとの番号（submissionKey、長さ 100 まで）を決めて、送る。
      同じ番号の発注がすでにあれば、新しく記録せず、1 回目の発注の内容を返す（duplicate-submission）。
      別の番号なら、同じ単品と本数と日付でも、別の発注として記録する（BR21.8）。
      番号は空でもよく、空でないものだけ一意とする（U3 の stock_change.submission_key と同じ考え方）。
      同じ番号で、中身（単品、必要な本数、入荷予定日、本数）が違う送信は、断る。
    violation: "duplicate-submission（1 回目の内容を返す）、invalid-input（同じ番号で中身が違う）"
    source: [NFR7]
  - id: BR22.1
    statement: 停止中の単品は、受付済みの受注のための不足があるときだけ、発注できる
    category: validation
    applies_to: [PurchaseOrder, Item]
    trigger: 停止中の単品の発注を記録する
    logic: IF 単品が停止中 THEN K6 の listShortages で、その単品の不足を今日から 90 日分読む。不足が 1 件もなければ、停止中であることを示して記録しない。不足があれば、通常と同じに記録する。停止中でない単品には、この確かめはない
    violation: "invalid-input。「この単品は停止中で、不足もないため、発注できません。」"
    source: [AC1.4.4]
  - id: BR22.2
    statement: 在庫予定の不足から発注を始めると、単品、不足の本数、必要な日が初めから入る
    category: policy
    applies_to: [PurchaseDraft]
    trigger: S2 と S3-1 の不足の行の「この不足から発注する」を選ぶ
    logic: 単品に不足の単品、必要な本数に不足の本数、入荷予定日に不足の日を入れる。人は本数や日付を直して記録できる。直した値で記録する。記録の確かめは BR21.1 から BR21.4 のとおり
    violation: なし
    source: [AC4.2.1, AC4.2.2, FR5.4]
  - id: BR22.3
    statement: 発注しても間に合わない不足からは、入荷予定日に最短の日を入れ、間に合わないことを示す
    category: policy
    applies_to: [PurchaseDraft]
    trigger: 間に合わない不足から発注を始める
    logic: IF 不足の日が「今日 + 単品の発注リードタイム」より前 THEN 入荷予定日に最短の日を入れ、必要な日に間に合わないことを示す。人はその日のまま記録できる
    violation: なし
    source: [AC4.2.3, FR5.4]
  - id: BR22.4
    statement: 発注を記録すると、単品と仕入先に「使われた」印が付く
    category: constraint
    applies_to: [Item, Supplier]
    trigger: 発注を記録する
    logic: 同じ処理で、K4 の markUsed を呼び、単品と仕入先の isUsed を「はい」にする。すでに「はい」なら変えない。印は戻さない
    violation: なし
    source: [AC1.4.6, FR5.1]
  - id: BR23.1
    statement: 発注の状態は、入荷待ち、入荷済み、取り消しを保存し、未入荷は読むたびに決める
    category: calculation
    applies_to: [PurchaseOrder]
    trigger: 発注を読む
    logic: IF 保存した状態が pending で入荷予定日が今日より前 THEN 「未入荷」。IF pending で入荷予定日が今日以降 THEN 「入荷待ち」。received は「入荷済み」、cancelled は「取り消し」。入荷予定日を新しい日に変えれば、未入荷は入荷待ちに戻る（BR25.3）
    violation: なし
    source: [AC4.3.2, FR4.8, FR5.6]
  - id: BR23.2
    statement: 発注の一覧は、発注番号、仕入先、単品、本数、入荷予定日、状態を示す
    category: policy
    applies_to: [PurchaseOrder]
    trigger: 発注の画面（S4）を開く
    logic: 発注番号の新しい順。仕入先は控えの名前を示す。状態で絞り込める。50 件ずつ。入荷済みの発注には、入荷した日と本数、予定との差を示す
    violation: なし
    source: [AC4.3.1, FR5.6]
  - id: BR23.3
    statement: 未入荷の発注の本数は、在庫予定の残りに含めない。一覧と在庫予定に「未入荷」と示す
    category: calculation
    applies_to: [PurchaseOrder]
    trigger: 一覧と在庫予定を見る
    logic: 入荷予定日を過ぎた入荷待ちの発注は、K5 の入荷予定の取り込み（予定日が今日以降のものだけ）で自然に外れる。U4 は、一覧と S3-1 で「未入荷」と文字で示す。入荷予定は消さず、入荷の記録か、日付の変更か、取り消しのときに外す
    violation: なし
    source: [AC4.3.2, FR4.8]
  - id: BR23.4
    statement: 入荷待ちと未入荷の発注は取り消せる。取り消すと、入荷予定から外れる
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 発注を取り消す
    logic: IF 状態が pending（入荷待ちか未入荷） THEN 状態を cancelled にし、同じ処理で K5 の removePlannedArrival を呼ぶ。version が違えば、先に変わったこととして断る。確かめる画面を出し、確定したときだけ取り消す。確かめる画面には、発注番号と、K6 の simulate（removeArrivals にその発注の番号を渡す）で前と後を比べた、取り消すと新しく生じる不足の日付と本数（CancelPreview）と、「仕入先へは人が連絡してください」と仕入先の名前と連絡先（控え）を示す。不足があっても、人が判断して確定できる。何も保存しない。処理の境界は BR27.4
    violation: "changed-by-other"
    source: [AC4.3.3, FR5.7]
  - id: BR23.5
    statement: 入荷済みと取り消し済みの発注は、取り消せない
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 入荷済みか取り消し済みの発注を取り消す
    logic: IF 状態が received THEN 断り、入荷済みと示す。IF 状態が cancelled THEN 断り、取り消し済みと示す。画面には、取り消せる発注にだけ「取り消す」を出す
    violation: "invalid-input。「入荷済みの発注は取り消せません。」"
    source: [AC4.3.4, FR5.7]
  - id: BR24.1
    statement: 入荷は、入荷待ちか未入荷の発注を選び、入荷した日と本数を入れて記録する。本数は 1 以上
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 入荷を記録する
    logic: IF 本数が 1 未満または整数でない THEN 断る。発注した本数より少なくても多くてもよい。上限は BR21.9（仮の 100000 本）。まったく届かないときは、入荷を記録せず、未入荷のままにするか、発注を取り消す
    violation: "invalid-input。「入荷した本数は 1 以上の整数を入れてください。」"
    source: [AC4.4.1, AC4.4.2, FR6.1, FR6.2, Q1]
  - id: BR24.2
    statement: 入荷した日は、発注を記録した日以降、今日以前とする
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 入荷を記録する
    logic: IF 入荷した日が今日（日本時間）より後 THEN 断り、理由を示す。IF 入荷した日が発注を記録した日（orderedDate）より前 THEN 断り、その日を示す。入荷予定日より遅くても、早くてもよい
    violation: "invalid-input。「入荷した日は今日以前の日を入れてください。」「入荷した日は発注を記録した 4 月 1 日以降にしてください。」"
    source: [AC4.4.3, AC4.4.4, FR6.2, Q2]
  - id: BR24.3
    statement: 入荷の記録は、1 つの発注に 1 回だけで、入荷待ちと未入荷の発注にだけできる
    category: constraint
    applies_to: [PurchaseOrder]
    trigger: 入荷を記録する
    logic: >
      入荷の記録の画面は、開くたびに送信ごとの番号（receiveSubmissionKey、長さ 100 まで）を決めて、送る。
      IF 同じ番号の入荷がすでに記録されている THEN 新しく記録せず、1 回目の入荷の結果を返す（duplicate-submission）。これは、二重の押下や再送の場合である。
      IF 別の番号で、状態が received THEN 断り、入荷済みと示す（invalid-input）。これは、別の担当者や別の画面からの、2 回目の入荷である。
      IF 同じ番号が、別の発注の入荷にすでに使われている THEN 断る（invalid-input。「この送信の番号は、別の発注に使われています。」）。番号は発注をまたいでも一意である。
      IF 状態が cancelled THEN 断り、取り消し済みと示す。
      入荷予定日を過ぎた未入荷の発注にも、今日の日付などで記録できる。分けて入荷はできない。
      K5 の receiveLot は送信ごとの番号を受け取らないので、1 回だけにする仕組みは、発注の状態を条件にした更新で作る（BR24.4）。
    violation: "invalid-input。「入荷済みの発注です。」、duplicate-submission（1 回目の結果を返す）"
    source: [AC4.4.3, AC4.4.4, FR6.2]
  - id: BR24.4
    statement: 入荷を記録すると、入荷分が在庫に加わり、発注は入荷済みになり、入荷予定が外れる。この 3 つは 1 つの処理で変える
    category: constraint
    applies_to: [PurchaseOrder, StockLot, StockChange]
    trigger: 入荷を記録する
    logic: 同じ処理（境界は BR27.4）で、次を行う。0、最初に、単品を押さえた後、発注を「状態が pending で、version が読んだ値のまま」であることを確かめて押さえる（行を押さえて読む。更新はしない）。条件に合わなければ（ほかの人が先に入荷、取り消し、日付の変更をした）、何も変えずに、BR24.3 のとおり断るか、changed-by-other とする。これが 1 回だけにする仕組みで（単品と発注の押さえが取引の終わりまで続くので、確かめた後に割り込めない）、K5 の receiveLot には送信ごとの番号を渡さない。最後の手順 3 で、状態、入荷した日、本数、入荷分の印を 1 回の更新で書く。1、K5 の receiveLot を origin が purchase、purchaseNumber 付きで呼び、入荷した日の入荷分を作る（期限は入荷日 + そのときの単品の品質維持可能日数。kind が received の増減を 1 件残す）。2、K5 の removePlannedArrival で、その発注の入荷予定を外す。3、発注を received にし、receivedDate、receivedQuantity、lotId を入れる。途中で 1 つでも失敗したら、在庫も発注の状態も入荷予定も、記録の前のままにし、失敗したことを示して、もう一度記録できる。入荷は、同じ番号の再送でも、別の番号の 2 回目でも、1 回だけ
    violation: "失敗を示す。duplicate-submission（同じ番号。1 回目の結果を返す）、invalid-input（別の番号で入荷済み）、changed-by-other"
    source: [AC4.4.1, AC4.4.5, FR6.1, NFR7]
  - id: BR24.5
    statement: 予定と違う本数で入荷したときは、予定との差を示し、新しく不足が生じればそれも示す
    category: policy
    applies_to: [PurchaseOrder]
    trigger: 入荷を記録した後
    logic: 差 = 入荷した本数 − 発注した本数。少なければ「10 本少ない」、多ければ「10 本多い」と示し、同じなら差は示さない。新しい不足は、入荷の記録の前後の K6 の listShortages（その単品）を比べた差とする。前にはなく後にある不足の日付と本数と、前からあって後に本数が増えた不足の増えた分を示す。もとからあった不足は、新しいとして示さない。前の読み取りは、記録の処理の直前に行う
    violation: なし
    source: [AC4.4.2, FR6.2]
  - id: BR24.7
    statement: 遡った入荷日で、記録した直後に期限切れになるときは、記録の前に案内を出す。確かめれば記録できる
    category: policy
    applies_to: [PurchaseOrder, StockLot]
    trigger: 入荷を記録する
    logic: IF 入荷した日 + そのときの単品の品質維持可能日数が今日より前 THEN 記録の前に、「この入荷分は期限を過ぎています。記録すると、廃棄を記録する対象になり、入荷本数にも数えます。」と示し、確かめる。確かめて確定したときだけ記録する。断りはしない（Q2 の A のとおり、遡った日は許す）。記録すると、U3 の期限切れの決まりのとおり使える在庫に数えず、廃棄の記録を促す
    violation: なし
    source: [AC4.4.3, FR13.2]
  - id: BR24.6
    statement: 記録した入荷は、直せない。間違えたら、在庫数の修正で直す
    category: policy
    applies_to: [PurchaseOrder, StockLot]
    trigger: 入荷の本数を間違えて記録した
    logic: 入荷の取り消しと入荷の本数の訂正の操作は作らない。入荷分の本数の間違いは、U3 の在庫数の修正で、理由を「数え違い」にして直す。どちらの記録も残る。発注の入荷した本数と日付は変えない（入荷は 1 回という決まりを崩さない）
    violation: なし
    source: [Q3, FR6.2]
  - id: BR25.1
    statement: 入荷予定日は、入荷待ちなら今日 + 発注リードタイム以降、未入荷なら今日以降の日に変えられる。それより前には変えられない
    category: validation
    applies_to: [PurchaseOrder]
    trigger: 入荷予定日を変える
    logic: IF 状態が入荷待ち THEN 新しい日は「今日 + 単品の発注リードタイム」以降。IF 状態が未入荷 THEN 新しい日は、仕入先に確かめた今日以降の日。それより前なら変更せず、最短の日を示す。上限は BR21.4 と同じ（今日 + 90 日。最短の日がそれより後なら最短の日）で、それより後なら変更しない。入荷済みと取り消し済みの発注は変えられない。リードタイムは、記録のときの控えでなく、その時の単品の値を使う
    violation: "invalid-input。「入荷予定日は 4 月 4 日以降にしてください。」「入荷予定日は 6 月 30 日までにしてください。」"
    source: [AC4.5.3, AC4.5.4, FR11.1]
  - id: BR25.2
    statement: 確定の前に、変えたために新しく生じる不足と、廃棄の見込みの変化を示す。不足があっても、人が判断して確定できる
    category: policy
    applies_to: [ArrivalChangePreview]
    trigger: 新しい入荷予定日を入れる
    logic: K6 の simulate に、removeArrivals としてその発注の発注番号、putArrivals として同じ発注番号と単品、新しい日、同じ本数の入荷予定を渡し（K6 の putArrivals が同じ番号を置き換えるとは契約に書かれていないので、先に外してから置き、二重に数えない）、前と後の不足と廃棄の見込みを比べる。新しく生じる不足の日付と本数、廃棄の見込みの増減を示す。何も保存しない。不足があっても、確定はできる
    violation: なし
    source: [AC4.5.1, AC4.5.2, FR11.2]
  - id: BR25.3
    statement: 確定すると、新しい日で入荷予定が置き換わる。未入荷の発注は入荷待ちに戻る
    category: constraint
    applies_to: [PurchaseOrder]
    trigger: 入荷予定日の変更を確定する
    logic: 同じ処理で、発注の expectedArrivalDate を新しい日にし、K5 の putPlannedArrival で入荷予定を置き換える。保存する状態は pending のままで、新しい日が今日以降なので、読むと入荷待ちになる。version が違えば、先に変わったこととして断る。仕入先への連絡は人が行うと示す。途中で失敗したら、何も変えない
    violation: "changed-by-other"
    source: [AC4.5.2, AC4.5.4, FR11.1]
  - id: BR26.1
    statement: 今日の作業に、未入荷の発注の知らせを足す
    category: policy
    applies_to: [TodayNotice]
    trigger: 今日の作業（S2）を開く
    logic: K10 の registerNoticeSource を kind 「未入荷」、order 30 で登録する。入荷予定日が今日より前の入荷待ち（未入荷）の発注ごとに 1 件。発注番号、単品名、入荷予定日、本数を示し、入荷の記録（S5）へのリンクを付ける。入荷予定日の古い順、同じ日は発注番号の順。10 件まで示し、total に全部の数を入れる
    violation: なし
    source: [AC3.4.4, FR4.8]
  - id: BR26.2
    statement: 今日の作業に、今日の入荷予定の件数を足す
    category: calculation
    applies_to: [TodayNotice]
    trigger: 今日の作業を開く
    logic: K10 の registerTodayCount を登録する。件数 = 入荷予定日が今日（日本時間）で、状態が入荷待ちの発注の数。取り消しと入荷済みは数えない。S5 へのリンクを付ける
    violation: なし
    source: [AC3.4.5]
  - id: BR26.3
    statement: S2 と S3-1 の不足の行に「この不足から発注する」を、S3-1 の見出しの下に「発注する」を足す
    category: policy
    applies_to: [PurchaseDraft]
    trigger: S2、S3-1 を開く
    logic: K11 の registerScreenAction で、S2 と S3-1 の不足の行（スロット「不足の行」）に、BR22.2 の初めの値を持つ発注への入口を足す。S3-1 の見出しの下（スロット「見出しの下」）には、不足がなくても発注できる入口を足す。ボタンの有無は、見せ方だけの決まりで、受け付ける側が BR27.1 を確かめる
    violation: なし
    source: [AC4.2.1, FR5.4]
  - id: BR27.1
    statement: 発注、入荷、取り消し、入荷予定日の変更は、ログインした社内の担当者なら誰でもできる
    category: authorization
    applies_to: [PurchaseOrder]
    trigger: U4 の入口を呼ぶ
    logic: 管理者であることは求めない。ログインしていなければ、ログインの画面へ。記録には担当者の ID を残す。得意先は呼べない
    violation: 未ログインはログインの画面へ
    source: [FR5.1, FR6.1]
  - id: BR27.2
    statement: 同じ発注への操作は、順番に行う。先に変わっていたら、後の人に知らせる。在庫を変える処理は、同じ単品の操作と順番に行う
    category: constraint
    applies_to: [PurchaseOrder]
    trigger: 発注の記録、取り消し、入荷、入荷予定日の変更を保存する
    logic: 発注の版を確かめ、違えば何も変えずに断る。K5 の「同じ単品を変える処理は順番に行う」の対象は、K5 の putPlannedArrival、removePlannedArrival、receiveLot を呼ぶ、U4 の 4 つの操作（発注の記録、取り消し、入荷、入荷予定日の変更）のすべてである。いくつもの単品を一度に変える操作は U4 にないので、単品コードの順に押さえる決まりは、1 つの単品を押さえるだけでよい。押さえる順は、単品、次に発注、最後に発注番号の数え場所（発注の記録だけが使う。BR21.6）とする（取り消しと日付の変更の場合は、発注から単品を知ってから押さえるので、単品コードは発注に持つ itemCode を使う）
    violation: "changed-by-other。「先に変わっています。最新の状態を確かめてください。」"
    source: [NFR7, NFR8]
  - id: BR27.3
    statement: 発注の記録、取り消し、入荷、入荷予定日の変更は、操作の記録に残し、個人の情報を残さない
    category: constraint
    applies_to: [PurchaseOrder]
    trigger: 発注の記録、取り消し、入荷、入荷予定日の変更
    logic: K9 の操作の種類を purchase.recorded、purchase.cancelled、purchase.received、purchase.arrival-changed とし、K11 の registerOperationKind で名前を登録する。発注番号、単品コード、本数、日付、変更の前と後を残す。担当者の氏名と、仕入先の連絡先は残さず、担当者の ID だけにする
    violation: なし
    source: [NFR3, NFR4]
  - id: BR27.4
    statement: 発注の変更と K5 の呼び出しは、同じ業務データの保管場所の、同じ 1 つの取引で確定する
    category: constraint
    applies_to: [PurchaseOrder, StockLot, StockChange]
    trigger: 発注の記録、取り消し、入荷、入荷予定日の変更
    logic: >
      U4（Purchasing）と U1（StockPlanning）は、components.md の決めのとおり、同じ業務データの保管場所を使い、6 つの部品の変更を 1 つの処理としてまとめて確定できる（ADR-004）。
      U4 の処理は、1 つの取引を始め、発注の保存と、K5 の putPlannedArrival、removePlannedArrival、receiveLot の呼び出しを、その取引の中で行い、最後にまとめて確定する。K5 の呼び出しは、自分で取引を始めず、呼んだ側の取引に加わる。
      途中で失敗したら、取引ごと戻す。操作の記録（K9）も同じ取引に入れる。
      取引の境界の具体的な作り方（取引の始め方、押さえる順の実装）は、NFR の設計と Code Generation に回す。
    violation: "失敗を示し、何も変えない"
    source: [NFR7]
  - id: BR28.1
    statement: 発注を記録する前に、余りを示す。余り = 発注する本数 − 必要な本数
    category: calculation
    applies_to: [PurchasePreview]
    trigger: 発注の画面で、単品と必要な本数（と発注する本数）が入った
    logic: 余りは、発注する本数（BR21.2 の切り上げか、人が変えた倍数）から必要な本数を引く。必要な本数 120、購入単位数 100 なら、発注は 200 本、余りは 80 本。余りが 0 なら、「余りなし」と示す。単品と必要な本数が確かでない（BR21.1 と BR21.9 を満たさない）うちは示さない
    violation: なし
    source: [AC4.7.1, FR14]
  - id: BR28.2
    statement: この発注を足したときの廃棄の見込みの増減を示す
    category: calculation
    applies_to: [PurchasePreview]
    trigger: 発注の画面で、単品、本数、入荷予定日が入った
    logic: >
      K6 の simulate に、この単品、この発注の入荷予定の追加（putArrivals に、記録前の仮の番号、単品、入荷予定日、発注する本数）、今日から 90 日分を渡す。
      廃棄の見込みの増減 = 後の wasted の合計 − 前の wasted の合計（増えれば正）。
      増える日付と本数も示す。増えないときは、「廃棄の見込みは増えません」と示す。
      何も保存しない。入荷予定日が BR21.4 を満たさないうちは示さない。入荷予定日が、見える 90 日の外のときは、見込みを出せないと示す。
    violation: なし
    source: [AC4.7.2, FR14]
  - id: BR28.3
    statement: 廃棄が増える見込みがあっても、人が判断して記録できる
    category: policy
    applies_to: [PurchasePreview, PurchaseOrder]
    trigger: 廃棄が増える見込みを示したまま、記録する
    logic: 見込みは案内であり、記録を止めない。BR21.1 から BR21.4 と BR21.9 を満たせば、記録できる。見込みを見ずに記録してもよい
    violation: なし
    source: [AC4.7.3, FR14]
  - id: BR28.4
    statement: 余りと廃棄の見込みは、保存しない。画面を開くたび、入れ直すたびに決める
    category: constraint
    applies_to: [PurchasePreview]
    trigger: 発注の画面
    logic: PurchasePreview を保存しない。K6 の simulate が失敗したら、見込みだけを「読み込めませんでした」と示し、発注の記録は止めない
    violation: なし
    source: [FR14, NFR7]
```

## 規則の一覧

| 番号 | 中身 | 出どころ |
|---|---|---|
| BR21.1 | 発注の入力と必要な本数 | AC4.1.1、FR5.1 |
| BR21.2 | 購入単位数の倍数への切り上げ | AC4.1.1、FR5.2 |
| BR21.3 | より多い倍数への変更 | AC4.1.2、FR5.2 |
| BR21.4 | 入荷予定日の最短と上限 | AC4.1.3、FR5.3 |
| BR21.5 | 仕入先と購入単位数の控え | Q5、FR5.1 |
| BR21.6 | 発注番号 | FR5.1、NFR7 |
| BR21.7 | 入荷予定に加え、仕入先へは送らない | AC4.1.4、FR5.5 |
| BR21.8 | 同じ単品の発注の一覧 | Q4、FR5.1 |
| BR21.9 | 本数の上限（仮）と切り上げが超えるとき | AC4.1.1、FR5.2、FR6.2 |
| BR21.10 | 発注の送信ごとの番号 | NFR7 |
| BR22.1 | 停止中の単品の発注 | AC1.4.4 |
| BR22.2 | 不足から発注を始める | AC4.2.1、AC4.2.2、FR5.4 |
| BR22.3 | 間に合わない不足の最短の日 | AC4.2.3、FR5.4 |
| BR22.4 | 使われた印 | AC1.4.6 |
| BR23.1 | 状態と未入荷 | AC4.3.2、FR4.8、FR5.6 |
| BR23.2 | 発注の一覧 | AC4.3.1、FR5.6 |
| BR23.3 | 未入荷は残りに含めない | AC4.3.2、FR4.8 |
| BR23.4 | 取り消し | AC4.3.3、FR5.7 |
| BR23.5 | 取り消せない発注 | AC4.3.4、FR5.7 |
| BR24.1 | 入荷の入力と本数 | AC4.4.1、AC4.4.2、FR6.1、Q1 |
| BR24.2 | 入荷した日の範囲 | AC4.4.3、AC4.4.4、FR6.2、Q2 |
| BR24.3 | 入荷は 1 回、対象の状態 | AC4.4.3、AC4.4.4、FR6.2 |
| BR24.4 | 在庫、状態、入荷予定を 1 つの処理で変える | AC4.4.1、AC4.4.5、FR6.1、NFR7 |
| BR24.5 | 予定との差と新しい不足 | AC4.4.2、FR6.2 |
| BR24.6 | 入荷は直せない | Q3、FR6.2 |
| BR24.7 | 遡った入荷日で期限切れになるときの案内 | AC4.4.3、FR13.2 |
| BR25.1 | 入荷予定日の変更の範囲 | AC4.5.3、AC4.5.4、FR11.1 |
| BR25.2 | 確定の前の影響 | AC4.5.1、AC4.5.2、FR11.2 |
| BR25.3 | 確定と未入荷から入荷待ちへ | AC4.5.2、AC4.5.4、FR11.1 |
| BR26.1 | 未入荷の知らせ | AC3.4.4、FR4.8 |
| BR26.2 | 今日の入荷予定の件数 | AC3.4.5 |
| BR26.3 | 発注への入口 | AC4.2.1、FR5.4 |
| BR27.1 | 権限 | FR5.1、FR6.1 |
| BR27.2 | 同時の操作 | NFR7、NFR8 |
| BR27.3 | 操作の記録 | NFR3、NFR4 |
| BR27.4 | 2 つの部品にまたがる 1 つの取引 | NFR7 |
| BR28.1 | 余り | AC4.7.1、FR14 |
| BR28.2 | 廃棄の見込みの増減 | AC4.7.2、FR14 |
| BR28.3 | 廃棄が増えても記録できる | AC4.7.3、FR14 |
| BR28.4 | 見込みは保存しない | FR14、NFR7 |

## 未決の問い

確かめる相手は、3 つとも事業責任者（仕入担当の意見を聞いてよい）。確かめる時は、遅くとも Code Generation の前。確かめるまでは仮の値で進め、実装は 1 か所の定数にして、変えやすくする。

| 問い | 仮の値 | 関わる規則 |
|---|---|---|
| 1 回の発注と入荷の本数の上限は、100000 本でよいか | 100000 本 | BR21.9、BR24.1 |
| 発注番号は「P」と 6 桁の連番でよいか。上限（P999999）に達したときはどうするか | P000001 から P999999。達したら断る | BR21.6 |
| 入荷予定日は、今日 + 90 日までに限ってよいか（在庫予定が 90 日分だけ読むための上限） | 今日 + 90 日（最短の日がそれより後なら最短の日） | BR21.4、BR25.1 |
