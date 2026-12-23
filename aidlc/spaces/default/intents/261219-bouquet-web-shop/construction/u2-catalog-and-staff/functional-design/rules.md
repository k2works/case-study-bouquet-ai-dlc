# U2 の業務の決まり

前提とした文書: `unit-of-work.md`（U2）、`unit-of-work-story-map.md`、`components.md`、`decisions.md`（ADR-004、ADR-006）、`requirements.md`（FR と NFR の番号）、`stories.md`（AC の番号）、`contract-summary.md`（K2 から K5、K9、K11）、`mockups.md` と `interaction-spec.md`（画面の文）。Q 番号は `functional-design-questions.md` の回答、「補足」は、上流の文書に決まりがなく、この段階で AI が補った扱いを指す。

番号は U1 の `rules.md` の続きの BR8 から付ける。BR1 から BR7 は U1 の決まりを指し、U2 でもそのまま守る。入力をそろえること（BR1.1）、誤りをまとめて返すこと（BR1.2）、先に変わったことの知らせ（BR1.5）、何も変えない保存（BR1.6）、記録と一緒に確定すること（BR1.7）、50 件ずつの一覧（BR1.8）は、ここに書き直さない。

## 機械が読む決まり

```yaml
rules:
  # 8. 停止と削除
  - id: BR8.1
    statement: 仕入先、単品、商品は停止でき、停止は後から解除できる
    category: policy
    applies_to: [Supplier, Item, Product]
    trigger: 停止する、停止を解除する
    logic: >
      読んだときの version が今と同じなら、isActive を変え、version を 1 増やし、操作の記録を残す。
      IF version が同じで、すでにその状態である THEN 何も変えず、記録も残さない。
      停止中のものも、一覧から開いて直せる。
    violation: changed-by-other、not-found
    source: [FR1.4, FR1.7, NFR8, K1]
  - id: BR8.2
    statement: 停止していない単品が使う仕入先は、停止できない
    category: constraint
    applies_to: [Supplier, Item]
    trigger: 仕入先を停止する
    logic: >
      IF その仕入先を指す、停止していない単品が 1 つでもある THEN 断り、単品コードの順で初めの 1 つの名前と、残りの種類の数を返す。
      確かめることと停止することの間に、その仕入先を指す単品の登録、変更、停止の解除を入れない。
    violation: "supplier-in-use。「停止できません。この仕入先の単品が使用中です: BA001 バラ 赤、ほか 11種。先に単品を停止するか、仕入先を変えてください。」残りがなければ「、ほか」から後を書かない"
    source: [FR1.7, AC1.4.3]
  - id: BR8.3
    statement: 停止中の仕入先を、使用中の単品に付けられない
    category: validation
    applies_to: [Item, Supplier]
    trigger: 単品を登録する、変更する、停止を解除する
    logic: >
      登録と変更: IF 選んだ仕入先が停止中である THEN 断る。ただし、停止中の単品が、今と同じ仕入先のまま保存するときは受け付ける。
      解除: IF その単品の仕入先が停止中である THEN 断る。
      選択肢には、停止していない仕入先と、今付いている仕入先だけを示す。
    violation: "登録と変更は invalid-input「この仕入先は停止中です。別の仕入先を選んでください。」、解除は supplier-stopped「仕入先 花の市場 が停止中です。先に仕入先の停止を解除するか、仕入先を変えてください。」"
    source: [FR1.7, 補足]
  - id: BR8.4
    statement: 単品を停止する前に、残っているものと、影響する商品を示す
    category: policy
    applies_to: [Item, Product]
    trigger: 単品の停止の小窓を開く
    logic: >
      在庫の本数、出荷前の受注の件数、入荷前の発注の件数を、K5 の getItemCounts から読む。受注は注文番号ごと、発注は発注番号ごとに 1 件と数える。
      その単品を構成に使う、停止していない商品を、商品コードの順にすべて示す。
      数が残っていても停止できる。小窓を開いた後に数が変わっても、停止は断らない。停止できるかは数で決まらないためである。
    violation: なし
    source: [FR1.7, AC1.4.2, K5]
  - id: BR8.5
    statement: 注文できる商品は、商品も、構成のすべての単品も、停止していないものだけとする
    category: calculation
    applies_to: [Product, Item]
    trigger: listOrderableProducts を呼ぶ、商品の一覧を示す
    logic: IF 商品が停止中である、または構成に停止中の単品がある THEN 注文できない。読むたびに決め、保存しない。商品コードの順に返す
    violation: なし
    source: [FR1.4, FR1.7, AC1.4.5, K4]
  - id: BR8.6
    statement: 停止中の単品を、商品の構成に新しく加えられない
    category: validation
    applies_to: [Product, Item]
    trigger: 商品を登録する、変更する
    logic: IF 構成に停止中の単品があり、保存されている構成にその単品がない THEN 断る。前から入っている停止中の単品は、残したまま保存でき、本数も変えられる
    violation: "invalid-input。「BA001 は停止中のため、加えられません。」"
    source: [FR1.7, 補足]
  - id: BR8.7
    statement: 一度でも使われたものは、削除できない
    category: constraint
    applies_to: [Supplier, Item, Product]
    trigger: 削除する
    logic: >
      IF isUsed が「はい」である THEN 断る。そうでなければ削除し、操作の記録を残す。
      削除の直前に、もう一度 isUsed を確かめる。確かめることと削除の間に、使われた印を付ける処理を入れない。
      version が違えば、先に変わったこととして断る。画面には、使われていないものにだけ「削除する」を出す。
    violation: "in-use。「受注、構成、発注、入荷に使われたことがあるため、削除できません。停止はできます。」仕入先は「単品に使われたことがあるため、削除できません。停止はできます。」"
    source: [FR1.4, AC1.4.6, ADR-006]
  - id: BR8.8
    statement: 削除したものと同じコードで、もう一度登録できる
    category: policy
    applies_to: [Item, Product]
    trigger: 登録する
    logic: 重なりの確かめ（BR1.4）は、今あるものだけと比べる。登録し直したものは、新しいものとして version 1、使われた印なしで始まる
    violation: なし
    source: [Q5]
  - id: BR8.9
    statement: 商品を削除したら、構成を消し、写真を外す
    category: policy
    applies_to: [Product, ProductPhoto, Item]
    trigger: 商品を削除する
    logic: 同じまとまりの中で行う。構成に入っていた単品の、使われた印は外さない
    violation: なし
    source: [ADR-006, Q4]
  - id: BR8.10
    statement: 一覧は、初めは停止中のものを含めず、選べば含める
    category: policy
    applies_to: [Supplier, Item, Product]
    trigger: 一覧を開く
    logic: 「停止中も示す」を選んだかどうかは、画面の場所（URL）に残す。含めたときは、行に「停止中」と文字で示す
    violation: なし
    source: [mockups の S8]
  - id: BR8.11
    statement: 停止と削除は、使われた印と同じ対象を順に処理する
    category: constraint
    applies_to: [Supplier, Item, Product]
    trigger: 停止、停止の解除、削除、登録、変更、使われた印
    logic: 同じ仕入先、単品、商品を変える処理は 1 つずつ行う。いくつも押さえるときは、仕入先、単品（コードの順）、商品の順とする
    violation: なし。後の処理は待つ
    source: [NFR7, K5]

  # 9. 商品の写真
  - id: BR9.1
    statement: 写真は JPEG か PNG で、5 MB までとする
    category: validation
    applies_to: [ProductPhoto]
    trigger: 写真を選んで商品を保存する
    logic: >
      形式は、ファイルの名前や、画面が伝えた種類ではなく、中身で決める。5 MB は 5,242,880 バイトとする。縦と横を掛けた画素の数は 5,000 万までとする。
      写真は 1 商品に 1 枚。なくても保存できる。
    violation: "invalid-input。形式が違う「JPEGか PNGの写真を選んでください。」、大きすぎる「写真は 5MBまでです。選んだ写真は 8MBです。」、画素が多すぎる「写真の画素が多すぎます。小さくしてから選んでください。」、開けない「この写真は読み込めませんでした。別の写真を選んでください。」"
    source: [FR1.3, Q3, mockups の S8, 画素の上限は補足]
  - id: BR9.2
    statement: 写真は、向きを直して縮め、付いた情報を取り除いてから保存する
    category: calculation
    applies_to: [ProductPhoto]
    trigger: 写真を保存する
    logic: >
      付いている向きの情報に合わせて回してから、長い辺が 1,600 ピクセルを超えるときだけ、縦と横の比を保って 1,600 に縮める。小さい写真は引き伸ばさない。
      画像そのもの以外（撮った場所、日時、機種、説明の文など）は残さない。受け取ったままのファイルは、どこにも残さない。JPEG は JPEG、PNG は PNG のまま保存する。
    violation: なし
    source: [Q3]
  - id: BR9.3
    statement: 写真は、商品を保存する前に置き、商品の保存が失敗したら商品に付けない
    category: constraint
    applies_to: [ProductPhoto, Product]
    trigger: 写真を選んで商品を保存する
    logic: >
      ほかの項目に誤りがなければ、新しい photoId で写真を置いてから、1 つのまとまりの中で、商品を保存し、写真の情報を作り、前の写真に detachedAt を付ける。
      IF 写真を置けない THEN 商品も保存しない。前の写真はそのまま残る。
      IF 商品を保存できない THEN 置いた写真はどの商品にも付かず、BR9.5 で消える。
    violation: "photo-not-saved。「写真を保存できませんでした。ほかの入力は残っています。もう一度選んでください。」"
    source: [ADR-004, NFR7, mockups の S8]
  - id: BR9.4
    statement: 写真の説明は 100 文字までとし、写真があるときだけ持てる
    category: validation
    applies_to: [Product]
    trigger: 商品を保存する
    logic: IF 写真がない商品に説明がある THEN 断る。説明が空なら、示すときに商品の名称を使う。写真を外すときは、説明も空にして保存する
    violation: "invalid-input。「写真を選ぶか、写真の説明を空にしてください。」「100文字までで入れてください。」"
    source: [NFR11, mockups の S8, 補足]
  - id: BR9.5
    statement: 使わなくなってから 31 日たった写真は、自動で消す
    category: policy
    applies_to: [ProductPhoto]
    trigger: 起動したとき、その後は 1 日に 1 回
    logic: >
      対象 1: detachedAt から 31 日以上たった写真。中身を消してから、情報を消す。
      対象 2: 情報がなく、置いてから 31 日以上たった中身（保存の途中で残ったもの）。
      中身がすでになくても失敗にしない。1 枚で失敗しても残りを続け、失敗は動作の記録に残し、次の回にもう一度試す。商品に付いている写真は消さない。
    violation: なし
    source: [Q4, ADR-004]
  - id: BR9.6
    statement: 写真は、見てよい人にだけ、付いている写真だけを見せる
    category: authorization
    applies_to: [ProductPhoto]
    trigger: 写真を読む
    logic: U2 では、ログインした担当者だけが読める。IF photoId の写真がない、または商品から外れている THEN not-found とする。画面は、同じ大きさの枠に商品の名称を出す。得意先が読む入口は U5 が作る
    violation: not-found
    source: [NFR3, mockups の C2, K4]

  # 10. 店の連絡先
  - id: BR10.1
    statement: 店の連絡先は、電話番号と受付時間の両方を必ず持つ
    category: validation
    applies_to: [ShopContact]
    trigger: 店の連絡先を保存する
    logic: >
      電話番号は、全角を半角に直した後、数字とハイフンだけで、ハイフンを除くと 0 で始まる 10 桁か 11 桁とする。ハイフンは数字の間に 1 つずつだけ置ける。ハイフンの位置は直さず、入れたまま示す。
      受付時間は 1 から 50 文字で、書き方は問わない。
    violation: "invalid-input。「電話番号は、数字 10桁か 11桁で入れてください。」「受付時間を入れてください。」「50文字までで入れてください。」"
    source: [FR1.6, mockups の S8]
  - id: BR10.2
    statement: 店の連絡先は 1 つだけで、消せない
    category: constraint
    applies_to: [ShopContact]
    trigger: 店の連絡先を保存する
    logic: >
      まだないときは登録、あるときは変更とする。登録の画面は「まだない」ことを version の代わりに持つ。IF 保存するまでに、ほかの人が登録していた THEN changed-by-other で断る。
      変更では BR1.5 と BR1.6 を使う。得意先向けの画面は、読むたびに今の値を示す。
    violation: changed-by-other
    source: [FR1.6, AC1.6.2, NFR8, K4]

  # 11. 担当者
  - id: BR11.1
    statement: 担当者の画面と操作は、管理者だけが使える
    category: authorization
    applies_to: [StaffMember]
    trigger: 担当者の一覧、登録、変更、停止、停止の解除、仮のパスワードを出すこと
    logic: 受け付ける側で、F5（U1）の確かめの後に K2 の requireAdmin を呼ぶ。メニューに出さないことだけに頼らない。管理者から外れた人は、次の操作から拒む
    violation: "admin-only。「この画面は管理者だけが使えます。」"
    source: [FR2.4, AC2.3.4, NFR3, K2]
  - id: BR11.2
    statement: 担当者は、重ならない担当者 ID と氏名で登録し、仮のパスワードを同時に出す
    category: validation
    applies_to: [StaffMember]
    trigger: 担当者を登録する
    logic: >
      担当者 ID は半角の英字、数字、ハイフンで 1 から 20 文字、小文字にそろえる。氏名は 1 から 50 文字。「管理者にする」は、選ばなければ「いいえ」とする。
      IF 同じ担当者 ID がある（停止中も含む） THEN 断る。2 人が同時に登録しても、1 人だけが登録できる。
      担当者 ID は後から変えられず、担当者は削除できない。
    violation: "invalid-input。「この担当者IDは使われています。」「半角の英字、数字、ハイフンで、20文字までで入れてください。」「氏名を入れてください。」「50文字までで入れてください。」"
    source: [FR2.4, AC2.3.1, Q2]
  - id: BR11.3
    statement: 担当者の氏名と、管理者かどうかは、後から変えられる
    category: policy
    applies_to: [StaffMember]
    trigger: 担当者を変更する
    logic: BR1.5 と BR1.6 を使う。管理者かどうかの変更は、その人の次の操作から効く。ログインは終わらせない。停止中の担当者も変えられる
    violation: changed-by-other、not-found、last-admin（BR11.5）
    source: [Q2, NFR8]
  - id: BR11.4
    statement: 停止した担当者は、次の操作から使えない
    category: authorization
    applies_to: [StaffMember, LoginSession]
    trigger: 担当者を停止する
    logic: isActive を「いいえ」にする。ログインの状態はここでは消さず、次の操作のときに BR3.10 で断って消す。使えない理由を本人に示すためである。停止したときに始まっていた操作は、最後まで行う
    violation: changed-by-other、not-found、last-admin（BR11.5）
    source: [FR2.4, AC2.3.2, K2]
  - id: BR11.5
    statement: 使える管理者を、いつも 1 人以上残す
    category: constraint
    applies_to: [StaffMember]
    trigger: 管理者を停止する、管理者から外す
    logic: >
      IF その操作の後に、isActive と isAdmin がどちらも「はい」の担当者が 1 人もいなくなる THEN 断る。
      使える管理者の数を変える処理は 1 つずつ行う。2 人の管理者がお互いを同時に停止しても、1 人は残る。
      ほかに使える管理者がいれば、自分自身も停止でき、管理者から外せる。
    violation: "last-admin。停止は「管理者が 1人だけのため停止できません。」、外すのは「管理者が 1人だけのため、管理者から外せません。」"
    source: [FR2.8, AC2.3.3, Q2]
  - id: BR11.6
    statement: 停止の解除と同時に、新しい仮のパスワードを出す
    category: authorization
    applies_to: [StaffMember, LoginSession]
    trigger: 担当者の停止を解除する
    logic: 1 つのまとまりの中で、isActive を「はい」にし、BR11.7 と同じ処理を行う。前のパスワードと、残っていたログインは使えなくなる。管理者かどうかは、停止する前のままとする
    violation: changed-by-other、not-found
    source: [Q1]
  - id: BR11.7
    statement: 管理者は、使える担当者の仮のパスワードを出せる
    category: authorization
    applies_to: [StaffMember, LoginSession]
    trigger: 仮のパスワードを出す
    logic: >
      前のパスワードを使えなくし、失敗の回数と停止の期限を解き、その人のログインをすべて消す（BR3.7、BR3.13）。出した時刻の 24 時間後に切れる（BR3.4）。
      IF 停止中の担当者である THEN 断る。解除（BR11.6）を使う。
      画面を開いたときの version を渡し、違えば断る。同じ送信が 2 回届いても、2 つ目は断られ、先に示した仮のパスワードは使えるまま残る。
      自分自身にも出せる。そのときは、自分のログインも終わる。
    violation: "admin-only、not-found、changed-by-other、account-stopped「停止中の担当者には出せません。停止を解除すると、仮のパスワードが出ます。」"
    source: [FR2.5, FR2.7, AC2.4.2, AC2.4.3, K9]
  - id: BR11.8
    statement: 仮のパスワードは、出した直後の画面に 1 回だけ示す
    category: policy
    applies_to: [StaffMember]
    trigger: 登録、停止の解除、仮のパスワードを出すこと
    logic: 確定できたときだけ、担当者 ID、仮のパスワード、使える期限を示す。初めは伏せておき、「表示する」で見せる。元に戻せる形では保存せず、画面を離れた後は見せない。操作の記録にも、動作の記録にも残さない
    violation: なし
    source: [NFR4, AC2.4.4, K9, mockups の S9]

  # 12. 操作の記録を見る
  - id: BR12.1
    statement: 操作の記録は、社内の担当者ならだれでも見られる
    category: authorization
    applies_to: [OperationEntry]
    trigger: 操作の記録を開く
    logic: ログインした担当者だけが見られる。管理者でなくてもよい。ログインしていない人と、得意先は拒む
    violation: not-logged-in
    source: [FR16.2, AC9.1.3, NFR3]
  - id: BR12.2
    statement: 操作の記録に、変えることと消すことの入口を作らない
    category: authorization
    applies_to: [OperationEntry]
    trigger: 操作の記録の画面と、受け付けるすべての操作
    logic: 画面にも、受け付ける側にも、探すことと見ることだけを作る。保存する場所でも、この仕組みが記録を変える許しを持たない
    violation: 入口がない
    source: [FR16.2, AC9.1.2, K3]
  - id: BR12.3
    statement: 操作の記録は、期間、担当者、種類で絞り込める
    category: validation
    applies_to: [OperationEntry]
    trigger: 操作の記録を探す
    logic: >
      期間は、始めの日の 0 時から、終わりの日の終わりまで（日本時間）とする。初めは今日を含む 7 日分とする。
      この「今日」は、確かめのために指定した日付（BR5.9）ではなく、本当の日付とする。記録の日時が本当の時刻だからである。
      担当者は、停止中も含む全員と、「この PC の命令」から 1 つ、または「すべて」。種類は、登録された種類から 1 つ、または「すべて」。条件は、すべてに当てはまるものを示す。
      IF 始めの日が終わりの日より後である、または日付でない THEN 探さずに誤りを示し、入力を残す。選択肢にない担当者や種類が届いたら、当てはまるものがないとする。
    violation: "invalid-input。「始めの日は、終わりの日と同じか、前の日にしてください。」「日付を入れてください。」"
    source: [FR16.2, Q6, mockups の S11]
  - id: BR12.4
    statement: 操作の記録は、新しい順に 50 件ずつ示す
    category: policy
    applies_to: [OperationEntry]
    trigger: 操作の記録を探す
    logic: >
      日時の新しい順、同じ日時なら後から足したものを先にする。日時、担当者の今の氏名、種類、対象、内容を示す。命令による記録の担当者は「この PC の命令」とする。
      personalContent があれば内容の後に示し、消された記録では「個人情報は消されています。」と示す。
      種類に名前が登録されていなければ「その他の操作」と示し、記録は隠さない。
    violation: なし
    source: [AC9.1.1, K3, mockups の S11]
  - id: BR12.5
    statement: U2 の操作も、すべて操作の記録に残す
    category: policy
    applies_to: [OperationEntry]
    trigger: 停止、停止の解除、削除、店の連絡先の保存、担当者の登録、変更、停止、停止の解除、仮のパスワードを出すこと
    logic: >
      変更と同じまとまりの中で足す（BR1.7）。1 つの操作で 1 件を残す。担当者の登録と停止の解除では、仮のパスワードを出したことも、その 1 件の内容に書く。
      停止と削除では、名称を内容に残す。削除した後も、何を消したか分かるようにするためである。商品の変更では、写真を変えたこと、外したことを残す。
      店の電話番号と、担当者の氏名は、変えたことだけを残し、値を残さない（BR7.3）。受付時間と、管理者にしたこと、外したことは残す。パスワードは残さない。
    violation: 記録できなければ、操作も行わない
    source: [FR16.2, AC2.4.4, NFR4, K3]
```

## まとめ

| 番号 | 内容 | もと |
|---|---|---|
| BR8.1〜BR8.11 | 停止、停止の解除、削除、注文できる商品 | FR1.4、FR1.7、NFR7 |
| BR9.1〜BR9.6 | 写真の形、縮め方、置き方、消し方 | FR1.3、Q3、Q4 |
| BR10.1〜BR10.2 | 店の連絡先 | FR1.6 |
| BR11.1〜BR11.8 | 担当者の登録、変更、停止、仮のパスワード | FR2.4、FR2.5、FR2.7、FR2.8、Q1、Q2 |
| BR12.1〜BR12.5 | 操作の記録を探して見ること、U2 の記録 | FR16.2、Q6 |

## 境目の扱い

| 境目 | 扱い |
|---|---|
| 写真がちょうど 5,242,880 バイト | 受け付ける |
| 長い辺がちょうど 1,600 ピクセル | 縮めない |
| 写真を外してから、ちょうど 31 日 | 消す |
| 使える管理者が 2 人いて、1 人が自分を停止する | できる。残りは 1 人になる |
| 使える管理者が 1 人と、停止中の管理者が 1 人 | 使える 1 人は停止できない |
| 操作の記録の、終わりの日の 23 時 59 分 59 秒の記録 | 含める |
| 操作の記録の、期間の始めと終わりが同じ日 | その 1 日分を示す |
