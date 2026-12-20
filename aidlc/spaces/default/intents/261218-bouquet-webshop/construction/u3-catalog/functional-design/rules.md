# 業務の決まり（Rules）- U3 商品

U3 で足す決まりです。U1 と U2 の決まりは、ここで「改める」と書いたもののほかは、そのまま守ります。番号は、U2 の続きの BR13 から始めます。

```yaml
rules:
  - id: BR13.1
    statement: 単品の入力の誤りを、欄ごとに理由と直し方で示す
    category: validation
    applies_to: [Item]
    trigger: S-04b の「保存する」（登録と修正）
    logic: 5 つの欄を最後まで調べ、欄ごとに最初に当てはまった誤りを 1 つ返す。条件と文章は「入力の誤りの文章」の表による。リードタイムの 0 は受け付ける
    violation: 保存せず INVALID_INPUT。画面の上に「n か所を直してください」（n の数え方は「入力の誤りの文章」の下による）、各欄の下に理由を出し、最初の誤りの欄へキーボードの位置を移す。入力はすべて残す
    source: FR1.1, FR1.2
  - id: BR13.2
    statement: 同じ名前の単品を 2 つ作らない
    category: constraint
    applies_to: [Item]
    trigger: S-04b の「保存する」（登録と修正）
    logic: 前後の空白を除き、IF ほかの単品と文字がまったく同じ THEN 断る。修正では、自分自身とは比べない。同時に 2 つ届いたときも、1 つだけを通す
    violation: INVALID_INPUT（name に DUPLICATE）。「同じ名前の単品が、すでに登録されています。」
    source: FR1.3
  - id: BR13.3
    statement: 仕入スタッフは、単品の 5 つの項目を直せる
    category: policy
    applies_to: [Item]
    trigger: S-04 の「直す」、S-04b の「保存する」
    logic: 今の値を入れた入力欄を出し、BR13.1、BR13.2、BR16.1 を通れば置き換える。保存した後は S-04 を開き、保存したことを出す
    violation: 誤りがあれば、元の値を保つ。対象の単品がなければ NOT_FOUND
    source: FR1.5, FR1.2
  - id: BR13.4
    statement: 日数の変更は、次の計算から使い、受け付け済みの注文の日付は変えない
    category: policy
    applies_to: [Item]
    trigger: 品質維持日数、リードタイムの変更
    logic: 使える最後の日と、発注した場合の入荷日は保存せず、契約 C3 が呼ばれるたびに最新の値から求める（U1 の決まり 3.4 と 3.5）。受注の届け日と出荷日には触れない。修正の画面には、保存の手前に影響の説明を出す
    violation: なし
    source: FR1.5
  - id: BR13.5
    statement: 単品と花束を削除する操作を置かない
    category: policy
    applies_to: [Item, Bouquet]
    trigger: S-04、S-04b、S-05、S-05b の表示
    logic: 画面にも入口にも、削除する操作を作らない。花束を売らないときは販売停止にする
    violation: なし
    source: FR1.4

  - id: BR14.1
    statement: 花束の入力の誤りを、欄と行ごとに理由と直し方で示す
    category: validation
    applies_to: [Bouquet]
    trigger: S-05b の「保存する」（登録と修正）
    logic: 名前、価格、販売状態、単品と数量の各行を最後まで調べ、欄ごとに最初に当てはまった誤りを 1 つ返す。行の誤りには、画面での行の番号を付ける。条件と文章は「入力の誤りの文章」の表による
    violation: BR13.1 と同じ。足した行、外した行も、送ったときのまま残す
    source: FR2.1, FR2.2
  - id: BR14.2
    statement: 花束には、単品が 1 種類以上要る
    category: validation
    applies_to: [Bouquet]
    trigger: S-05b の「保存する」
    logic: 単品も数量も空の行は、ないものとして扱う。IF 残りの行が 1 つもない THEN 断る
    violation: INVALID_INPUT（composition に EMPTY）。「単品を 1 つ以上選んでください。」を、使う単品の表の上に出す
    source: FR2.1
  - id: BR14.3
    statement: 1 つの花束に、同じ単品は 1 行だけにする
    category: constraint
    applies_to: [Bouquet]
    trigger: S-05b の「保存する」
    logic: IF 前の行と同じ単品を選んだ行がある THEN 断る。数量は合計しない
    violation: INVALID_INPUT（2 行目以降の itemId に DUPLICATE。detail は単品名）。「（単品名）が（行数）行あります。1 行にまとめてください。」を、使う単品の表の上に単品ごとに 1 回出し、2 行目以降の欄を誤りとして示す
    source: FR2.1
  - id: BR14.4
    statement: 同じ名前の花束を 2 つ作らない
    category: constraint
    applies_to: [Bouquet]
    trigger: S-05b の「保存する」（登録と修正）
    logic: 比べ方は BR13.2 と同じ。販売停止の花束とも比べる
    violation: INVALID_INPUT（name に DUPLICATE）。「同じ名前の花束が、すでに登録されています。」
    source: Q2
  - id: BR14.5
    statement: フローリストは、花束の名前、価格、構成、販売状態を直せる。受け付け済みの受注は変えない
    category: policy
    applies_to: [Bouquet]
    trigger: S-05 の「直す」、S-05b の「保存する」
    logic: 販売停止の花束も直せる。今の値を入れた入力欄を出し、BR14.1〜BR14.4 と BR16.1 を通れば、4 つをまとめて置き換える。受注は、注文したときに写した名前、価格、構成を使い続ける（U1 の決まり 4.6）。保存した後は S-05 を開き、保存したことを出す
    violation: 誤りがあれば、どの項目も変えない。対象の花束がなければ NOT_FOUND
    source: FR2.5, FR2.6
  - id: BR14.6
    statement: スタッフ向けの花束の一覧に、販売停止の花束も状態とともに出す
    category: policy
    applies_to: [Bouquet]
    trigger: S-05 を開く
    logic: すべての花束の名前、価格、使う単品と数量、状態を、bouquetId の小さい順（登録した順）に出す。状態は色だけでなく文字でも示す。どの行にも「直す」と、販売状態を切り替えるボタンを出す
    violation: 1 つもなければ「花束はまだありません。先に単品を登録し、その後に花束を登録してください。」
    source: FR2.6

  - id: BR15.1
    statement: 一覧のボタンで、押したとおりの販売状態にする
    category: policy
    applies_to: [Bouquet]
    trigger: S-05 の「販売を止める」「販売中に戻す」
    logic: 花束と、変えた後の状態を受け取る。変わるときは saleStatus と revision だけを変える。IF すでにその状態 THEN 何も変えず、成功とする。画面を開いた後にほかの人が保存していても断らない。確かめの小窓は出さない
    violation: 対象の花束がなければ NOT_FOUND。故障なら failed で、状態は変えない
    source: FR2.4, Q3
  - id: BR15.2
    statement: 販売停止の花束は、新しく注文できない。受け付け済みの注文には影響しない
    category: constraint
    applies_to: [Bouquet, Order]
    trigger: S-01 と S-02a を開く、S-02a の「確認へ進む」、S-02b の「この内容で注文する」
    logic: S-01 には出さない。S-02a と「確認へ進む」では、ない花束と同じに扱う（U1 のまま）。確定のときは、操作者、入力、確定用の番号を確かめた後、受注を作る直前に、Ordering が Catalog から読んだ最新の販売状態を見て、IF 販売停止 THEN 断る。販売中に戻せば、どれも元のとおりに使える。受注の状態と内容は変えない
    violation: 確定は BOUQUET_STOPPED。受注を作らず、「この花束は、販売を停止しました。」と、商品一覧へ戻る「花束を選び直す」を出す
    source: FR2.4, FR4.10
  - id: BR15.3
    statement: 販売中の花束がないときは、そのことを商品一覧に出す
    category: policy
    applies_to: [画面]
    trigger: S-01 を開く
    logic: IF 販売中の花束が 1 つもない THEN 「現在、注文できる花束がありません。」を出す。故障で読めないときの表示とは分ける
    violation: なし
    source: FR2.4

  - id: BR16.1
    statement: 画面を開いた後にほかの人が保存していたら、上書きしない
    category: constraint
    applies_to: [Item, Bouquet]
    trigger: S-04b と S-05b の修正の「保存する」
    logic: 画面を開いたときの revision を一緒に受け取る。IF 今の revision と違う、または形が壊れている THEN 断る。入力の誤りより先に確かめる。同じ revision の保存が同時に 2 つ届いたときは、1 つだけを通す。通ったら revision を 1 増やす
    violation: ALREADY_UPDATED。「ほかの人が先に更新しました。入力した内容は、この画面に残っています。」と「最新の内容を見る」を出す。選ぶと修正の画面を開き直し、入力した内容は消える。そのことをリンクの横に書く
    source: Q1
  - id: BR16.2
    statement: 単品は仕入スタッフ、花束はフローリストだけが、登録し直せる
    category: authorization
    applies_to: [Item, Bouquet]
    trigger: U3 で足す入口と画面
    logic: 「許可の表」による。確かめ方と、断ったときの行き先は、U1 の決まり 5.1 と U2 の決まり 12.2、12.4 のとおり。対象があるかどうかより先に、役割を確かめる
    violation: NOT_LOGGED_IN、SESSION_EXPIRED、STAFF_ONLY、ROLE_MISSING のどれか。何も読み書きしない
    source: FR10.1, FR10.2, NFR5
  - id: BR16.3
    statement: メニューの「花束」は、花束の一覧を開く
    category: policy
    applies_to: [画面]
    trigger: メニュー、フローリストだけの役割の人のログインの直後、S-13 の戻るボタン
    logic: 開く先を S-05b から S-05 に替える。並びの順は変えない。U3 で足す画面を、ログインの後の戻り先に加える（「戻り先に足す行」）
    violation: なし
    source: FR2.6, FR10.2
```

## 入力の誤りの文章

上から順に調べます。上限の値は、U1 の性能・安全の条件で決めたものです。

| 画面 | 欄 | 条件 | 理由 | 文章 |
| :--- | :--- | :--- | :--- | :--- |
| S-04b、S-05b | 名前、価格、日数、購入単位、仕入先 | 空 | EMPTY | （項目名）を入力してください。 |
| S-04b、S-05b | 名前、仕入先 | 100 文字より長い | TOO_LONG | 100 文字以内で入力してください。 |
| S-04b、S-05b | 名前、仕入先 | 保存できない文字がある | FORMAT | 使えない文字が入っています。入力し直してください。 |
| S-04b | 単品名 | 同じ名前がある | DUPLICATE | 同じ名前の単品が、すでに登録されています。 |
| S-05b | 花束の名前 | 同じ名前がある | DUPLICATE | 同じ名前の花束が、すでに登録されています。 |
| S-04b | 品質維持日数、購入単位 | 整数でない、0 以下 | FORMAT、OUT_OF_RANGE | 1 以上の整数を入力してください。 |
| S-04b | リードタイム | 整数でない、マイナス | FORMAT、OUT_OF_RANGE | 0 以上の整数を入力してください。 |
| S-05b | 価格、数量 | 整数でない、0 以下 | FORMAT、OUT_OF_RANGE | 1 以上の整数を入力してください。 |
| S-04b、S-05b | 日数（365）、購入単位と数量（9,999）、価格（9,999,999） | 上限より大きい | OUT_OF_RANGE（detail は上限） | （上限）以下の整数を入力してください。 |
| S-05b | 販売状態 | 2 つのどちらでもない | FORMAT | 販売中か販売停止を選んでください。 |
| S-05b | 行の単品 | 数量だけが入っている | EMPTY | 単品を選んでください。 |
| S-05b | 行の単品 | ない単品 | FORMAT | 単品を選び直してください。 |
| S-05b | 行の数量 | 単品だけが選ばれている | EMPTY | 数量を入力してください。 |
| S-05b | 使う単品 | 1 行もない | EMPTY | 単品を 1 つ以上選んでください。 |
| S-05b | 使う単品 | 同じ単品が 2 行以上 | DUPLICATE（detail は単品名） | （単品名）が（行数）行あります。1 行にまとめてください。 |
| S-05b | 使う単品 | 50 行より多い | TOO_LONG | 使う単品は 50 行までにしてください。 |

- 「n か所」の n は、誤りの理由を出す欄の数です。行の中の欄は 1 つずつ数えます。同じ単品の行は、2 行目以降の単品の欄を 1 つずつ数えます（同じ単品が 3 行なら 2 か所）。「単品を 1 つ以上」と「50 行まで」は、表全体で 1 か所と数えます。
- 「（行数）行あります」の行数は、同じ単品を選んだ行の合計です。画面が、その単品の DUPLICATE の数に 1 を足して求めます。
- 名前と仕入先は、前後の空白を除いて保存し、除いた後の長さを調べます。空白には、全角の空白も含みます。「保存できない文字」は、改行やタブなどの制御文字と、文字として壊れているものです。どちらも U1 で作った検査と同じです。
- 数字は半角だけを受け付けます。数字の欄の説明に「半角の数字」と書きます（補足）。
- 上限、保存できない文字、行の片方だけの入力、販売状態、50 行の文章は補足です。画面の操作では、販売状態とない単品の誤りは起こりません。作り変えた送信への備えです。
- 同じ名前かどうかは、名前の欄にほかの誤りがないときだけ調べます。ほかの欄に誤りがあっても調べ、一度に出します。

## 許可の表（U3 の入口）

| 部品 | 操作 | 使える人 |
| :--- | :--- | :--- |
| Catalog | 直す単品を読む、単品を直す | 仕入スタッフ |
| Catalog | 販売停止も含む花束の一覧を読む、直す花束を読む、花束を直す、販売状態を変える | フローリスト |

「販売中の花束を読む」「単品の一覧を読む」「単品を登録する」「花束を登録する」は、U1 の許可のままです。

## 戻り先に足す行

U2 の「戻り先」の表に足します。

| 開いていた、または開こうとした画面 | 使えるログイン | ログインの後に開く画面 |
| :--- | :--- | :--- |
| S-04b の修正 | スタッフ（S-10） | 同じ単品の修正の画面。保存されている値を出す。ない単品なら「ページが見つかりません」 |
| S-05 | スタッフ（S-10） | S-05 |
| S-05 の販売状態の切り替え | スタッフ（S-10） | S-05。切り替えは行わない |
| S-05b の修正 | スタッフ（S-10） | 同じ花束の修正の画面。保存されている値を出す。ない花束なら「ページが見つかりません」 |

## U1 と U2 の決まりから改めるもの

| 決まり | 改めること |
| :--- | :--- |
| U1 の 1.1 の violation（「入力を確かめてください。」とだけ出す） | 単品は BR13.1、花束は BR14.1。注文は U4 まで U1 のまま |
| U1 の 3.1（単品の登録） | BR13.1 と BR13.2 を足す |
| U1 の 3.2（いつも「販売中」で登録する） | 画面で選んだ販売状態で登録する。はじめは「販売中」を選んだ状態にする。BR14.1〜BR14.4 を足す |
| U1 の 4.5（確定） | 花束が販売停止なら断る（BR15.2） |
| U2 の「最初の画面」の表 | フローリストだけの人は S-05 を開く（BR16.3） |

## 決まりのまとめ

| 組 | 内容 | ID |
| :--- | :--- | :--- |
| BR13 | 単品の検査と修正 | BR13.1〜BR13.5 |
| BR14 | 花束の検査と修正、一覧 | BR14.1〜BR14.6 |
| BR15 | 販売状態と商品一覧 | BR15.1〜BR15.3 |
| BR16 | 同時の修正、許可、メニュー | BR16.1〜BR16.3 |

## 知っておくこと

- **一覧で販売を止めた後に、前から開いていた修正の画面で保存すると、断られます。** 販売状態が変わると更新の回数も増えるためです。止めた花束が、古い画面の保存で、気づかないうちに販売中へ戻ることを防ぎます。
- **「最新の内容を見る」を選ぶと、入れかけの内容は消えます。** 在庫の画面（S-06）のように、自分の入力を参考として残すことはしません。単品は 5 項目、花束も短い入力なので、簡単な作りを選びます。
- **見た目が似ている名前は、別の名前として登録できます。** 「バラ」と「ﾊﾞﾗ」のような全角と半角の違いです。FR1.3 が決めているのは、前後の空白の扱いだけです。
- **販売停止と同時に届いた注文は、確定が先なら受け付けます。** 止める前に届いた注文と同じに扱います。

## Sources

- `inception/requirements-analysis/requirements.md`（FR1、FR2、FR4.10、FR10、NFR5）、`inception/user-stories/stories.md`
- `inception/contract-design/contract-summary.md`（C0、C1、C3、C4）、`inception/domain-design/components.md`
- `inception/units-generation/unit-of-work-story-map.md`
- `inception/refined-mockups/interaction-spec.md`、`inception/refined-mockups/mockups.md`
- `construction/u1-walking-skeleton/functional-design/rules.md`、`construction/u2-accounts/functional-design/rules.md`
- `functional-design-questions.md`（Q1〜Q3）
