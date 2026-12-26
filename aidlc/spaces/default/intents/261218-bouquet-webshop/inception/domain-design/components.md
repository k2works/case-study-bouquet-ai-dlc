# 部品の設計（Components）- フレール・メモワール WEB ショップ

最初のバージョンで作る部品と、それぞれが持つデータです。いくつのプログラムに分けて動かすかは Units Generation で、使う技術は構築のステージで決めます。大きな判断の理由は `decisions.md` にあります。

出典：`requirements.md`（FR・NFR）、`stories.md`（US・AC）、`domain-design-questions.md`（Qn）、`mockups.md`（S-nn）、`team-practices.md`。今あるのは文書と道具だけなので（codekb の `architecture.md`・`component-inventory.md`）、すべて新しく作ります。**補足** は、設計で補った決まりです。

## 部品の名前

| 名前 | 日本語 |
| :--- | :--- |
| Catalog | 商品 |
| Ordering | 受注 |
| Inventory | 在庫 |
| StockProjection | 在庫推移 |
| Accounts | アカウント |
| StorefrontUI | 得意先向けの画面 |
| StaffConsoleUI | スタッフ向けの画面 |
| OperationsTools | 手順書で使う道具 |

## 部品の一覧（機械が読む形）

```yaml
components:
  - name: Catalog
    summary: 単品と花束を登録し、花材の日数の決まりを答える
    behaviour: >
      単品名は前後の空白を除いて重複を許さない。品質維持日数と購入単位は 1 以上、リードタイムは 0 以上の整数。
      花束は単品 1 種類以上、同じ単品は 1 行、数量と価格は 1 以上の整数。花束の名前も、単品名と同じ比べ方で重複を許さない。販売中と販売停止を切り替える。
      単品と花束は更新の回数を持ち、画面を開いた後にほかの人が保存していれば、上書きせずに断る。
      単品の削除はできない。単品から「使える最後の日」（入荷日 + 品質維持日数）と
      「発注した場合の入荷日」（発注日 + リードタイム）を求める。
      登録と修正は、単品は仕入スタッフ、花束はフローリストだけに許す。販売中の花束は誰でも読める。
    responsibilities:
      - 単品の登録と修正
      - 花束の登録、修正、販売状態の切り替え
      - 使える最後の日と、発注した場合の入荷日の計算
    depends_on:
      - component: Accounts
        interaction: 操作者と役割を確かめる
        style: sync
    dependents:
      - component: Ordering
        interaction: 花束の名前・価格・構成・販売状態と、発注した場合の入荷日を読む
      - component: Inventory
        interaction: 単品があることを確かめ、使える最後の日を求める
      - component: StockProjection
        interaction: 購入単位、リードタイム、使える最後の日、発注した場合の入荷日を読む
      - component: StorefrontUI
        interaction: 販売中の花束を読む
      - component: StaffConsoleUI
        interaction: 単品と花束を登録・修正し、一覧を読む
    external_dependencies:
      - name: データの保存先（種類も製品も未定）
        kind: database
        purpose: 単品と花束の保存
    entities:
      - name: Item
        identifier: itemId
        attributes: [name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierName, revision]
      - name: Bouquet
        identifier: bouquetId
        attributes: [name, price, saleStatus, composition, revision]

  - name: Ordering
    summary: 注文を受け付け、受注の確認と取り消しを行う
    behaviour: >
      1 回の注文は花束 1 つ、届け先 1 つ。届け日は、最短が「今日 + 最も長いリードタイム + 1 日」、最長が今日から 90 日後。
      出荷日は届け日の前日。確定のときに、届け日の範囲と販売状態をもう一度確かめる。
      確認画面を開くときに、確定用の番号（submissionKey）を発行する。同じ番号での 2 回目以降の確定は受注を作らず、最初の受注の注文番号を返す。花束の名前・価格・構成と、注文した人の氏名・電話番号は、
      注文したときの内容を受注に写す。花材が足りない見込みでも受け付ける。
      取り消しは、状態が受注済で、出荷日の前日までのときだけできる。すでに取り消されていれば、最初の記録を変えずに理由を返す。取り消しは元に戻せない。
      一覧、詳細、取り消し、代行登録は受注スタッフだけ、WEB の注文はログインした得意先本人だけに許す。
      出庫予定は、単品、開始日、終了日を受け取り、取り消していない受注だけを、写した構成から出荷日ごとに集計する。開始日は今日より前のことがある。個人情報は返さない。
    responsibilities:
      - 選べる届け日の範囲の計算
      - WEB の注文と電話注文の受け付け
      - 受注の一覧、詳細、取り消し
      - 単品ごと、出荷日ごとの出庫予定の集計
      - 受注に残る個人情報の消去
    depends_on:
      - component: Catalog
        interaction: 花束の名前・価格・構成・販売状態と、発注した場合の入荷日を読む
        style: sync
      - component: Accounts
        interaction: 操作者と役割を確かめ、注文する得意先の氏名と電話番号を読む
        style: sync
    dependents:
      - component: StockProjection
        interaction: 単品ごと、出荷日ごとの出庫予定を読む
      - component: StorefrontUI
        interaction: 選べる届け日を読み、注文を確定する
      - component: StaffConsoleUI
        interaction: 受注を探し、詳細を読み、取り消し、代行登録する
      - component: OperationsTools
        interaction: 受注に残る個人情報を消す
    external_dependencies:
      - name: データの保存先（種類も製品も未定）
        kind: database
        purpose: 受注の保存
    entities:
      - name: Order
        identifier: orderNumber
        attributes: [channel, status, receivedAt, submissionKey, customerId, ordererName, ordererPhone, bouquetId, bouquetName, price, composition, deliveryDate, shippingDate, recipientName, recipientAddress, recipientPhone, message, cancelledAt, cancelledByStaffId, cancelledByName]
        references:
          - entity: Customer
            owned_by: Accounts
            relationship: WEB の受注は、注文した得意先 1 人を指す。電話の受注は指さない
          - entity: Bouquet
            owned_by: Catalog
            relationship: 受注は、元になった花束 1 つを指す。名前・価格・構成は写しを使う
          - entity: Item
            owned_by: Catalog
            relationship: 写した構成の各行は、単品 1 つを指す
          - entity: StaffMember
            owned_by: Accounts
            relationship: 取り消した受注は、操作したスタッフ 1 人を指す
          - entity: OrderSubmission
            owned_by: Ordering
            relationship: 受注は、確定に使った番号の発行の記録 1 つを指す
      - name: OrderSubmission
        identifier: submissionKey
        attributes: [operatorKind, operatorId, issuedAt]
        references:
          - entity: Customer
            owned_by: Accounts
            relationship: WEB の注文のための番号は、発行した得意先 1 人を指す
          - entity: StaffMember
            owned_by: Accounts
            relationship: 電話注文のための番号は、発行した受注スタッフ 1 人を指す

  - name: Inventory
    summary: 単品ごとに、数えた在庫と入荷予定を持つ
    behaviour: >
      数えた在庫は、数えた日と、入荷日ごとの数量で持つ。保存すると、その単品の前の在庫をすべて置き換える。
      数量は 0 以上、入荷日は数えた日より前、数えた日は今日まで。使える最後の日を過ぎた在庫は受け付けない。
      入荷予定は、今日以降の日付と 1 以上の数量で入れ、修正と削除ができる。
      1 つの単品の在庫と入荷予定は、まとめて保存し、版の番号で先の更新を見つけて上書きを防ぐ。
      書き込みは仕入スタッフだけに許す。
    responsibilities:
      - 数えた在庫の置き換え
      - 入荷予定の登録、修正、削除
      - 同時の更新の検出
      - 最後に更新した日時とスタッフの記録
    depends_on:
      - component: Catalog
        interaction: 単品があることを確かめ、使える最後の日を求める
        style: sync
      - component: Accounts
        interaction: 操作者と役割を確かめる
        style: sync
    dependents:
      - component: StockProjection
        interaction: 数えた日、入荷日ごとの在庫、入荷予定を読む
      - component: StaffConsoleUI
        interaction: 在庫と入荷予定を読み、保存する
    external_dependencies:
      - name: データの保存先（種類も製品も未定）
        kind: database
        purpose: 在庫と入荷予定の保存
    entities:
      - name: ItemStock
        identifier: itemId
        attributes: [countedOn, lots, updatedAt, updatedByStaffId, updatedByName, version]
        references:
          - entity: Item
            owned_by: Catalog
            relationship: 単品 1 つにつき、在庫の記録は 1 つまで
          - entity: StaffMember
            owned_by: Accounts
            relationship: 最後に更新したスタッフ 1 人を指す
      - name: ExpectedArrival
        identifier: arrivalId
        attributes: [itemId, arrivesOn, quantity]
        references:
          - entity: Item
            owned_by: Catalog
            relationship: 入荷予定は、単品 1 つを指す

  - name: StockProjection
    summary: 単品ごとに、今日から 14 日分の在庫予定数を計算する
    behaviour: >
      最後に数えた日から 1 日ずつ計算する。在庫予定数 = 前日の在庫予定数 + 入荷予定 − 出庫予定 − 廃棄予定。
      使える最後の日が近いものから順に使い、その日の終わりに残った分を廃棄予定とする。
      足りない分はマイナスで翌日に持ち越し、次の入荷をまず充てる。数えた日より前の入荷予定は入れない。
      一度も数えていない単品は、計算せずにそのことを返す。結果は保存しない。
      計算そのものは、渡された値だけで決まり、ほかの部品やデータベースに触れない形にする。
      読み取りは仕入スタッフと受注スタッフに許す。
    responsibilities:
      - 日別の入荷予定、出庫予定、廃棄予定、在庫予定数の計算
      - 不足と廃棄の日と数量の判定
      - 発注の判断に使う情報（購入単位、リードタイム、今日発注した場合の入荷日）の提示
    depends_on:
      - component: Catalog
        interaction: 購入単位、リードタイム、使える最後の日、発注した場合の入荷日を読む
        style: sync
      - component: Inventory
        interaction: 数えた日、入荷日ごとの在庫、入荷予定を読む
        style: sync
      - component: Ordering
        interaction: 単品ごと、出荷日ごとの出庫予定を読む
        style: sync
      - component: Accounts
        interaction: 操作者と役割を確かめる
        style: sync
    dependents:
      - component: StaffConsoleUI
        interaction: 在庫推移を読む
    entities: []

  - name: Accounts
    summary: 得意先とスタッフのアカウント、ログイン、役割を受け持つ
    behaviour: >
      メールアドレスは大文字と小文字を区別せず、得意先どうし、スタッフどうしで重複を許さない。
      パスワードは 12 文字以上で、元に戻せない形で保存する。続けて 5 回失敗したら 15 分間受け付けず、成功で回数を 0 に戻す。
      失敗の理由は、どちらの誤りかを示さない。最後の操作から 2 時間でログインを切り、切れる前なら延ばせる。
      ログインの状態の番号を受け取り、確かめた操作者（種類、ID、名前、役割）を返す。業務の部品は、画面が名乗る操作者を使わず、必ずここに確かめる。
      停止したスタッフは、次の操作から使えない。得意先のログインではスタッフの操作者にならない。
    responsibilities:
      - 得意先の会員登録
      - 得意先とスタッフのログイン、ログアウト、期限の管理
      - 操作者と役割の確認
      - スタッフのアカウントの追加と停止、パスワードの再設定
      - 会員の個人情報の消去
    depends_on: []
    dependents:
      - component: Catalog
        interaction: 操作者と役割を確かめる
      - component: Ordering
        interaction: 操作者と役割を確かめ、注文する得意先の氏名と電話番号を読む
      - component: Inventory
        interaction: 操作者と役割を確かめる
      - component: StockProjection
        interaction: 操作者と役割を確かめる
      - component: StorefrontUI
        interaction: 会員登録、ログイン、ログアウト、期限の延長をし、操作者を確かめる
      - component: StaffConsoleUI
        interaction: ログイン、ログアウト、期限の延長をし、操作者と役割を確かめる
      - component: OperationsTools
        interaction: スタッフを追加・停止し、パスワードを再設定し、会員の個人情報を消す
    external_dependencies:
      - name: データの保存先（種類も製品も未定）
        kind: database
        purpose: アカウントとログインの状態の保存
    entities:
      - name: Customer
        identifier: customerId
        attributes: [name, email, phone, passwordHash, erasedAt]
      - name: StaffMember
        identifier: staffId
        attributes: [name, email, roles, active, passwordHash]
      - name: LoginSession
        identifier: sessionId
        attributes: [accountKind, accountId, lastActivityAt]
      - name: LoginFailure
        identifier: [accountKind, emailKey]
        attributes: [failedCount, lastFailedAt, lockedUntil]

  - name: StorefrontUI
    summary: 得意先が花束を選び、会員登録をして注文する画面
    behaviour: >
      S-01、S-02、S-08、S-09 を表示する。入力の検査は使いやすさのためだけに行い、決まりは業務の部品が守る。
      幅 375 px 以上で使える。支払いの説明を出し、カード番号の入力欄は置かない。
    responsibilities:
      - 商品一覧、会員登録、ログイン、注文の画面
      - ログインした後に、選んだ花束の注文へ戻すこと
    depends_on:
      - component: Catalog
        interaction: 販売中の花束を読む
        style: sync
      - component: Ordering
        interaction: 選べる届け日を読み、注文を確定する
        style: sync
      - component: Accounts
        interaction: 会員登録、ログイン、ログアウト、期限の延長をし、操作者を確かめる
        style: sync
    dependents: []
    entities: []

  - name: StaffConsoleUI
    summary: スタッフが、役割に応じて受注、商品、在庫、在庫推移を扱う画面
    behaviour: >
      S-03〜S-07、S-10〜S-13 を表示する。メニューとボタンは、操作者の役割で使えるものだけを出す。
      出し分けは使いやすさのためで、許可の判断は業務の部品が行う。幅 1280 px 以上で使える。
      在庫推移のグラフは、表と同じ値から描く。
    responsibilities:
      - スタッフ向けの画面とメニュー
      - 役割による表示の出し分け
    depends_on:
      - component: Catalog
        interaction: 単品と花束を登録・修正し、一覧を読む
        style: sync
      - component: Ordering
        interaction: 受注を探し、詳細を読み、取り消し、代行登録する
        style: sync
      - component: Inventory
        interaction: 在庫と入荷予定を読み、保存する
        style: sync
      - component: StockProjection
        interaction: 在庫推移を読む
        style: sync
      - component: Accounts
        interaction: ログイン、ログアウト、期限の延長をし、操作者と役割を確かめる
        style: sync
    dependents: []
    entities: []

  - name: OperationsTools
    summary: 画面のない操作を、手順書から行うための小さなコマンド
    behaviour: >
      データベースを直接書き換えず、Accounts と Ordering の、道具だけが使える入口から操作する。この入口は画面から呼べない。
      個人情報の消去は、会員と、その会員のすべての受注から消す。電話注文の人と、届け先になった人は、注文番号を指定して、その受注から消す。お届けメッセージは、届け先の情報と一緒に消す。
      出荷日を過ぎていない「受注済」の受注があるときは、消さずにその受注を示す。
      パスワードや消した個人情報を、画面の出力やログに残さない。途中で失敗しても、もう一度実行すれば最後まで終わる。
    responsibilities:
      - スタッフのアカウントの追加と停止
      - 得意先とスタッフのパスワードの再設定
      - 個人情報の消去と、残っていないことの確認
    depends_on:
      - component: Accounts
        interaction: スタッフを追加・停止し、パスワードを再設定し、会員の個人情報を消す
        style: sync
      - component: Ordering
        interaction: 受注に残る個人情報を消す
        style: sync
    dependents: []
    entities: []
```

## Component Diagram

```mermaid
graph TD
  StorefrontUI["StorefrontUI<br/>得意先向けの画面"]
  StaffConsoleUI["StaffConsoleUI<br/>スタッフ向けの画面"]
  OperationsTools["OperationsTools<br/>手順書で使う道具"]
  StockProjection["StockProjection<br/>在庫推移"]
  Ordering["Ordering<br/>受注"]
  Inventory["Inventory<br/>在庫"]
  Catalog["Catalog<br/>商品"]
  Accounts["Accounts<br/>アカウント"]
  StorefrontUI -->|販売中の花束| Catalog
  StorefrontUI -->|注文| Ordering
  StorefrontUI -->|会員登録とログイン| Accounts
  StaffConsoleUI -->|単品と花束の登録| Catalog
  StaffConsoleUI -->|受注の確認と取り消し| Ordering
  StaffConsoleUI -->|在庫の入力| Inventory
  StaffConsoleUI -->|在庫推移の表示| StockProjection
  StaffConsoleUI -->|ログインと役割| Accounts
  OperationsTools -->|アカウントの操作と消去| Accounts
  OperationsTools -->|受注の個人情報の消去| Ordering
  StockProjection -->|単品の日数の決まり| Catalog
  StockProjection -->|在庫と入荷予定| Inventory
  StockProjection -->|出庫予定| Ordering
  Ordering -->|花束の内容と入荷日| Catalog
  Ordering -->|操作者、注文した人の氏名と電話番号| Accounts
  Catalog -->|操作者| Accounts
  Inventory -->|操作者| Accounts
  StockProjection -->|操作者| Accounts
  Inventory -->|使える最後の日| Catalog
```

文章での説明：画面と道具がいちばん上にあり、業務の部品を呼び出します。在庫推移は商品、在庫、受注を読み、受注と在庫は商品を読みます。業務の部品は、どれもアカウントに操作者を確かめます。アカウントは、ほかの部品を呼び出しません。呼び出しが輪になる所はありません。

## Component Summary

| Component | Purpose | Depends On | Dependents | Entities Owned |
| :--- | :--- | :--- | :--- | :--- |
| Catalog | 単品と花束の登録、日数の決まり | Accounts | Ordering、Inventory、StockProjection、StorefrontUI、StaffConsoleUI | Item、Bouquet |
| Ordering | 注文の受け付け、確認、取り消し | Catalog、Accounts | StockProjection、StorefrontUI、StaffConsoleUI、OperationsTools | Order、OrderSubmission |
| Inventory | 数えた在庫と入荷予定 | Catalog、Accounts | StockProjection、StaffConsoleUI | ItemStock、ExpectedArrival |
| StockProjection | 在庫推移の計算 | Catalog、Inventory、Ordering、Accounts | StaffConsoleUI | なし |
| Accounts | アカウント、ログイン、役割 | なし | Catalog、Ordering、Inventory、StockProjection、StorefrontUI、StaffConsoleUI、OperationsTools | Customer、StaffMember、LoginSession、LoginFailure |
| StorefrontUI | 得意先向けの画面 | Catalog、Ordering、Accounts | なし | なし |
| StaffConsoleUI | スタッフ向けの画面 | Catalog、Ordering、Inventory、StockProjection、Accounts | なし | なし |
| OperationsTools | 手順書で使うコマンド | Accounts、Ordering | なし | なし |

## 許可の表

### 画面から使う入口

どの入口も、Accounts で操作者を確かめてから、次の表で判断します。表にない操作は断ります（NFR5、FR10.1）。

| 部品 | 操作 | 使える人 |
| :--- | :--- | :--- |
| Catalog | 販売中の花束を読む | 誰でも（ログインなしも） |
| Catalog | 単品の一覧を読む | 仕入スタッフ、受注スタッフ（在庫推移の単品を選ぶため）、フローリスト（花束に使う単品を選ぶため） |
| Catalog | 単品の登録・修正 | 仕入スタッフ |
| Catalog | 販売停止も含む花束の一覧、花束の登録・修正 | フローリスト |
| Ordering | 選べる届け日を読む、確定用の番号を発行する、WEB の注文を確定する | 得意先 |
| Ordering | 自分の注文を読む | 得意先（自分の注文だけ） |
| Ordering | 電話注文用に、確定用の番号を発行する、代行登録する（販売中の花束を選ぶ読み取りは、上の Catalog の行を使う） | 受注スタッフ |
| Ordering | 受注の一覧、詳細、取り消し | 受注スタッフ |
| Inventory | 在庫と入荷予定を読む、保存する | 仕入スタッフ |
| StockProjection | 在庫推移を読む | 仕入スタッフ、受注スタッフ |
| Accounts | 会員登録、ログイン | 誰でも |
| Accounts | ログアウト、期限を読む、期限の延長、自分の種類・名前・役割を読む | ログインしている本人 |

### 部品どうしの入口

呼び出した部品が、画面からの入口で許可を確かめ終えているので、ここでは役割をもう一度確かめません。画面からは呼べず、必要な値だけを返します。

| 呼ぶ部品 | 呼ばれる部品 | 返すもの | 個人情報 |
| :--- | :--- | :--- | :--- |
| Ordering | Catalog | 花束の名前・価格・構成・販売状態（販売停止も含む）、発注した場合の入荷日 | なし |
| Ordering | Accounts | 操作者本人の氏名と電話番号だけ | あり（受注に写すため） |
| Inventory | Catalog | 単品の有無、使える最後の日 | なし |
| StockProjection | Catalog | 購入単位、リードタイム、使える最後の日、発注した場合の入荷日 | なし |
| StockProjection | Inventory | 数えた日、入荷日ごとの在庫、入荷予定 | なし |
| StockProjection | Ordering | 単品ごと、出荷日ごとの出庫予定の本数 | なし |
| OperationsTools | Accounts、Ordering | 操作の結果。この入口は、動かしている機械に入れる人だけが使える | 結果の出力に残さない |

## Entity Ownership

| Entity | 日本語 | Owning Component | Identifier | Attributes | References |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Item | 単品 | Catalog | itemId | 名前、品質維持日数、購入単位、リードタイム、仕入先名、更新の回数 | なし |
| Bouquet | 花束 | Catalog | bouquetId | 名前、価格、販売状態、構成（単品と数量）、更新の回数 | なし（構成の単品は同じ部品の中） |
| Order | 受注 | Ordering | orderNumber | 受付方法、状態、受付日時、二重の確定を防ぐ番号、注文した人、花束の写し、届け日、出荷日、届け先、メッセージ、取り消しの記録 | Customer、Bouquet、Item、StaffMember、OrderSubmission |
| OrderSubmission | 確定用の番号の発行の記録 | Ordering | submissionKey | 発行した相手の種類と ID、発行した日時 | Customer、StaffMember |
| ItemStock | 単品の在庫 | Inventory | itemId | 数えた日、入荷日ごとの数量、更新の記録、版の番号 | Item、StaffMember |
| ExpectedArrival | 入荷予定 | Inventory | arrivalId | 単品、入荷する日、数量 | Item |
| Customer | 得意先 | Accounts | customerId | 氏名、メールアドレス、電話番号、パスワードの保存用の値、消去した日時 | なし |
| StaffMember | スタッフ | Accounts | staffId | 氏名、メールアドレス、役割、有効かどうか、パスワードの保存用の値 | なし |
| LoginSession | ログインの状態 | Accounts | sessionId | アカウントの種類と ID、最後の操作の日時 | なし（アカウントは同じ部品の中） |
| LoginFailure | ログインの失敗の記録 | Accounts | accountKind と emailKey の組 | 続けて失敗した回数、最後の失敗の日時、停止の期限 | なし（登録のないメールアドレスでも作る） |

- OrderSubmission は、U1 の機能設計（Q1）で足した。期限は発行から 24 時間で、個人情報は持たない。
- LoginFailure は、U2 の機能設計（Q1）で足した。得意先とスタッフに置く予定だった失敗の回数と停止の期限を、ここへ移した。emailKey は、メールアドレスを元の文字に戻しにくい値に変えたもの。
- ItemStock の版の番号は、同じ単品の入荷予定の更新も見張ります。在庫と入荷予定は、同じ画面でまとめて保存するためです（S-06、FR8.6）。
- 一度も数えていない単品に入荷予定だけを入れたときは、数えた日が空の ItemStock ができます。数えた日が空なら「在庫を一度も入れていない」とみなします（FR9.8、補足）。

## External Dependencies

| Component | Dependency | Kind | Purpose |
| :--- | :--- | :--- | :--- |
| Catalog | データの保存先（種類も製品も未定） | database | 単品と花束の保存 |
| Ordering | データの保存先（種類も製品も未定） | database | 受注の保存 |
| Inventory | データの保存先（種類も製品も未定） | database | 在庫と入荷予定の保存 |
| Accounts | データの保存先（種類も製品も未定） | database | アカウントとログインの状態の保存 |

保存先の種類は、構築のステージで決めます。必要なのは、1 つの操作をまとめて保存できること（NFR8）と、版の番号で先の更新を見つけられること（FR8.6）です。

つなぐ外部のサービスはありません。決済、メールの送信、仕入先への発注は、このシステムの外で行います（要件の制約）。

## Rationale

| 部品 | 分ける理由 |
| :--- | :--- |
| Catalog | 季節や仕入れの条件で変わる。受注より先に存在し、ほかの部品が共通に使う日数の決まりを持つ |
| Ordering | 受け付けてから取り消しまでの状態の移り変わりがあり、注文したときの内容を守り続ける |
| Inventory | 毎朝、人が数えて置き換えるデータで、受注とは変わる時期も変える人も違う |
| StockProjection | データを持たず、計算だけを行う。いちばん複雑な決まりなので、単独で確かめられるようにする（Q1） |
| Accounts | 個人情報とログインの安全を 1 か所で守る（Q2） |
| StorefrontUI・StaffConsoleUI | 使う人、機器、ログインの入口が違う（Q6） |
| OperationsTools | 画面を作らない操作にも、画面と同じ決まりを守らせる（Q5） |

**Alternatives Rejected**：在庫推移を在庫に含める案、アカウントを得意先用とスタッフ用に分ける案、画面を 1 つにまとめる案は採りませんでした。理由は `decisions.md` の ADR-001、ADR-002、ADR-007 にあります。

## Assumptions & Open Questions

- 未確定：会員の個人情報の消去は、Accounts と Ordering の 2 つの部品にまたがる。1 回の保存でまとめて行うか（NFR8）、順番に行って失敗したらやり直すかは、動かし方が決まる Contract Design で決める。
