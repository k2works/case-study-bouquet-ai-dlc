# 業務の決まり（Rules）- U1 最初に通す版

U1 で守る決まりです。断る理由の名前（`INVALID_INPUT` など）は契約 C0 によります。後のユニットが足す決まりは、最後の表にまとめました。

```yaml
rules:
  - id: BR1.1
    statement: 保存すると壊れる入力を断る
    category: validation
    applies_to: [Item, Bouquet, Customer, Order]
    trigger: 登録、または注文の確定
    logic: IF 必須の項目が空（空白だけも含む）、整数や日付でない、最小値より小さい、保存できる範囲を超える、指した単品がない、のどれかがある THEN 断る
    violation: 何も保存せず INVALID_INPUT を返し、見つかった誤りをすべて errors に入れる。長さと大きさの上限の値は、NFR Requirements の Q5 による。U1 の画面は「入力を確かめてください。」とだけ出し、パスワードのほかの入力を残す
    source: FR1.1, FR1.2, FR2.1, FR2.2, FR3.1, FR4.2, Q3
  - id: BR1.2
    statement: 1 つの操作の保存は、すべて成功するか、何も残らないかのどちらかにする
    category: constraint
    applies_to: [Customer, LoginSession, Item, Bouquet, OrderSubmission, Order]
    trigger: すべての保存
    logic: IF 途中で失敗した THEN その操作で保存したものをすべて取り消す
    violation: failed を返し、画面に「保存できませんでした。もう一度お試しください。」と出す
    source: NFR8
  - id: BR1.3
    statement: 日付は日本時間の 0 時で区切り、1 つの操作の中では同じ「今日」を使う
    category: policy
    applies_to: [Order]
    trigger: 今日の日付を使う操作
    logic: 操作の初めに今日を 1 回だけ求め、その操作の終わりまで使う。テストでは日時を指定できる
    violation: なし
    source: NFR9
  - id: BR1.4
    statement: 個人情報をログとアドレスに出さない
    category: policy
    applies_to: [Customer, StaffMember, Order]
    trigger: ログを書くとき、画面のアドレスを作るとき
    logic: 氏名、住所、電話番号、メールアドレス、パスワード、お届けメッセージ、ログインの状態の番号、確定用の番号を、ログとアドレスに入れない
    violation: なし（作り方で防ぎ、自動テストで確かめる）
    source: NFR6
  - id: BR1.5
    statement: 想定外の故障を記録し、利用者には次にできることを示す
    category: policy
    applies_to: [すべての操作]
    trigger: 想定外の故障
    logic: IF 想定外の故障が起きた THEN 日時、起きた場所、操作の名前をログに残し、failed を返す
    violation: 保存では「保存できませんでした。もう一度お試しください。」、表示では「表示できませんでした」と「もう一度読み込む」を出す
    source: NFR10

  - id: BR2.1
    statement: 会員登録で得意先のアカウントを作る
    category: policy
    applies_to: [Customer]
    trigger: S-09 の「登録する」
    logic: 氏名、メールアドレス、電話番号、パスワードがそろい、BR2.2 と BR2.3 に合えば、Customer を作り、続けてログインした状態にする
    violation: BR1.1 と同じ
    source: FR3.1
  - id: BR2.2
    statement: 同じメールアドレスのアカウントを、得意先どうし、スタッフどうしで 2 つ作らない
    category: constraint
    applies_to: [Customer, StaffMember]
    trigger: 会員登録、初期データの投入
    logic: 前後の空白を除き、小文字にそろえた値で比べる。IF 同じ値がある THEN 断る。同時に 2 回届いたときも 1 つだけ作る
    violation: INVALID_INPUT（email に DUPLICATE）。U1 の画面は「入力を確かめてください。」と出し、登録済みとは示さない
    source: FR3.2, Q3
  - id: BR2.3
    statement: パスワードは 12 文字以上とし、元に戻せない形で保存する
    category: constraint
    applies_to: [Customer, StaffMember]
    trigger: 会員登録、初期データの投入
    logic: 空白も含めて入れたとおりに数える。IF 12 文字より短い THEN 断る。保存するのは、元に戻せない値だけ
    violation: INVALID_INPUT（password に TOO_SHORT）
    source: NFR4
  - id: BR2.4
    statement: メールアドレスとパスワードが合えばログインさせる
    category: authorization
    applies_to: [LoginSession]
    trigger: S-08 または S-10 の「ログインする」
    logic: S-08 は得意先だけ、S-10 はスタッフだけを探す。IF 合う THEN 新しい番号の LoginSession を作る
    violation: どちらの誤りでも、同じ「メールアドレスまたはパスワードが違います。」を出す
    source: FR3.4, FR10
  - id: BR2.5
    statement: 1 つのブラウザーでのログインは 1 つだけにする
    category: policy
    applies_to: [LoginSession]
    trigger: ログインの成功、会員登録の成功
    logic: IF そのブラウザーに前のログインの状態がある THEN 前のものを消して、新しいものに替える。得意先とスタッフの切り替えも同じ
    violation: なし
    source: FR10.3、補足

  - id: BR3.1
    statement: 単品を登録し、一覧に出す
    category: policy
    applies_to: [Item]
    trigger: S-04b の「保存する」
    logic: 品質維持日数と購入単位は 1 以上、リードタイムは 0 以上の整数。前後の空白を除いた名前で保存し、一覧には itemId の小さい順（登録した順）に出す
    violation: BR1.1 と同じ
    source: FR1.1, FR1.2
  - id: BR3.2
    statement: 花束を、1 行以上の単品と数量で登録する
    category: policy
    applies_to: [Bouquet]
    trigger: S-05b の「保存する」
    logic: 価格と数量は 1 以上の整数。販売状態は、いつも「販売中」にする
    violation: BR1.1 と同じ
    source: FR2.1, FR2.2, Q5
  - id: BR3.3
    statement: 商品一覧に、販売中の花束を、ログインなしで見せる
    category: policy
    applies_to: [Bouquet]
    trigger: S-01 を開く
    logic: 販売中の花束の名前と価格を、bouquetId の小さい順（登録した順）に出す。写真の場所には「写真は準備中です」と出す
    violation: なし
    source: FR2.3, FR2.4, FR3.3
  - id: BR3.4
    statement: 使える最後の日は、入荷日に品質維持日数を足した日とする
    category: calculation
    applies_to: [Item]
    trigger: 契約 C3 の「使える最後の日を求める」
    logic: usableUntil = arrivedOn + shelfLifeDays
    violation: 単品がなければ NOT_FOUND
    source: FR8.4, ADR-005
  - id: BR3.5
    statement: 発注した場合の入荷日は、発注日にリードタイムを足した日とする
    category: calculation
    applies_to: [Item, Bouquet]
    trigger: 契約 C3 の「発注の条件を読む」「注文する花束の内容を読む」
    logic: 単品は arrivesOn = orderedOn + leadTimeDays。花束は materialsArriveOn = orderedOn + 使う単品のうち最も長い leadTimeDays
    violation: 単品または花束がなければ NOT_FOUND
    source: FR4.3, FR9.7, ADR-005

  - id: BR4.1
    statement: 注文には得意先のログインが要り、ログインの後に、選んだ花束の注文へ戻す
    category: authorization
    applies_to: [Order]
    trigger: S-01 の「この花束を注文する」、S-02 を開く
    logic: IF ログインしていない THEN 選んだ花束の ID だけを持って S-08 へ進み、ログインまたは会員登録の後に S-02a を開く。戻り先に、花束の ID のほかの値は受け付けない。花束の ID がなければ S-01 を開く
    violation: S-08 を開く
    source: FR3.3
  - id: BR4.2
    statement: 支払いはシステムの外で行うことを示し、カード番号を受け取らない
    category: policy
    applies_to: [Order]
    trigger: S-02a と S-02b の表示
    logic: 事前に登録したクレジットカードで支払うこと、カードの登録と請求はこのシステムの外で行うことを出す。カード番号の欄は置かない
    violation: なし
    source: FR4.9
  - id: BR4.3
    statement: 確認の画面を開くたびに、確定用の番号を発行する
    category: constraint
    applies_to: [OrderSubmission]
    trigger: S-02b を開く
    logic: 推測できない番号を作り、発行した相手と日時とともに保存する
    violation: 保存に失敗したら failed
    source: FR4.7, Q1
  - id: BR4.4
    statement: 本人に発行した確定用の番号でだけ、注文を確定できる
    category: authorization
    applies_to: [OrderSubmission, Order]
    trigger: S-02b の「この内容で注文する」
    logic: IF 番号が発行されていない、または発行した相手と操作者が違う THEN 断る
    violation: 受注を作らず INVALID_INPUT（submissionKey に FORMAT）。2 つの場合を区別しない
    source: FR4.7, NFR5, Q1
  - id: BR4.5
    statement: 確定すると、状態が「受注済」の受注を 1 件作る
    category: policy
    applies_to: [Order]
    trigger: S-02b の「この内容で注文する」
    logic: 受付方法は WEB、受付日時は今、出荷日は届け日の前日。花束 1 つ、届け先 1 つとする
    violation: BR1.1 または BR4.4 と同じ
    source: FR4.1, FR4.4, FR5.4
  - id: BR4.6
    statement: 注文したときの花束と注文した人の情報を、受注に写す
    category: policy
    applies_to: [Order]
    trigger: 受注を作るとき
    logic: 花束の名前・価格・構成は Catalog から、氏名と電話番号は Accounts から、確定のときに読んで写す。画面から送られた名前や価格は使わない
    violation: 花束または得意先がなければ NOT_FOUND
    source: FR2.5, ADR-003
  - id: BR4.7
    statement: 注文番号は、受け付けた順の通し番号とする
    category: constraint
    applies_to: [Order]
    trigger: 受注を作るとき
    logic: 1 から始めて増やす。同時の注文でも同じ番号を使わない。保存に失敗した番号は欠番になってもよい。画面には 5 桁になるまで前に 0 を付けて出し、6 桁からはそのまま出す
    violation: なし
    source: FR4.8, Q2
  - id: BR4.8
    statement: 完了の画面に、注文番号、花束、届け日、届け先を出す
    category: policy
    applies_to: [Order]
    trigger: S-02c を開く
    logic: 注文番号から受注を読み、写した内容を出す
    violation: BR5.4 と同じ
    source: FR4.8
  - id: BR4.9
    statement: 受注一覧に、すべての受注を出す
    category: policy
    applies_to: [Order]
    trigger: S-03 を開く
    logic: 注文番号、得意先、花束、届け先の氏名、出荷日、届け日、状態を、注文番号の順に出す
    violation: なし
    source: FR5.1

  - id: BR5.1
    statement: 画面から呼ばれる入口は、呼ばれるたびに操作者と役割を確かめる
    category: authorization
    applies_to: [すべての操作]
    trigger: 画面から呼ばれる入口
    logic: ログインの状態の番号から、Accounts が操作者を求める。画面が名乗る操作者や役割は使わない。IF 下の許可の表に合わない THEN 断る。表にない操作は、誰であっても断る
    violation: NOT_LOGGED_IN、STAFF_ONLY、CUSTOMER_ONLY、ROLE_MISSING のどれか。何も読み書きしない
    source: NFR5, FR10.1, ADR-006
  - id: BR5.2
    statement: 断った理由で、行き先を決める
    category: policy
    applies_to: [画面]
    trigger: BR5.1 で断られたとき
    logic: 得意先向けの画面の NOT_LOGGED_IN と CUSTOMER_ONLY は S-08、スタッフ向けの画面の NOT_LOGGED_IN と STAFF_ONLY は S-10、ROLE_MISSING は「この画面は使えません。」を出す
    violation: なし
    source: FR10.2, Q5
  - id: BR5.3
    statement: 部品どうしの入口は、画面から呼べないようにする
    category: authorization
    applies_to: [Catalog, Ordering, Accounts]
    trigger: 部品どうしの呼び出し
    logic: 画面が使う入口と分け、画面からは呼び出せない場所に置く
    violation: なし（作り方で防ぎ、自動検査で確かめる）
    source: ADR-006
  - id: BR5.4
    statement: 得意先は、自分の注文だけを読める
    category: authorization
    applies_to: [Order]
    trigger: 契約 C4 の「自分の注文を読む」
    logic: IF 受注がない、または受注の得意先が操作者と違う THEN 断る
    violation: どちらも NOT_FOUND。画面は「ページが見つかりません」と、商品一覧へのリンクを出す
    source: FR10.3, NFR5

  - id: BR6.1
    statement: スタッフのメニューには、U1 で作った画面だけを出す
    category: policy
    applies_to: [画面]
    trigger: スタッフ向けの画面の表示
    logic: 受注（S-03）、単品（S-04）、花束（S-05b）を出す。各行に使える役割を書いておく。役割による出し分けは U2 が足す
    violation: なし
    source: FR10.2, Q5
  - id: BR6.2
    statement: スタッフのログインの直後は、使える最初の画面を開く
    category: policy
    applies_to: [画面]
    trigger: S-10 でのログインの成功
    logic: 受注一覧、単品の一覧、花束の登録の順に見て、役割が合う最初の画面を開く
    violation: なし
    source: FR10.2, Q5

  - id: BR7.1
    statement: 開発用の初期データは、開発とテストのときだけ入れる
    category: constraint
    applies_to: [StaffMember]
    trigger: 初期データの投入の操作
    logic: 全役割の 1 人と、役割を 1 つだけ持つ 3 人を作る。IF 開発またはテストの設定だと示されていない THEN 入れずに止める。もう一度動かしても、人数は増えない
    violation: 何も作らず、止めた理由を出す
    source: FR10.4, Q4
  - id: BR7.2
    statement: 初期データのパスワードを、コードにもリポジトリにも書かない
    category: policy
    applies_to: [StaffMember]
    trigger: 初期データの投入の操作
    logic: 手元の設定から読む。IF 設定がない、または BR2.3 に合わない THEN 入れずに止める
    violation: 足りない設定の名前だけを出す。値は出さない
    source: NFR4, Q4
```

## 許可の表（U1 の入口）

| 部品 | 操作 | 使える人 | 契約 |
| :--- | :--- | :--- | :--- |
| Catalog | 販売中の花束を読む（S-01 の一覧と、S-02a・S-02b で選んだ花束の名前と価格） | 誰でも | C3 |
| Catalog | 単品の一覧を読む | 仕入スタッフ、受注スタッフ、フローリスト | C3 |
| Catalog | 単品を登録する | 仕入スタッフ | ユニットの中 |
| Catalog | 花束を登録する | フローリスト | ユニットの中 |
| Ordering | 注文の入力を確かめる、確定用の番号を発行する、WEB の注文を確定する | 得意先 | C4（入力の確かめはユニットの中） |
| Ordering | 自分の注文を読む | 得意先（自分の注文だけ） | C4 |
| Ordering | 受注の一覧を読む | 受注スタッフ | ユニットの中 |
| Accounts | 会員登録、ログイン | 誰でも | ユニットの中 |
| Accounts | 画面に出す操作者を読む | ログインしている本人 | C1 |

S-04 の画面は、仕入スタッフだけが使います。単品の一覧を読む入口は、花束の登録の画面（フローリスト）でも使います。

## 決まりのまとめ

| 組 | 内容 | ID |
| :--- | :--- | :--- |
| BR1 | 共通（入力、保存、日付、個人情報、故障） | BR1.1〜BR1.5 |
| BR2 | アカウントとログイン | BR2.1〜BR2.5 |
| BR3 | 単品と花束、日数の計算 | BR3.1〜BR3.5 |
| BR4 | 注文と受注 | BR4.1〜BR4.9 |
| BR5 | 許可 | BR5.1〜BR5.4 |
| BR6 | スタッフのメニューと最初の画面 | BR6.1〜BR6.2 |
| BR7 | 開発用の初期データ | BR7.1〜BR7.2 |

## U1 では守らない決まり

U1 だけでは、次のことが起こります。どれも、足すユニットが決まっています。

| U1 で起こること | 足すユニット |
| :--- | :--- |
| 同じ確定を 2 回行うと、受注が 2 件できる。確定用の番号の期限も見ない | U4 |
| 過ぎた日や、間に合わない日を届け日に選べる。メッセージの長さも見ない | U4 |
| 何回失敗してもログインを試せる。2 時間たってもログインが切れない。ログアウトの操作がない | U2 |
| 欄ごとの誤りの理由が出ない | U2（会員登録）、U3（単品と花束）、U4（注文） |
| 同じ名前の単品や、同じ単品が 2 行ある花束を登録できる | U3 |
| 使えない画面の名前もメニューに出る（開いても使えない） | U2 |
| 確定用の番号の発行の記録が、使わないものも残り続ける | U4 |

このため、U1 の版は本番では使いません。

## Sources

- `inception/requirements-analysis/requirements.md`、`inception/user-stories/stories.md`
- `inception/domain-design/components.md`、`inception/domain-design/decisions.md`
- `inception/contract-design/contract-summary.md`、`inception/units-generation/unit-of-work-story-map.md`
- `inception/refined-mockups/interaction-spec.md`、`functional-design-questions.md`（Q1〜Q5）
