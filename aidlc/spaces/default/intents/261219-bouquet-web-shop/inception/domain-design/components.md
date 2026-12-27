# 部品の一覧

前提とした文書: `requirements.md`（要件。FR と NFR の番号）、`stories.md`（利用者の物語。US 番号）、`mockups.md`（画面案。C と S の番号）、`team-practices.md`（開発の進め方）。Q 番号は `domain-design-questions.md` の回答、ADR 番号は `decisions.md` を指す。

作るソフトウェアを 9 つの部品に分ける。業務の部品が 7 つ、画面の部品が 2 つである。ここで決めるのは、部品の役目、持つ情報、呼び出しの向きまでである。項目の型と値の範囲は機能の設計で、動かす単位の分け方は次の段階で、使う技術はその後で決める。

| 部品の名前 | 日本語の呼び名 |
|---|---|
| Catalog | 基本情報 |
| Accounts | 利用者とログイン |
| StockPlanning | 在庫計画 |
| Purchasing | 発注と入荷 |
| Ordering | 受注 |
| OperationLog | 操作の記録 |
| PrivacyProtection | 個人情報の保護 |
| CustomerWeb | 得意先向けの画面 |
| StaffWeb | 社内向けの画面 |

## 機械が読む一覧

```yaml
components:
  - name: Catalog
    summary: 仕入先、単品、商品、店の連絡先を登録し、使える状態かどうかを管理する
    behaviour: >
      単品コードと商品コードの重なりを拒む。品質維持可能日数と発注リードタイムは 0 以上、購入単位数と構成の本数は 1 以上だけを受け付ける。
      停止と停止の解除を扱う。停止していない単品が使う仕入先は停止できない。停止した商品と、停止した単品を使う商品は、注文できる商品に含めない。
      一度でも受注、発注、在庫、構成に使われたものは削除できず、停止だけができる。使われたことは、使った部品からの知らせで印を付ける。
      先にほかの人が変えていたら、上書きせずに知らせる。
    responsibilities:
      - 仕入先、単品、商品とその構成、店の連絡先の登録と変更
      - 停止、停止の解除、削除してよいかの判断
      - 注文できる商品の一覧
    depends_on:
      - component: OperationLog
        interaction: 登録、変更、停止、削除を記録する
        style: sync
    dependents:
      - component: StockPlanning
        interaction: 単品の品質維持可能日数と発注リードタイムを読み、使われた印を付ける
      - component: Purchasing
        interaction: 単品の仕入先、購入単位数、発注リードタイム、停止中かを読み、使われた印を付ける
      - component: Ordering
        interaction: 商品の名称、価格、構成、注文できるかを読み、使われた印を付ける
      - component: CustomerWeb
        interaction: 注文できる花束と店の連絡先を示す
      - component: StaffWeb
        interaction: 基本情報の登録、変更、停止、削除を行う
    external_dependencies:
      - name: 業務データの保管場所
        kind: database
        purpose: 基本情報を保存する
      - name: 写真の保管場所
        kind: object-store
        purpose: 商品の写真を保存する
    entities:
      - name: Supplier
        identifier: supplierId
        attributes: [supplierId, name, contact, isActive, isUsed, version]
      - name: Item
        identifier: itemCode
        attributes: [itemCode, name, supplierId, shelfLifeDays, leadTimeDays, purchaseUnit, isActive, isUsed, version]
      - name: Product
        identifier: productCode
        attributes: [productCode, name, description, photo, photoDescription, priceIncludingTax, recipe, isActive, isUsed, version]
      - name: ShopContact
        identifier: shopContactId
        attributes: [shopContactId, phoneNumber, receptionHours, version]

  - name: Accounts
    summary: 得意先と社内の担当者を登録し、ログインと権限を確かめる
    behaviour: >
      得意先はメールアドレス、担当者は担当者 ID で、別々にログインを確かめる。パスワードは 12 文字以上 64 文字以内とし、元に戻せない形で保存する。
      5 回続けて失敗したら 15 分間ログインできなくする。どちらが違うかは返さない。
      仮のパスワードは 24 時間で使えなくなり、それで入った人には新しいパスワードを決めることだけを許す。
      担当者の登録と停止、担当者の仮のパスワードの発行は、管理者だけに許す。最後の 1 人の管理者は停止できない。停止した担当者は次の操作から使えない。
      操作がない状態が、得意先は 60 分、社内は 8 時間続いたらログインを終える。
      最初の管理者は、導入の手順から 1 人だけ作れる。
      使える得意先どうしでメールアドレスの重なりを拒み、担当者 ID の重なりも拒む。個人を特定できない形にした得意先のアドレスは残らないため、同じアドレスで新しく登録でき、過去の受注とは結び付かない。
      得意先の番号は連番にせず、重ならない長い無作為の番号にする。連番は、控えから戻すと巻き戻って使い回される。使い回すと、控えの外に残した求めが、別の人の情報を消してしまうためである。
      仕組み全体の「休止中」の状態を持つ。休止中は、得意先も担当者も、ログインと、ログイン済みの人の操作をすべて拒む。始めることと終えることは、PrivacyProtection だけに許す。
    responsibilities:
      - 得意先と担当者の登録
      - ログイン、ログインの期限、失敗の回数、仮のパスワード
      - 仕組み全体が使える状態か、休止中かの管理
      - 操作する人が誰で、何を許されているかの確認
      - 指示を受けて、得意先の登録情報を個人を特定できない形にすること
    depends_on:
      - component: OperationLog
        interaction: 担当者の登録、停止、仮のパスワードの発行を記録する。パスワードは渡さない
        style: sync
    dependents:
      - component: Ordering
        interaction: 受注を探すときに、得意先の氏名を読む。注文のときに、使える得意先かを確かめる
      - component: PrivacyProtection
        interaction: 得意先をログインできない状態にし、登録情報を個人を特定できない形にする。控えから戻した後に、仕組み全体の休止を始め、終える
      - component: CustomerWeb
        interaction: 得意先の登録、ログイン、操作する人の確認を行う
      - component: StaffWeb
        interaction: 担当者のログイン、権限の確認、担当者の登録、仮のパスワードの発行を行う
    external_dependencies:
      - name: 業務データの保管場所
        kind: database
        purpose: 利用者とログインの状態を保存する
    entities:
      - name: Customer
        identifier: customerId
        attributes: [customerId, name, email, credential, failedCount, lockedUntil, isActive, anonymizedAt, version]
      - name: StaffMember
        identifier: staffId
        attributes: [staffId, name, isAdmin, credential, failedCount, lockedUntil, isActive, version]
      - name: LoginSession
        identifier: sessionId
        attributes: [sessionId, accountKind, accountId, startedAt, lastUsedAt]
      - name: ServiceState
        identifier: serviceStateId
        attributes: [serviceStateId, isSuspended, reason, changedAt]

  - name: StockPlanning
    summary: 実際の在庫と、これからの使用と入荷の予定を持ち、日別の在庫予定を計算して、受けられるかを判定する
    behaviour: >
      入荷分ごとに期限（入荷日 + 入荷したときの品質維持可能日数）を持ち、入荷日の古い順に使う。期限の日の作業の後に残った分を廃棄の見込みとする。
      出荷日が今日以降の使用予定と、予定日が今日以降の入荷予定だけを計算に含める。期限を過ぎた入荷分は使える在庫に数えない。
      不足ごとに、発注の最終日と、間に合うか、影響を受ける受注番号を示す。
      受けられるかの判定では、使用予定を加えて（変更なら今の分を外して）計算し直し、生じる不足と増える不足がすべて「今日 + 発注リードタイム」以降なら受ける。
      確定のときは、判定と使用予定の登録を 1 つの処理で行う。同じ単品への操作は順番に処理し、在庫を負にせず、同じ材料を重ねて使わない。
      廃棄と修正は、残りより多い本数を受け付けない。
    responsibilities:
      - 入荷分ごとの在庫と、その増減の記録（入荷、結束、廃棄、傷み、数え違い、使い始めの登録）
      - 使用予定と入荷予定の保持
      - 日別の在庫予定、廃棄の見込み、不足、発注の最終日の計算
      - 受けられるかの判定と、届けられる日、近い日の案内
      - 使う入荷分の割り当てと、結束のときの在庫の減少
      - 廃棄率の集計
    depends_on:
      - component: Catalog
        interaction: 単品の品質維持可能日数、発注リードタイム、名称を読み、使われた印を付ける
        style: sync
      - component: OperationLog
        interaction: 使い始めの在庫の登録、廃棄、在庫数の修正を記録する
        style: sync
    dependents:
      - component: Purchasing
        interaction: 入荷予定の登録、変更、取り消しと、入荷を届ける。変更の前に影響を試算する。停止中の単品に不足があるかを聞く
      - component: Ordering
        interaction: 受けられるかを判定し、使用予定を登録、変更、削除する。結束で在庫を減らす
      - component: StaffWeb
        interaction: 在庫予定、不足、期限、廃棄率を示し、使い始めの在庫、廃棄、在庫数の修正を受け付ける
    external_dependencies:
      - name: 業務データの保管場所
        kind: database
        purpose: 在庫と予定を保存する
    entities:
      - name: StockLot
        identifier: lotId
        attributes: [lotId, itemCode, arrivalDate, expiryDate, receivedQuantity, remainingQuantity, origin, purchaseNumber, version]
        references:
          - entity: Item
            owned_by: Catalog
            relationship: 入荷分は 1 つの単品のもの
          - entity: PurchaseOrder
            owned_by: Purchasing
            relationship: 発注から入荷した分は、その発注の番号だけを持つ。使い始めに登録した分は持たない
      - name: StockChange
        identifier: stockChangeId
        attributes: [stockChangeId, lotId, kind, quantity, quantityBefore, quantityAfter, businessDate, orderNumber, staffId, recordedAt]
        references:
          - entity: Order
            owned_by: Ordering
            relationship: 結束で減らしたときは、その受注の番号だけを持つ
          - entity: StaffMember
            owned_by: Accounts
            relationship: 記録した担当者の ID を持つ
      - name: PlannedUse
        identifier: plannedUseId
        attributes: [plannedUseId, orderNumber, itemCode, shipDate, quantity]
        references:
          - entity: Order
            owned_by: Ordering
            relationship: 受付済みの受注が使う単品ごとに 1 つ。受注の番号だけを持つ
          - entity: Item
            owned_by: Catalog
            relationship: 使用予定は 1 つの単品のもの
      - name: PlannedArrival
        identifier: purchaseNumber
        attributes: [purchaseNumber, itemCode, expectedArrivalDate, quantity]
        references:
          - entity: PurchaseOrder
            owned_by: Purchasing
            relationship: まだ入荷していない発注ごとに 1 つ。発注の番号だけを持つ
          - entity: Item
            owned_by: Catalog
            relationship: 入荷予定は 1 つの単品のもの

  - name: Purchasing
    summary: 仕入先への発注と、その入荷を記録する
    behaviour: >
      発注する本数を、必要な本数以上でいちばん小さい購入単位数の倍数にする。人が変えた本数も倍数だけを受け付ける。
      入荷予定日は「今日 + 発注リードタイム」以降だけを受け付ける。停止中の単品は、不足があるときだけ発注できる。
      予定日を過ぎても入荷が記録されていない発注を「未入荷」とする。未入荷の発注の予定日は、今日以降に変えられ、入荷待ちに戻る。
      入荷は 1 つの発注に 1 回で、今日以前の日だけを受け付け、予定との差を返す。入荷済みの発注は取り消しも変更もできない。
      発注しても仕入先には送らず、人が連絡することを返す。
      発注の状態と、在庫計画の入荷予定や入荷分は、1 つの処理で一緒に書き換える。
    responsibilities:
      - 発注の記録、一覧、取り消し
      - 入荷の記録と、予定との差
      - 入荷予定日の変更と、その前の影響の案内
      - 発注の前の、余りと廃棄の見込みの案内
    depends_on:
      - component: Catalog
        interaction: 単品の仕入先、購入単位数、発注リードタイム、停止中かを読み、使われた印を付ける
        style: sync
      - component: StockPlanning
        interaction: 入荷予定の登録、変更、取り消しと入荷を届け、影響を試算し、不足があるかを聞く
        style: sync
      - component: OperationLog
        interaction: 発注、取り消し、入荷、入荷予定日の変更を記録する
        style: sync
    dependents:
      - component: StaffWeb
        interaction: 発注、入荷、入荷予定日の変更、取り消しを受け付け、一覧と未入荷を示す
    external_dependencies:
      - name: 業務データの保管場所
        kind: database
        purpose: 発注を保存する
    entities:
      - name: PurchaseOrder
        identifier: purchaseNumber
        attributes: [purchaseNumber, itemCode, supplierId, requiredQuantity, orderedQuantity, expectedArrivalDate, status, receivedDate, receivedQuantity, version]
        references:
          - entity: Item
            owned_by: Catalog
            relationship: 1 つの発注は 1 つの単品のもの
          - entity: Supplier
            owned_by: Catalog
            relationship: 発注したときの単品の仕入先

  - name: Ordering
    summary: 注文の受付から、届け日の変更、結束、出荷まで、受注の一生を管理する
    behaviour: >
      1 回の注文は、商品 1 種類を 1 個、届け先 1 か所とする。届け日は今日の 2 日後から 90 日後まで、出荷日はその前日とする。
      確定のときは、商品の名称、価格、構成を写し取り、後から基本情報が変わっても受注は変えない。
      確定と届け日の変更の直前に、在庫計画でもう一度判定する。受けられなければ何も変えず、選べる日を返す。
      同じ確定の操作が重なっても、受注は 1 件だけ作る。
      状態は、受付済みから、結束済み、取り消し、出荷できずのどれかへ、結束済みから出荷済みへだけ移る。届け日の変更と取り消しは受付済みだけに許す。
      結束済みは出荷日の当日だけ、出荷できずは出荷日の当日以降だけに許す。
      得意先には、その人の受注だけを返す。ほかの人の番号には、見つからないとだけ答える。
      受注の状態と、在庫計画の使用予定や在庫は、1 つの処理で一緒に書き換える。
      使用予定は、受付済みの受注だけが持つ。結束済み、取り消し、出荷できずのどれかに移るときに、同じ処理で消す。出荷日を過ぎた受付済みの受注の使用予定は残るが、在庫計画の計算には含まれない。
      商品ごとにまとめて結束済み、または出荷済みにするときは、選んだ受注のすべてを 1 つの処理にする。1 件でもできなければ、すべて元のままにし、できない受注と理由を返す。
      個人情報は、出荷済みは出荷した日から、それ以外の状態（受付済みや結束済みのまま残ったものを含む）は届け日から、1 年を過ぎたら消す対象とする。対象を選ぶのは、日付と状態を持つこの部品で、消した受注の番号を返す。
    responsibilities:
      - 注文の受付と、選べる届け日の案内
      - 受注の検索と、得意先の履歴、前回の届け先
      - 届け日の変更の可否と確定、その履歴
      - 取り消し
      - 結束指示、結束済み、出荷済み、出荷できずの記録と、月ごとの件数
      - 期限が過ぎた受注、または指示された得意先の受注を、個人を特定できない形にすること
    depends_on:
      - component: Catalog
        interaction: 商品の名称、価格、構成、注文できるかを読み、使われた印を付ける
        style: sync
      - component: StockPlanning
        interaction: 受けられるかを判定し、使用予定を登録、変更、削除する。使う入荷分を聞き、結束で在庫を減らす
        style: sync
      - component: Accounts
        interaction: 使える得意先かを確かめ、受注を探すときに氏名を読む
        style: sync
      - component: OperationLog
        interaction: 社内の担当者による届け日の変更、取り消し、結束、出荷、出荷できずを記録する
        style: sync
    dependents:
      - component: PrivacyProtection
        interaction: 出荷前の受注があるかを聞き、期限が過ぎた分と求められた分を、個人を特定できない形にするよう指示する
      - component: CustomerWeb
        interaction: 届け日の案内、注文の確定、履歴、前回の届け先を扱う
      - component: StaffWeb
        interaction: 受注の検索、届け日の変更、取り消し、結束と出荷の記録を扱う
    external_dependencies:
      - name: 業務データの保管場所
        kind: database
        purpose: 受注と届け日の変更の履歴を保存する
    entities:
      - name: Order
        identifier: orderNumber
        attributes: [orderNumber, customerId, submissionKey, productCode, productName, price, materials, deliveryDate, shipDate, recipientName, recipientAddress, recipientPhone, senderName, message, status, orderedAt, shippedOn, couldNotShipOn, anonymizedAt, version]
        references:
          - entity: Customer
            owned_by: Accounts
            relationship: 受注は 1 人の得意先のもの
          - entity: Product
            owned_by: Catalog
            relationship: 受注は 1 つの商品を指し、名称、価格、構成は写しを持つ
      - name: DeliveryDateChange
        identifier: changeId
        attributes: [changeId, orderNumber, dateBefore, dateAfter, staffId, changedAt]
        references:
          - entity: StaffMember
            owned_by: Accounts
            relationship: 変更した担当者の ID を持つ

  - name: OperationLog
    summary: 社内の担当者が、いつ、何に、何をしたかを残す
    behaviour: >
      業務の部品から、その変更と同じ処理の中で記録を受け取る。記録できなければ失敗を返し、呼び出した側の変更も行われない。
      記録を足すことと見ることだけを許す。社内の担当者が変更、削除する方法は用意しない。
      個人情報は、受け取るときに専用の項目に分け、ほかの項目には入れない。指示があれば、その項目だけを個人を特定できない形にする。
      消す対象の記録は、受注番号の一覧（保存期間が過ぎたとき）か、得意先の番号とその受注番号の一覧（求めを受けたとき）で選ぶ。そのため、受注に関わる記録は受注番号を、得意先に関わる記録は得意先の番号を、必ず持つ。
      パスワードは受け取らない。
    responsibilities:
      - 操作の記録の保存と検索
      - 指示を受けて、記録の中の個人情報を、個人を特定できない形にすること
    depends_on: []
    dependents:
      - component: Catalog
        interaction: 登録、変更、停止、削除の記録を渡す
      - component: Accounts
        interaction: 担当者の登録、停止、仮のパスワードの発行の記録を渡す
      - component: StockPlanning
        interaction: 使い始めの在庫の登録、廃棄、在庫数の修正の記録を渡す
      - component: Purchasing
        interaction: 発注、取り消し、入荷、入荷予定日の変更の記録を渡す
      - component: Ordering
        interaction: 届け日の変更、取り消し、結束、出荷、出荷できずの記録を渡す
      - component: PrivacyProtection
        interaction: 記録の中の個人情報を、個人を特定できない形にするよう指示し、その操作も記録する
      - component: StaffWeb
        interaction: 操作の記録を探して示す
    external_dependencies:
      - name: 業務データの保管場所
        kind: database
        purpose: 操作の記録を保存する
    entities:
      - name: OperationEntry
        identifier: entryId
        attributes: [entryId, occurredAt, staffId, operationKind, targetKind, targetId, orderNumber, customerId, content, personalContent, anonymizedAt]
        references:
          - entity: Order
            owned_by: Ordering
            relationship: 受注に関わる記録は、その番号だけを持つ
          - entity: StaffMember
            owned_by: Accounts
            relationship: 操作した担当者の ID だけを持つ
          - entity: Customer
            owned_by: Accounts
            relationship: 得意先に関わる記録は、その番号だけを持つ

  - name: PrivacyProtection
    summary: 個人情報を、いつ、誰の分について消すかを決め、情報を持つ部品に指示する
    behaviour: >
      1 日 1 回、保存期間が過ぎた受注の個人情報を消すよう Ordering に指示し、返ってきた受注番号で OperationLog にも指示する。
      得意先の求めでは、まず、求めを「確かめ中」として控えとは別の場所に残す。次に、得意先を使えない状態にしてから、出荷前の受注があるかを確かめる。
      残っていれば、得意先を使える状態に戻し、求めを「行わなかった」として、その受注を返す。なければ、求めを「実行する」に変えてから、利用者、受注、操作の記録に 1 つの処理で指示し、終わったら求めを「完了」にする。
      途中で止まった求めは、起動したときと 1 日 1 回の処理で見つけてやり直す。「確かめ中」なら確かめるところから、「実行する」なら指示するところからとする。
      控えから戻したときは、戻す手順がこの部品の専用の入口を呼ぶ。この部品が Accounts に仕組み全体の休止を始めさせ、期限を過ぎた分と、「実行する」と「完了」の求めのすべてをもう一度処理する。「確かめ中」の求めも、確かめるところからやり直す。すべて終わったら休止を終えさせる。途中で失敗したら、休止のままにして失敗を知らせる。戻す人が原因を除き、戻す手順から同じ入口をもう一度呼ぶ。担当者の画面からは行わない。
      「完了」と「行わなかった」の求めの記録は、終えてから 31 日で消す。それより前の控えは残っていないためである。
      戻す手順は、この入口が成功を返すまで、得意先と担当者の入口を開かない。
      同じ対象に何度指示しても、結果は変わらない。
    responsibilities:
      - 途中で止まった求めのやり直し
      - 保存期間の決まりと、対象の選び出しの指示
      - 得意先の求めの実行と、その記録
      - 控えから戻した後の、もう一度の処理
    depends_on:
      - component: Ordering
        interaction: 出荷前の受注があるかを聞き、対象の受注を個人を特定できない形にするよう指示する
        style: sync
      - component: Accounts
        interaction: 得意先を使えない状態にし、登録情報を個人を特定できない形にするよう指示する。仕組み全体の休止を始め、終える
        style: sync
      - component: OperationLog
        interaction: 記録の中の個人情報を個人を特定できない形にするよう指示し、求めの実行を記録する
        style: sync
    dependents:
      - component: StaffWeb
        interaction: 得意先の求めによる処理を受け付ける
    external_dependencies:
      - name: 控えとは別の保管場所
        kind: other
        purpose: 求めを受けた得意先の番号、日付、進み具合を、業務データの控えと一緒に戻らない場所に残す
      - name: 定時の起動
        kind: other
        purpose: 1 日 1 回の処理を始める
      - name: 控えから戻す手順
        kind: other
        purpose: 戻した後に、専用の入口を呼んで、もう一度の処理を始める
    entities:
      - name: ErasureRequest
        identifier: erasureRequestId
        attributes: [erasureRequestId, customerId, requestedOn, status, completedAt]
        references:
          - entity: Customer
            owned_by: Accounts
            relationship: 求めた得意先の番号だけを持つ。氏名は持たない

  - name: CustomerWeb
    summary: 得意先が、登録、注文、履歴の確認をする画面と、その入口
    behaviour: >
      C1 から C4 の画面を持つ。操作のたびに、受け付ける側で、得意先としてログインしているかを確かめる。社内の画面への道は示さない。
      確定の前の入力は、ログインが切れても同じ得意先が続けられるように残す。業務の決まりは判断せず、業務の部品の答えを示す。
    responsibilities:
      - 得意先向けの画面と入力の案内
      - 受け付ける側での、得意先であることの確認
      - 注文の途中の入力の保持
    depends_on:
      - component: Accounts
        interaction: 登録、ログイン、操作する人の確認
        style: sync
      - component: Catalog
        interaction: 注文できる花束と店の連絡先を読む
        style: sync
      - component: Ordering
        interaction: 選べる届け日、注文の確定、履歴、前回の届け先
        style: sync
    dependents: []
    entities: []

  - name: StaffWeb
    summary: 社内の担当者が、すべての業務を行う画面と、その入口
    behaviour: >
      S1 から S11 の画面を持つ。操作のたびに、受け付ける側で、使える担当者としてログインしているかを確かめる。担当者の登録は、管理者かどうかも確かめる。
      今日の作業と、単品を停止する前の影響は、いくつかの業務の部品の答えを並べて示す。数はここで計算しない。
    responsibilities:
      - 社内向けの画面と入力の案内
      - 受け付ける側での、担当者と管理者であることの確認
      - 今日の作業の表示
    depends_on:
      - component: Accounts
        interaction: ログイン、権限の確認、担当者の登録、仮のパスワードの発行
        style: sync
      - component: Catalog
        interaction: 基本情報の登録、変更、停止、削除
        style: sync
      - component: StockPlanning
        interaction: 在庫予定、不足、期限、廃棄率の表示と、使い始めの在庫、廃棄、在庫数の修正
        style: sync
      - component: Purchasing
        interaction: 発注、入荷、入荷予定日の変更、取り消し、一覧
        style: sync
      - component: Ordering
        interaction: 受注の検索、届け日の変更、取り消し、結束と出荷の記録
        style: sync
      - component: OperationLog
        interaction: 操作の記録の検索
        style: sync
      - component: PrivacyProtection
        interaction: 得意先の求めによる、個人情報の処理
        style: sync
    dependents: []
    entities: []
```

## Component Diagram

矢印は「呼び出す側」から「呼び出される側」へ向く。戻る矢印はない。

```mermaid
graph TD
    CustomerWeb["CustomerWeb<br/>得意先向けの画面"]
    StaffWeb["StaffWeb<br/>社内向けの画面"]
    PrivacyProtection["PrivacyProtection<br/>個人情報の保護"]
    Ordering["Ordering<br/>受注"]
    Purchasing["Purchasing<br/>発注と入荷"]
    StockPlanning["StockPlanning<br/>在庫計画"]
    Accounts["Accounts<br/>利用者とログイン"]
    Catalog["Catalog<br/>基本情報"]
    OperationLog["OperationLog<br/>操作の記録"]

    CustomerWeb -->|登録とログイン| Accounts
    CustomerWeb -->|花束と連絡先| Catalog
    CustomerWeb -->|注文と履歴| Ordering
    StaffWeb -->|ログインと権限| Accounts
    StaffWeb -->|基本情報の登録| Catalog
    StaffWeb -->|在庫予定と廃棄| StockPlanning
    StaffWeb -->|発注と入荷| Purchasing
    StaffWeb -->|受注、結束、出荷| Ordering
    StaffWeb -->|記録の検索| OperationLog
    StaffWeb -->|求めの処理| PrivacyProtection
    PrivacyProtection -->|受注の個人情報| Ordering
    PrivacyProtection -->|登録情報| Accounts
    PrivacyProtection -->|記録の個人情報| OperationLog
    Ordering -->|判定と使用予定| StockPlanning
    Ordering -->|商品の写し| Catalog
    Ordering -->|得意先の確認| Accounts
    Ordering -->|操作を残す| OperationLog
    Purchasing -->|入荷予定と入荷| StockPlanning
    Purchasing -->|単品と仕入先| Catalog
    Purchasing -->|操作を残す| OperationLog
    StockPlanning -->|期限と日数| Catalog
    StockPlanning -->|操作を残す| OperationLog
    Catalog -->|操作を残す| OperationLog
    Accounts -->|操作を残す| OperationLog
```

<!-- Text fallback: 2 つの画面が業務の部品を呼ぶ。得意先向けの画面は、利用者、基本情報、受注だけを呼ぶ。社内向けの画面は、すべての業務の部品を呼ぶ。個人情報の保護は、受注、利用者、操作の記録を呼ぶ。受注は、在庫計画、基本情報、利用者、操作の記録を呼ぶ。発注と入荷は、在庫計画、基本情報、操作の記録を呼ぶ。在庫計画は、基本情報と操作の記録を呼ぶ。基本情報と利用者は、操作の記録だけを呼ぶ。操作の記録は何も呼ばない。 -->

## Component Summary

| Component | Purpose | Depends On | Dependents | Entities Owned |
|---|---|---|---|---|
| Catalog | 基本情報の登録と停止 | OperationLog | StockPlanning、Purchasing、Ordering、CustomerWeb、StaffWeb | Supplier、Item、Product、ShopContact |
| Accounts | 利用者、ログイン、権限 | OperationLog | Ordering、PrivacyProtection、CustomerWeb、StaffWeb | Customer、StaffMember、LoginSession、ServiceState |
| StockPlanning | 在庫、予定、計算、判定 | Catalog、OperationLog | Purchasing、Ordering、StaffWeb | StockLot、StockChange、PlannedUse、PlannedArrival |
| Purchasing | 発注と入荷 | Catalog、StockPlanning、OperationLog | StaffWeb | PurchaseOrder |
| Ordering | 受注の一生 | Catalog、StockPlanning、Accounts、OperationLog | PrivacyProtection、CustomerWeb、StaffWeb | Order、DeliveryDateChange |
| OperationLog | 操作の記録 | なし | Catalog、Accounts、StockPlanning、Purchasing、Ordering、PrivacyProtection、StaffWeb | OperationEntry |
| PrivacyProtection | 個人情報の期限と求め | Ordering、Accounts、OperationLog | StaffWeb | ErasureRequest |
| CustomerWeb | 得意先向けの画面 | Accounts、Catalog、Ordering | なし | なし |
| StaffWeb | 社内向けの画面 | 業務の部品 7 つすべて | なし | なし |

## Entity Ownership

項目の名前は上の一覧に書いた。ここでは意味を示す。

| Entity | Owning Component | Identifier | Attributes | References |
|---|---|---|---|---|
| Supplier（仕入先） | Catalog | supplierId | 名称、連絡先、使用中か、使われたか | なし |
| Item（単品） | Catalog | itemCode | 名称、仕入先、品質維持可能日数、発注リードタイム、購入単位数、使用中か、使われたか | なし |
| Product（商品） | Catalog | productCode | 名称、説明、写真とその説明、税込価格、構成、使用中か、使われたか | なし |
| ShopContact（店の連絡先） | Catalog | shopContactId | 電話番号、受付時間 | なし |
| Customer（得意先） | Accounts | customerId | 氏名、メールアドレス、パスワードの情報、失敗の回数、使えるか | なし |
| StaffMember（担当者） | Accounts | staffId | 氏名、管理者か、パスワードの情報、失敗の回数、使えるか | なし |
| LoginSession（ログインの状態） | Accounts | sessionId | 誰のものか、始めた日時、最後に使った日時 | なし |
| ServiceState（仕組み全体の状態） | Accounts | serviceStateId | 休止中か、理由、変わった日時 | なし |
| StockLot（入荷分） | StockPlanning | lotId | 単品、入荷日、期限、入荷した本数、残り、由来 | Item、PurchaseOrder |
| StockChange（在庫の増減） | StockPlanning | stockChangeId | 入荷分、種類、本数、前と後の本数、業務の日付、記録した日時 | Order、StaffMember |
| PlannedUse（使用予定） | StockPlanning | plannedUseId | 受注番号、単品、出荷日、本数 | Order、Item |
| PlannedArrival（入荷予定） | StockPlanning | purchaseNumber | 単品、入荷予定日、本数 | PurchaseOrder、Item |
| PurchaseOrder（発注） | Purchasing | purchaseNumber | 単品、仕入先、必要な本数、発注した本数、入荷予定日、状態、入荷した日と本数 | Item、Supplier |
| Order（受注） | Ordering | orderNumber | 得意先、確定の操作の番号、商品の写し、届け日、出荷日、届け先、贈り主、メッセージ、状態 | Customer、Product |
| DeliveryDateChange（届け日の変更） | Ordering | changeId | 受注番号、前と後の日、担当者、日時 | StaffMember |
| OperationEntry（操作の記録） | OperationLog | entryId | 日時、担当者、種類、対象、受注番号、内容、個人情報の項目 | StaffMember、Customer、Order |
| ErasureRequest（個人情報を消す求め） | PrivacyProtection | erasureRequestId | 得意先の番号、求めた日、進み具合（確かめ中、行わなかった、実行する、完了）、終えた日時 | Customer |

- `version` は、2 人が同じ情報を変えたことに気づくための印である（NFR8）。
- StockPlanning と OperationLog が持つ受注、発注、担当者、得意先の番号は、番号だけの参照である。番号から相手の部品を呼ぶことはない。呼び出しの向きは上の図のとおりで、戻らない。
- 「未入荷」は、保存する状態ではなく、予定日と今日から導く。

## External Dependencies

| Component | Dependency | Kind | Purpose |
|---|---|---|---|
| Catalog、Accounts、StockPlanning、Purchasing、Ordering、OperationLog | 業務データの保管場所 | database | それぞれの情報を保存する。6 つの部品の変更を、1 つの処理としてまとめて確定できることが条件になる（ADR-004） |
| Catalog | 写真の保管場所 | object-store | 商品の写真 |
| PrivacyProtection | 控えとは別の保管場所 | other | 個人情報を消す求めの番号、日付、進み具合。業務データとはまとめて確定できないため、書く順番とやり直しで食い違いを防ぐ（ADR-004） |
| PrivacyProtection | 定時の起動 | other | 1 日 1 回の処理 |
| PrivacyProtection | 控えから戻す手順 | other | 戻した後の、もう一度の処理を始める |

仕入先、決済、メールの仕組みとはつながない（範囲に含めないため）。

## 主な流れ

| 流れ | 部品の動き |
|---|---|
| 注文の確定（US5.2） | CustomerWeb → Ordering → Accounts で得意先を、Catalog で商品を確かめる → StockPlanning が判定し、受けられれば使用予定を登録 → Ordering が受注を作る。どこかで失敗したら、すべて元のまま |
| 届け日の変更（US6.2） | StaffWeb → Ordering → StockPlanning が今の使用予定を外して判定し、置き換える → Ordering が届け日と履歴を書く → OperationLog に残す |
| 入荷の記録（US4.4） | StaffWeb → Purchasing → StockPlanning が入荷予定を消し、入荷分を作る → 発注を入荷済みにする → OperationLog に残す |
| 結束（US7.2） | StaffWeb → Ordering → StockPlanning が古い入荷分から減らし、使用予定を消す → 受注を結束済みにする → OperationLog に残す |
| 今日の作業（US3.4） | StaffWeb が、StockPlanning に不足と期限を、Purchasing に未入荷と今日の入荷予定を、Ordering に今日の結束と出荷、記録のない受注を、Catalog に連絡先が未登録かを聞いて並べる |
| 単品の停止（US1.4） | StaffWeb が、StockPlanning から在庫、使用予定、入荷予定を、Catalog から使っている商品を聞いて示す → 人が確かめたら Catalog が停止する |
| 得意先の求め（US9.2） | StaffWeb → PrivacyProtection が求めを残す → Accounts で使えなくする → Ordering に出荷前の受注を聞く → なければ 3 つの部品に 1 つの処理で指示する → 求めを完了にする。止まったら、次の起動か 1 日 1 回の処理でやり直す |
| 保存期間（US9.2） | 定時の起動 → PrivacyProtection → Ordering が期限の過ぎた受注を消し、番号を返す → 同じ処理の中で、OperationLog がその番号の記録の個人情報を消す |
| 控えから戻した後（US9.2） | 戻す手順 → PrivacyProtection → Accounts が休止を始める → 期限が過ぎた分と、求められた分をもう一度消す → すべて終わったら Accounts が休止を終える → 戻す手順が入口を開く。失敗したら休止のまま |

## 最初に端から端まで通す版との関係

`team-practices.md` の最初の版（基本情報の一部を登録し、日別の在庫予定を画面で見る）は、Catalog、StockPlanning、StaffWeb、Accounts の一部、OperationLog の一部で動く。注文と入荷は、StockPlanning の使用予定と入荷分に確認用のデータを入れて代えられる。Ordering と Purchasing はなくてもよい。

## Rationale

| 部品 | 分けた理由 |
|---|---|
| Catalog | 変わる回数が少なく、ほかの多くの部品が読む。変わる理由が、日々の業務と違う |
| Accounts | パスワードと権限は、漏れたときの影響が大きい。扱う場所を 1 つに絞る |
| StockPlanning | 計算と「重ねて使わない」決まりの中心である。受注と発注の両方が頼るため、どちらからも独立させる。決まりだけを単独でテストできる |
| Purchasing | 仕入担当の仕事で、仕入先との約束という別の状態を持つ。受注とは変わる理由が違う |
| Ordering | 得意先との約束と、受付から出荷までの状態を、1 つの持ち主で守る（Q3） |
| OperationLog | 足すことしか許さないという、ほかと違う決まりを持つ |
| PrivacyProtection | 保存期間は法と約束で決まり、業務とは別に変わる。控えとは別に残す情報を持つ |
| CustomerWeb、StaffWeb | 使う人、機器、許される操作が違う。分けておくと、得意先向けだけを公開できる |

### 在庫予定の情報を持つ場所の選び方

- 案 A「在庫計画がまとめて持つ」: 良い点は、判定と登録を 1 か所で行え、呼び出しが一方向になること。悪い点は、出荷日と本数を受注と使用予定の 2 か所に持つこと。後から案 B に変えるには、使用予定の登録を読み取りに置き換えればよく、中くらいの手間で戻せる。
- 案 B「在庫予定は情報を持たず、毎回読む」: 良い点は、同じ情報を 2 か所に持たないこと。悪い点は、注文の受付と発注の記録をさらに上の部品に分けないと、頼り合いが生じること。
- 案 C「受注、発注、在庫を 1 つにまとめる」: 良い点は、頼り合いがなくなること。悪い点は、決まりが集まりすぎ、後から分けにくいこと。
- 決めた案: A（Q1）。「在庫を負にしない、材料を重ねて使わない」（NFR7）を 1 つの部品で守れることを、情報が重なる手間より重く見た。

**Alternatives Rejected**: 案 B と案 C を採らなかった理由は ADR-001 に、部品の細かさのほかの案は ADR-002 に書く。

## 決めていないこと

| 内容 | 決める段階 |
|---|---|
| 9 つの部品を、いくつの単位に分けて作り、動かすか | 作業単位への分割 |
| 部品どうしの受け渡しの細かい形 | 単位の間の取り決め |
| 注文の途中の入力を、利用者の機器と受け付ける側のどちらに残すか。個人情報を含むため、残す期間も決める | 機能の設計 |
| 同じ単品への操作を順番に処理する方法 | NFR の設計 |
| 写真の保管場所と、控えとは別の保管場所 | 基盤の設計 |
