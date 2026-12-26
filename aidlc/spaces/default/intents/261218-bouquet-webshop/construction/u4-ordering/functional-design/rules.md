# 業務の決まり（Rules）- U4 注文と受注

U4 で足す決まりです。U1、U2、U3 の決まりは、ここで「改める」と書いたもののほかは、そのまま守ります。番号は、U3 の続きの BR17 から始めます。「今日」は、操作の初めに 1 回だけ求めた日本時間の日付で、その操作の中では同じ日を使います（C0）。

```yaml
rules:
  - id: BR17.1
    statement: 選べる届け日は、花材がそろう日から決まる範囲とする
    category: calculation
    applies_to: [Order]
    trigger: S-02a を開く、S-02a の「確認へ進む」、S-02b の「この内容で注文する」
    logic: 最短の日 = 花材がそろう日 + 1 日。花材がそろう日 = 今日 + 花束に使う単品のうち最も長いリードタイム（Catalog が求める。C3、ADR-005）。最長の日 = 今日 + 90 日。両端の日を含む。リードタイムは、そのつど最新の値を読む。例：今日が 12 月 21 日、リードタイムが 2 日と 3 日なら、最短は 12 月 25 日
    violation: 最短より前は INVALID_INPUT（deliveryDate に TOO_EARLY。最短の日を添える）。最長より後は INVALID_INPUT（deliveryDate に TOO_LATE。最長の日を添える）
    source: FR4.3, AC2.4.1, AC2.4.2, AC2.4.3
  - id: BR17.2
    statement: 注文の入力の誤りを、欄ごとに理由で示す
    category: validation
    applies_to: [Order]
    trigger: S-02a の「確認へ進む」、S-02b の「この内容で注文する」、S-12 の「登録する」
    logic: 4 つの欄を最後まで調べ、欄ごとに最初に当てはまった誤りを 1 つ返す。届け日は、空、形が違う、BR17.1 の範囲の外。届け先の氏名、住所、電話番号は、前後の空白を除いて空、長さの上限（氏名 100、住所 200、電話番号 20 文字）を超える。お届けメッセージは、任意で、入れたなら見える文字で 200 文字以内（今の文字数を添える）。電話番号と住所の形（桁数、郵便番号）は調べない。文章は interaction-spec の「入力の誤りの文章」による
    violation: 保存せず INVALID_INPUT。画面の上に「n か所を直してください」、各欄の下に理由を出し、最初の誤りの欄へキーボードの位置を移す。入力はすべて残す
    source: FR4.2, AC2.4.2, AC2.4.3, AC2.4.4, AC2.4.5, AC2.4.7
  - id: BR17.3
    statement: 受け付け済みの注文の日付は、あとから変わらない
    category: constraint
    applies_to: [Order]
    trigger: 単品のリードタイムの修正など、受け付けた後の変更
    logic: 届け日と出荷日は、受注を作ったときの値のまま持つ。リードタイムを直しても、受け付け済みの受注は変えない。直した値は、次に注文する人の BR17.1 の範囲にだけ現れる
    violation: なし
    source: FR1.5, AC1.2.1
  - id: BR17.4
    statement: 届け日の欄の上に、選べる最短と最長の日を出す
    category: policy
    applies_to: [Order]
    trigger: S-02a と S-12 の表示
    logic: 「選べる届け日の範囲を読む」（C4）の結果を、日付の表示の形で出す。範囲を読めない（花束がない、販売停止）ときは、ない花束と同じに扱う（BR15.2）
    violation: なし
    source: FR4.3, AC2.4.2
  - id: BR17.5
    statement: 選べる届け日がない花束は、注文を始められない
    category: constraint
    applies_to: [Order]
    trigger: S-02a を開く、S-02a の「確認へ進む」、S-02b の「この内容で注文する」
    logic: IF BR17.1 の最短の日が最長の日より後（リードタイムが長い単品を含む花束）THEN S-02a は「この花束は、今は注文できません。」と出し、「確認へ進む」を出さない。「確認へ進む」と確定が送られても、届け日の範囲の外（TOO_EARLY）として断り、受注を作らない
    violation: INVALID_INPUT（deliveryDate に TOO_EARLY）。何も保存しない
    source: FR4.3, FR4.10, nfr-requirements-questions Q3

  - id: BR18.1
    statement: 確定用の番号は、発行から 24 時間だけ使える
    category: constraint
    applies_to: [OrderSubmission]
    trigger: 番号を発行するとき、S-02b の「この内容で注文する」
    logic: IF その番号の受注がまだなく（BR18.2 が先）、発行の日時から 24 時間を過ぎている、または発行の記録がない THEN 発行していない番号と同じに断る。受注がすでにある番号は、期限を過ぎていても最初の注文番号を返す。新しい番号を発行するとき、24 時間を過ぎた記録を消す。過ぎた番号で確定しようとした画面は、入力を残したまま、確認の画面から新しい番号でやり直すよう案内する
    violation: INVALID_INPUT（submissionKey に FORMAT）。受注を作らない
    source: contract-summary C4, U1 の決まり 4.3、4.4
  - id: BR18.2
    statement: 同じ確定用の番号で作る受注は、1 件だけ
    category: constraint
    applies_to: [Order]
    trigger: S-02b の「この内容で注文する」を続けて、または同時に 2 回以上
    logic: 操作者を確かめた後、入力の検査と期限の確かめより先に、その番号の受注を探す。IF 受注があり、本人の注文（WEB の受注は、受注の得意先が操作者と同じこと。受注が持つ得意先の番号で見るので、発行の記録が消えた後も確かめられる。電話の受注の本人の確かめは U8 が決める）THEN 内容を見ずに、最初の注文番号と「新しく作ったか＝いいえ」を返す。最初の受注が取り消されていても同じ。IF 受注があるが、本人の注文でない THEN 発行していない番号と同じに断る（INVALID_INPUT。submissionKey に FORMAT）。なければ、BR18.3 へ進む。同時に 2 つ届いて両方が「なし」と見たときは、データベースの重なりなしの決まりで 1 つだけが保存され、負けた方は、探し直して最初の注文番号を返す
    violation: なし（2 回目以降は成功として返す）
    source: FR4.7, AC2.5.2
  - id: BR18.3
    statement: 確定のときは、決まった順に確かめ直してから受注を作る
    category: validation
    applies_to: [Order]
    trigger: S-02b の「この内容で注文する」、S-12 の「登録する」
    logic: 次の順に、最初に当てはまった断りで止める。1 操作者の確認（U1 の決まり 5.1）、2 同じ番号の受注（BR18.2。期限の確かめより先に見るので、24 時間を過ぎた再送でも最初の注文番号を返せる）、3 入力（BR17.2 のうち、届け日の範囲以外）、4 確定用の番号（BR18.1）、5 花束を読む。なければ NOT_FOUND、6 花束が販売停止なら BOUQUET_STOPPED（BR15.2）、7 届け日の範囲（BR17.1。最新のリードタイムで）、8 受注を作る。受注には、花束の名前・価格・構成と、注文した人の氏名・電話番号を、このとき読んだ内容で写す（U1 の決まり 4.6）。受付日時は今、状態は受注済、出荷日は届け日の前日。1 件の保存で、受注と構成の行をまとめて保存し、途中で失敗したらどちらも残さない（NFR8）
    violation: 5〜7 の断りは、何も保存しない。画面は、販売停止なら「この花束は、販売を停止しました。」と「花束を選び直す」、範囲の外なら選べる最短または最長の日と「届け日を選び直す」を出す。ほかの入力は残す
    source: FR4.10, AC2.5.3, AC2.5.4
  - id: BR18.4
    statement: 断られた確定は、確定用の番号を使い切らない
    category: policy
    applies_to: [OrderSubmission]
    trigger: BR18.3 の 3、5、6、7 で断られたとき
    logic: 番号は、受注を作れたときにだけ使い切る。断られたときは、同じ番号で、直してからもう一度確定できる。受注を作れなかったとき、注文番号は欠番になってもよい（U1 の決まり 4.7）
    violation: なし
    source: contract-summary C4
  - id: BR18.5
    statement: 花材が足りない見込みでも、注文を受け付ける
    category: policy
    applies_to: [Order]
    trigger: S-02b の「この内容で注文する」
    logic: 在庫と入荷予定を見ない。足りるかどうかで、受注を断らない
    violation: なし
    source: FR4.5, AC2.5.5
  - id: BR18.6
    statement: 確認の画面から入力に戻っても、入れた内容をすべて残す
    category: policy
    applies_to: [Order]
    trigger: S-02b の「入力に戻る」
    logic: 花束、届け日、届け先の 3 つの欄、お届けメッセージを、入れたとおりに S-02a へ戻す。戻すときに、入力を調べ直さない。再び「確認へ進む」を選ぶと、確認の画面を開き直し、新しい確定用の番号を発行する
    violation: なし
    source: FR4.6, AC2.5.6
  - id: BR18.7
    statement: 完了の画面からブラウザーの「戻る」で、確認の画面に戻さない
    category: policy
    applies_to: [Order]
    trigger: S-02c を開いた後の「戻る」、S-02c の再読み込み
    logic: 確定の結果の画面は、注文番号のアドレスにし、確定の送信を繰り返さない形で開く。「戻る」と再読み込みでは、同じ完了の画面（BR23.1 の内容を含む）を出す
    violation: なし
    source: interaction-spec（S-02c、補足）, FR4.7

  - id: BR19.1
    statement: 受注の一覧は、出荷日の早い順、同じ日は注文番号の順に並べる
    category: policy
    applies_to: [Order]
    trigger: S-03 を開く
    logic: 各行に、注文番号、受付方法（WEB または 電話）、得意先の氏名、花束の名前、届け先の氏名、出荷日、届け日、状態を出す。取り消した受注も、同じ並びで出す。得意先の氏名は、受注に写した注文した人の氏名を出す。改める：U1 の決まり 4.9 の「注文番号の順」
    violation: なし
    source: FR5.1, AC3.1.1, AC3.1.4
  - id: BR19.2
    statement: 届け日、出荷日、状態で絞り込む
    category: policy
    applies_to: [Order]
    trigger: S-03 の「絞り込む」、条件の付いたアドレス
    logic: 3 つの条件は、どれも空にできる。日付は 1 日だけを指定する（期間は作らない）。状態は受注済と取消のどちらかを選ぶ。複数を指定したら、すべてに合う受注だけを出す。IF 日付の形が違う、または知らない状態 THEN 一覧を出さず、その条件の欄に理由を出す。条件は、アドレスに日付と状態の値だけで残し、個人情報を入れない
    violation: INVALID_INPUT（条件の名前に FORMAT）。何も読まない
    source: FR5.2, AC3.1.2, AC3.1.5, NFR6
  - id: BR19.3
    statement: 一覧は 50 件ずつのページに分ける
    category: policy
    applies_to: [Order]
    trigger: S-03 を開く、「前へ」「次へ」
    logic: 条件に合う受注を、BR19.1 の並びで 50 件ずつ出す。表の上に、全件数と「何件目から何件目」を出す。ページの番号は 1 から。IF 番号が数でない、または 1 より小さい THEN 1 ページ目を出す。IF 全ページ数より大きい THEN 最後のページを出す。S-11 から戻ると、同じ条件と同じページを開く。「前へ」「次へ」は、JavaScript が動かなくても使える
    violation: なし
    source: NFR1, Q1
  - id: BR19.4
    statement: 条件に合う受注がなければ、その旨を出す
    category: policy
    applies_to: [Order]
    trigger: S-03 を開く、「絞り込む」
    logic: IF 全件数が 0 THEN 表の代わりに「条件に合う受注はありません」と出す。件数を読み上げにも伝える
    violation: なし
    source: FR5.2, AC3.1.3

  - id: BR20.1
    statement: 受注の詳細に、届け先、メッセージ、受付日時、受付方法、注文したときの構成を出す
    category: policy
    applies_to: [Order]
    trigger: S-11 を開く
    logic: 届け先の氏名・住所・電話番号、お届けメッセージ、受付日時、受付方法（WEB または 電話）、注文したときの花束の名前・価格・構成、届け日、出荷日、状態を出す。IF メッセージがない THEN 「メッセージはありません」と出す。個人情報を消した項目は「消去済み」と出す。IF 受注がない THEN 「ページが見つかりません」を出す
    violation: 受注がなければ NOT_FOUND
    source: FR5.3, FR2.5, AC3.2.1, AC3.2.2, contract-summary C8
  - id: BR20.2
    statement: 取り消した受注の詳細に、取り消した日時とスタッフの名前を出す
    category: policy
    applies_to: [Order]
    trigger: S-11 を開く（状態が取消）
    logic: 取り消した日時と、取り消した時点のスタッフの氏名の写しを出す。取り消しのボタンは出さない
    violation: なし
    source: FR6.3, AC3.3.3

  - id: BR21.1
    statement: 受注は、出荷日の前日の終わりまで取り消せる
    category: constraint
    applies_to: [Order]
    trigger: S-11 の「この受注を取り消す」と、確認の小窓の「受注を取り消す」
    logic: IF 状態が受注済 かつ 今日 < 出荷日 THEN 取り消せる。今日が出荷日以降なら、取り消せない。日の区切りは日本時間の 0 時。S-11 は、取り消せないとき、ボタンの代わりに理由を出す。確定の操作のときに、もう一度確かめる（画面を開いている間に出荷日になっても通さない）
    violation: ALREADY_UPDATED（すでに取消。C0 の同時の更新の理由と同じ。先に見る）、または CANCEL_TOO_LATE（状態が受注済で、今日が出荷日以降。U4 で足す理由で、C0 の理由の一覧に足す）。何も変えない。「出荷日の前日までしか取り消せません」と出す
    source: FR6.1, AC3.3.1, AC3.3.2
  - id: BR21.2
    statement: 取り消すと、状態を取消にし、取り消した記録を残す。元には戻せない
    category: policy
    applies_to: [Order]
    trigger: 確認の小窓の「受注を取り消す」
    logic: 小窓は、注文番号、届け先、届け日を示してもう一度選ばせる（FR6.2）。取り消すと、状態を取消にし、取り消した日時、スタッフの番号、取り消した時点のスタッフの氏名の写しを 1 回の保存で書く。受注は一覧に残る。注文したときの内容は変えない。取消から受注済には戻せない。同じ画面に結果を出す
    violation: 保存に失敗したら failed（何も変えない）
    source: FR6.2, FR6.3, AC3.3.1
  - id: BR21.3
    statement: 同時に取り消しても、成功するのは 1 回だけ
    category: constraint
    applies_to: [Order]
    trigger: 2 人が同じ受注を取り消す。画面を開いている間にほかの人が取り消した
    logic: 取り消しの更新は、状態がまだ受注済のときだけ通る。後から届いた方は、何も変えず断る。画面は、ほかの人が取り消したことと、最新の状態（取り消した日時とスタッフの名前）を出す
    violation: ALREADY_UPDATED。何も変えない
    source: interaction-spec（S-11、補足）
  - id: BR21.4
    statement: 得意先は、受注を取り消せない
    category: authorization
    applies_to: [Order]
    trigger: 得意先のログインで、取り消しの入口を呼ぶ
    logic: 取り消す入口は、受注スタッフだけに許可する（BR23.3）。得意先向けの画面に、取り消す操作を置かない
    violation: STAFF_ONLY（得意先のとき）。何も変えない
    source: FR6.4, AC3.3.5

  - id: BR22.1
    statement: 出庫予定は、取り消していない受注を、単品ごと、出荷日ごとに合計する
    category: calculation
    applies_to: [Order]
    trigger: 契約 C5 の「出庫予定を読む」（U6 が使う。画面はない）
    logic: 指定した単品について、出荷日が from 以上 to 以下（両端を含む。from は今日より前でもよい）で、状態が受注済の受注を選ぶ。各受注に写した構成の、その単品の数量を、出荷日ごとに合計する。出庫のない日は行を返さない。出荷日の早い順に返す。個人情報を消した受注も数える。数量だけを返し、注文番号と得意先の情報は返さない。該当がなければ空の一覧
    violation: なし（C5 は断らない）
    source: FR9.3, FR6.3, C5, NFR7, AC3.3.4

  - id: BR23.1
    statement: 取り消した受注を得意先が開いたときは、取り消されたことを出す
    category: policy
    applies_to: [Order]
    trigger: S-02c を開く、「自分の注文を読む」（C4）
    logic: IF 状態が取消 THEN 「この注文は取り消されました。」と取り消した日を、注文の内容の上に出す。「注文を受け付けました」の表示と、取り消しの連絡ができる最後の日の案内は出さない。取り消したスタッフの名前と日時の時刻は出さない。戻り値に、状態と、取消のときの取り消した日を足す
    violation: なし
    source: FR4.8, FR6.3, Q2
  - id: BR23.2
    statement: 得意先は、自分の注文だけを読める
    category: authorization
    applies_to: [Order]
    trigger: 「自分の注文を読む」
    logic: U1 の決まり 5.4 のとおり。受注がない、またはほかの得意先の受注なら、どちらも同じ理由で断る。取り消した受注でも同じ
    violation: NOT_FOUND。画面は「ページが見つかりません」と、商品一覧へのリンクを出す
    source: FR10.3, NFR5, AC5.2.4
  - id: BR23.3
    statement: U4 で足す入口の許可の行を、許可の表に足す
    category: authorization
    applies_to: [Order]
    trigger: U4 で足す入口と画面
    logic: 選べる届け日を読む、確定用の番号を発行する、WEB の注文を確定する、自分の注文を読む：得意先だけ。受注の一覧、詳細、取り消し：受注スタッフだけ。出庫予定を読む：画面から呼べない部品どうしの入口で、StockProjection だけが使う。確かめ方と断ったときの行き先は、U1 の決まり 5.1 と U2 の決まり 12.2、12.4 のとおり。対象があるかどうかより先に、役割を確かめる。メニューの「受注」は、受注スタッフだけに出す
    violation: NOT_LOGGED_IN、SESSION_EXPIRED、STAFF_ONLY、CUSTOMER_ONLY、ROLE_MISSING のどれか。何も読み書きしない
    source: FR10.1, FR10.2, NFR5, AC5.2.1, AC5.2.2, AC5.2.3
```

## 決まりのまとめ

| 組 | 内容 | ID |
| :--- | :--- | :--- |
| BR17 | 届け日の範囲と注文の入力 | BR17.1〜BR17.5 |
| BR18 | 確定、二重の注文の防止、確認と完了の画面 | BR18.1〜BR18.7 |
| BR19 | 受注の一覧（並び、絞り込み、ページ） | BR19.1〜BR19.4 |
| BR20 | 受注の詳細 | BR20.1、BR20.2 |
| BR21 | 受注の取り消し | BR21.1〜BR21.4 |
| BR22 | 出庫予定の集計 | BR22.1 |
| BR23 | 得意先の注文の表示、許可 | BR23.1〜BR23.3 |

## 改める U1 の決まり

| U1 の決まり | U4 での扱い |
| :--- | :--- |
| 4.4（本人に発行した番号でだけ確定できる） | 先に、同じ番号の受注があるかを見る（BR18.2）。期限を足す（BR18.1） |
| 4.5（確定すると受注を 1 件作る） | 確かめ直しの順を決める（BR18.3） |
| 4.9（受注一覧の並びは注文番号の順） | 出荷日の早い順、同じ日は注文番号の順にする（BR19.1）。ページに分ける（BR19.3） |

## 決まりの置き場

- 届け日の範囲、入力の検査、受付方法で変わらない確定の決まり（BR17、BR18.3、BR18.4、BR18.5）は、WEB の注文（U4）と電話注文（U8）で共有します。入口の違いは、受付方法と注文した人の取得だけです（契約 C4）。
- 出庫予定（BR22.1）は、データベースだけに触れる、単純な集計です。計算の本体は U6 が持ちます。

## Sources

- `construction/u1-walking-skeleton/functional-design/rules.md`、`construction/u2-accounts/functional-design/rules.md`、`construction/u3-catalog/functional-design/rules.md`
- `inception/requirements-analysis/requirements.md`（FR4〜FR6、FR9.3、FR10、NFR1、NFR5、NFR6、NFR7、NFR8）
- `inception/contract-design/contract-summary.md`（C0、C3、C4、C5、C8）
- `inception/refined-mockups/interaction-spec.md`、`inception/refined-mockups/mockups.md`
- `functional-design-questions.md`（Q1、Q2）
