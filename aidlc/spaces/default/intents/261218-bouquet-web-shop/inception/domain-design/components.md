# 部品の一覧：フレール・メモワール WEB ショップ（最初の版）

承認済みの[要件](../requirements-analysis/requirements.md)（requirements）、[ストーリー](../user-stories/stories.md)（stories）、[画面の設計](../refined-mockups/mockups.md)から、アプリを 8 つの部品に分けます。「部品」は、業務の規則とデータを 1 つの責任でまとめた、コードのまとまりです。

既存の構成の調査（architecture、component-inventory）のとおり、業務の機能を持つ部品はまだないため、すべて `apps/bouquet/` に新しく作ります。作り方は team-practices に従います。判断の理由は [decisions.md](decisions.md) にあります。

使う技術、1 つのアプリにするか分けるか、データの型や細かい制約は、ここでは決めません。

## Component Catalogue

```yaml
components:
  - name: ProductCatalog
    summary: 花材と花束の登録（商品）
    behaviour: >
      花材名は必須で、前後の空白を除いて比べ、同じ名前を登録させない。品質維持日数は 1 以上の整数とする。
      花束は、名前、税込みの価格（1 円以上の整数）、花材を 1 つ以上含む構成を持ち、同じ花材を 2 回入れさせない。
      写真は任意で 1 枚、JPEG、PNG、WebP の 5,000,000 バイトまでとし、画像として読めないものは受け付けない。
      写真を付けたときは、説明の文を必須にする。
      先に変更があったときは上書きせず、今の内容を返す。
      削除は CatalogRemoval からの頼みだけを受け付ける。
    responsibilities:
      - 花材の登録と変更
      - 花束と写真の登録と変更
      - 商品一覧に出す花束の提供
      - スタッフ用の、花材の一覧と、「出さない」を含む花束の一覧の提供
      - 花材がどの花束の構成に入っているかの回答
      - 頼まれた花材と花束の削除
    depends_on: []
    dependents:
      - component: Ordering
        interaction: 注文を確かめるための花束の今の内容と、受注に示す花材の今の名前を受け取る
      - component: Inventory
        interaction: 在庫を入力する花材があるかを確かめる
      - component: InventoryProjection
        interaction: 花材の名前と品質維持日数を受け取る
      - component: CatalogRemoval
        interaction: 構成に入っているかを尋ね、削除を頼む
      - component: StorefrontUI
        interaction: 「出す」の花束を一覧に示す
      - component: StaffUI
        interaction: 花材と花束を登録し、直す
    external_dependencies:
      - name: 業務データの保存先
        kind: database
        purpose: 花材と花束を残す
      - name: 写真の保存先
        kind: object-store
        purpose: 花束の写真を残す。業務データと同じ場所にするかは後のステージで決める
    entities:
      - name: Material
        identifier: materialId
        attributes: [materialId, name, shelfLifeDays, registeredOrder, changedAt, version]
      - name: Bouquet
        identifier: bouquetId
        attributes: [bouquetId, name, price, recipe, photo, photoDescription, listed, registeredOrder, changedAt, version]

  - name: Ordering
    summary: WEB と電話の注文、受注の確認、取り消し（受注）
    behaviour: >
      届け日は、注文日の 3 日後から 30 日後まで（両端を含む）とし、出荷日は届け日の前日とする。
      必須の入力、文字数、電話番号とメールアドレスの形を確かめる。WEB と電話で同じ規則を使う。
      確定のときに、届け日、花束が「出す」か、価格と構成を確かめ直し、変わっていれば受注を作らずに違いを返す。
      同じ注文を送り直しても受注は 1 件だけとし、同じ受注番号を返す。
      花材が足りない見込みでも受け付け、不足は得意先に返さない。
      注文時の花束名、価格、花材の本数を写して持ち、あとから変えない。
      取り消しは出荷日の前日までとし、元に戻せない。取り消した受注も残す。
    responsibilities:
      - 届け日の範囲と出荷日の計算
      - 注文の入力の検査と確定
      - 受注の一覧、絞り込み、内容の提供
      - 受注の取り消し
      - 取り消しを除いた、花材ごと、日ごとの出庫予定の集計
      - 花材と花束が受注で使われているかの回答（取り消した受注を含む）
    depends_on:
      - component: ProductCatalog
        interaction: 注文を確かめるための花束の今の内容と、受注に示す花材の今の名前を受け取る
        style: sync
    dependents:
      - component: InventoryProjection
        interaction: 花材ごと、日ごとの出庫予定を受け取る
      - component: CatalogRemoval
        interaction: 花材と花束が受注で使われているかを尋ねる
      - component: StorefrontUI
        interaction: 注文の入力を確かめ、確定する
      - component: StaffUI
        interaction: 受注を見る、電話の注文を登録する、取り消す
    external_dependencies:
      - name: 業務データの保存先
        kind: database
        purpose: 受注を残す
    entities:
      - name: Order
        identifier: orderNumber
        attributes: [orderNumber, submissionKey, channel, orderedAt, deliveryDate, shippingDate, recipient, message, customer, bouquetId, bouquetName, price, requiredMaterials, status, cancelledAt]
        references:
          - entity: Bouquet
            owned_by: ProductCatalog
            relationship: 1 件の受注は、1 つの花束を番号で指す。名前と価格は注文時の値を自分で持つ
          - entity: Material
            owned_by: ProductCatalog
            relationship: 必要な花材は、花材の番号と注文時の本数の組で持つ

  - name: Inventory
    summary: 現在の在庫、入荷予定、入荷の反映（在庫）
    behaviour: >
      在庫は、花材ごとに入荷日と本数の組で持つ。保存すると前の内容と入れ替わり、保存した日時が在庫を入力した日時になる。
      在庫を一度も入力していないことと、0 本と入力したことを区別する。
      本数は 0 以上の整数とし、在庫の入荷日は今日まで、入荷予定の日は今日からとする。過ぎた予定は残す。
      入荷予定を保存しても、「入荷した」を押しても、在庫を入力した日時は変えない。
      「入荷した」では、本数が 1 以上で、入荷日が在庫の入力日と同じか前なら、もう数えたかの答えを求める。
      在庫への追加と予定の削除は、両方が成功するか、どちらも変わらないかにする。
      在庫を入力していない花材では「入荷した」を受け付けない。
      在庫と入荷予定は別々に、先に変更があったかを確かめる。
    responsibilities:
      - 現在の在庫の入れ替え
      - 入荷予定の追加、変更、削除
      - 「入荷した」の反映
      - 花材の在庫と入荷予定の提供
      - 花材の残りの本数の回答と、消す花材の記録の片づけ
    depends_on:
      - component: ProductCatalog
        interaction: 在庫を入力する花材があるかを確かめる
        style: sync
    dependents:
      - component: InventoryProjection
        interaction: 花材ごとの在庫、入荷予定、在庫を入力した日時を受け取る
      - component: CatalogRemoval
        interaction: 残りの本数を尋ね、0 本の記録の片づけを頼む
      - component: StaffUI
        interaction: 在庫と入荷予定を入力し、「入荷した」を反映する
    external_dependencies:
      - name: 業務データの保存先
        kind: database
        purpose: 在庫と入荷予定を残す
    entities:
      - name: Stock
        identifier: materialId
        attributes: [materialId, lots, countedAt, changedAt, version]
        references:
          - entity: Material
            owned_by: ProductCatalog
            relationship: 1 つの花材に、現在の在庫は 1 つまで。なければ「在庫が未入力」
      - name: ArrivalPlan
        identifier: materialId
        attributes: [materialId, plannedArrivals, changedAt, version]
        references:
          - entity: Material
            owned_by: ProductCatalog
            relationship: 1 つの花材の入荷予定を、入荷する日と本数の行としてまとめて持つ

  - name: InventoryProjection
    summary: 日ごとの見込み、不足、廃棄の計算（在庫推移）
    behaviour: >
      要件の「計算の手順」のとおり、在庫の入力日から 1 日ずつ、期限の過ぎた分を除き、入荷を足し、
      持ち越した不足と出庫予定を、入荷日の古いものから引く。
      入荷する日を過ぎた予定は足さず、「入荷の確認待ち」とする。
      在庫の入力日から昨日までに廃棄になった分は「期限切れ」とし、今日以降の廃棄予定に含めない。
      在庫が未入力の花材は、見込みを計算せず、出庫予定だけを返す。
      結果は保存せず、頼まれるたびに計算する。発注数の提案はしない。
    responsibilities:
      - 今日から 7 日間か 30 日間の、花材ごとの見込みの計算
      - 不足、廃棄予定、期限切れ、入荷の確認待ち、入力が古いことの判定
      - 日ごとと入荷分ごとの内訳の提供
      - 不足、廃棄、そのほかの順の並べ替えと絞り込み
    depends_on:
      - component: ProductCatalog
        interaction: 花材の名前と品質維持日数を受け取る
        style: sync
      - component: Ordering
        interaction: 花材ごと、日ごとの出庫予定を受け取る
        style: sync
      - component: Inventory
        interaction: 花材ごとの在庫、入荷予定、在庫を入力した日時を受け取る
        style: sync
    dependents:
      - component: StaffUI
        interaction: 在庫推移と内訳を示す
    external_dependencies: []
    entities: []

  - name: CatalogRemoval
    summary: 花材と花束を消せるかの確かめと削除（登録の削除）
    behaviour: >
      花材は、花束の構成に入っている、受注で使われている、在庫か入荷予定に 1 本以上ある、のどれかなら消さない。
      花束は、受注があれば消さない。取り消した受注と過去の受注も数える。
      消せないときは、どこで使われているかを返す。
      0 本の在庫の記録は、花材と一緒に片づける。
      確かめと削除はひとまとまりで行い、途中に入った注文、花束の変更、在庫の入力と食い違わせない。
    responsibilities:
      - 消せるかの判定と、消せない理由の提供
      - 花材と花束の削除の取りまとめ
    depends_on:
      - component: ProductCatalog
        interaction: 構成に入っているかを尋ね、削除を頼む
        style: sync
      - component: Ordering
        interaction: 花材と花束が受注で使われているかを尋ねる
        style: sync
      - component: Inventory
        interaction: 残りの本数を尋ね、0 本の記録の片づけを頼む
        style: sync
    dependents:
      - component: StaffUI
        interaction: 花材と花束を消す
    external_dependencies: []
    entities: []

  - name: StaffAccess
    summary: スタッフのログインと登録（スタッフ認証）
    behaviour: >
      ログイン名とパスワードを確かめる。誤ったときは、どちらが違うかも、その名前があるかも分からない答えを返す。
      同じログイン名で 5 回続けて誤ると、5 回目から 15 分間ログインさせない。成功すると失敗の数を 0 に戻す。
      存在しないログイン名でも、同じように数える。
      30 分操作がないと、ログイン中の状態を終わらせる。
      パスワードは元に戻せない形だけで持つ。
      登録、パスワードの再設定、利用の停止は、PC の管理用のコマンドだけから受け付ける。
    responsibilities:
      - ログインとログアウト
      - ログイン中かの確かめと、自動のログアウト
      - 続けて誤ったときの停止
      - スタッフの登録、パスワードの再設定、利用の停止
    depends_on: []
    dependents:
      - component: StaffUI
        interaction: ログインし、操作のたびにログイン中かを確かめる
    external_dependencies:
      - name: 業務データの保存先
        kind: database
        purpose: スタッフ、ログインの失敗、ログイン中の状態を残す
    entities:
      - name: StaffAccount
        identifier: loginName
        attributes: [loginName, displayName, passwordHash, active]
      - name: LoginFailure
        identifier: loginName
        attributes: [loginName, consecutiveFailures, lastFailedAt]
      - name: StaffSession
        identifier: sessionId
        attributes: [sessionId, loginName, lastOperatedAt]

  - name: StorefrontUI
    summary: 得意先用の画面（C1 から C4）
    behaviour: >
      ログインなしで使える。「出す」の花束だけを示し、ほかの人の注文も、花材の不足も示さない。
      入力した内容を、確かめと修正の間も残す。誤りは欄の下と画面の先頭に示す。
      個人情報をアドレスと動作の記録に出さない。
    responsibilities:
      - 商品一覧、注文の入力、内容の確認、注文の完了の画面
      - 1 回の注文を見分ける値を作り、送り直しにも同じ値を使うこと
    depends_on:
      - component: ProductCatalog
        interaction: 「出す」の花束を一覧に示す
        style: sync
      - component: Ordering
        interaction: 注文の入力を確かめ、確定する
        style: sync
    dependents: []
    external_dependencies:
      - name: PC の時計
        kind: other
        purpose: 日本時間の今の日時を読み、業務の部品に渡す
      - name: 店の連絡先の設定
        kind: other
        purpose: 注文の完了の画面に示す
    entities: []

  - name: StaffUI
    summary: スタッフ用の画面（S1 から S7）
    behaviour: >
      ログインの画面を除くすべての画面と操作で、先に StaffAccess でログイン中かを確かめる。
      ログインしていなければ、内容を返さず、何も変えず、ログインの画面に移す。
      ログインしたスタッフは、どの画面も使える。
      ほかの人の変更とぶつかったときは、今の内容と自分の入力を並べて示す。
    responsibilities:
      - ログイン、受注一覧、在庫推移、在庫と入荷予定の入力の画面
      - 花材、花束の登録と、電話注文の登録の画面
      - 電話の注文でも、1 回の注文を見分ける値を作り、送り直しにも同じ値を使うこと
      - 自動でログアウトする 2 分前の知らせ
    depends_on:
      - component: ProductCatalog
        interaction: 花材と花束を登録し、直す
        style: sync
      - component: Ordering
        interaction: 受注を見る、電話の注文を登録する、取り消す
        style: sync
      - component: Inventory
        interaction: 在庫と入荷予定を入力し、「入荷した」を反映する
        style: sync
      - component: InventoryProjection
        interaction: 在庫推移と内訳を示す
        style: sync
      - component: CatalogRemoval
        interaction: 花材と花束を消す
        style: sync
      - component: StaffAccess
        interaction: ログインし、操作のたびにログイン中かを確かめる
        style: sync
    dependents: []
    external_dependencies:
      - name: PC の時計
        kind: other
        purpose: 日本時間の今の日時を読み、業務の部品に渡す
    entities: []
```

`recipe` と `requiredMaterials` は花材の番号と本数の組、`lots` は入荷日と本数の組、`plannedArrivals` は行の番号と入荷する日と本数の組です。`version` は、先に変更があったかを見分けるための値です（NFR4）。

一覧の `references` には、ほかの部品が持つデータへのつながりだけを書きます。同じ部品の中のつながりは、次の 2 つです。

- Bouquet の `recipe` は、同じ ProductCatalog の Material を番号で指す
- StaffSession の `loginName` は、同じ StaffAccess の StaffAccount を指す

## Component Diagram

```mermaid
flowchart TD
    StorefrontUI["得意先用の画面<br/>StorefrontUI"]
    StaffUI["スタッフ用の画面<br/>StaffUI"]
    CatalogRemoval["登録の削除<br/>CatalogRemoval"]
    InventoryProjection["在庫推移<br/>InventoryProjection"]
    Ordering["受注<br/>Ordering"]
    Inventory["在庫<br/>Inventory"]
    ProductCatalog["商品<br/>ProductCatalog"]
    StaffAccess["スタッフ認証<br/>StaffAccess"]
    StorefrontUI -->|"花束の一覧"| ProductCatalog
    StorefrontUI -->|"注文"| Ordering
    StaffUI -->|"花材と花束の登録"| ProductCatalog
    StaffUI -->|"受注の確認"| Ordering
    StaffUI -->|"在庫の入力"| Inventory
    StaffUI -->|"在庫推移"| InventoryProjection
    StaffUI -->|"削除"| CatalogRemoval
    StaffUI -->|"ログインの確かめ"| StaffAccess
    InventoryProjection -->|"品質維持日数"| ProductCatalog
    InventoryProjection -->|"出庫予定"| Ordering
    InventoryProjection -->|"在庫と入荷予定"| Inventory
    CatalogRemoval -->|"構成の確かめと削除"| ProductCatalog
    CatalogRemoval -->|"受注での使用"| Ordering
    CatalogRemoval -->|"残りの本数と片づけ"| Inventory
    Ordering -->|"花束の今の内容と花材の名前"| ProductCatalog
    Inventory -->|"花材の確かめ"| ProductCatalog
```

文章で表すと、次のとおりです。一番上に 2 つの画面があります。得意先用の画面は商品と受注だけを、スタッフ用の画面は業務の 6 つの部品を使います。在庫推移と登録の削除は、商品、受注、在庫の 3 つを使います。受注と在庫は商品を使います。商品とスタッフ認証は、ほかの部品を使いません。矢印はすべて一方向で、互いに頼り合う部品はありません。

## Component Summary

| Component | Purpose | Depends On | Dependents | Entities Owned |
| :--- | :--- | :--- | :--- | :--- |
| ProductCatalog | 花材と花束の登録 | なし | Ordering、Inventory、InventoryProjection、CatalogRemoval、StorefrontUI、StaffUI | Material、Bouquet |
| Ordering | 注文、受注の確認、取り消し | ProductCatalog | InventoryProjection、CatalogRemoval、StorefrontUI、StaffUI | Order |
| Inventory | 現在の在庫と入荷予定 | ProductCatalog | InventoryProjection、CatalogRemoval、StaffUI | Stock、ArrivalPlan |
| InventoryProjection | 見込み、不足、廃棄の計算 | ProductCatalog、Ordering、Inventory | StaffUI | なし |
| CatalogRemoval | 消せるかの確かめと削除 | ProductCatalog、Ordering、Inventory | StaffUI | なし |
| StaffAccess | ログインとスタッフの登録 | なし | StaffUI | StaffAccount、LoginFailure、StaffSession |
| StorefrontUI | 得意先用の画面 | ProductCatalog、Ordering | なし | なし |
| StaffUI | スタッフ用の画面 | ProductCatalog、Ordering、Inventory、InventoryProjection、CatalogRemoval、StaffAccess | なし | なし |

## Entity Ownership

| Entity | Owning Component | Identifier | Attributes | References |
| :--- | :--- | :--- | :--- | :--- |
| Material（花材） | ProductCatalog | materialId | 名前、品質維持日数、登録した順、最後に変えた日時、version | なし |
| Bouquet（花束） | ProductCatalog | bouquetId | 名前、価格、構成、写真、写真の説明、商品一覧に出すか、登録した順、最後に変えた日時、version | 構成が、同じ部品の Material を指す |
| Order（受注） | Ordering | orderNumber | 送り直しを見分ける値、WEB か電話か、受注日時、届け日、出荷日、届け先、メッセージ、注文者、花束の番号、注文時の花束名と価格と花材の本数、状態、取り消した日時 | Bouquet、Material |
| Stock（現在の在庫） | Inventory | materialId | 入荷日と本数の組、在庫を入力した日時、最後に変えた日時、version | Material |
| ArrivalPlan（入荷予定） | Inventory | materialId | 行の番号と入荷する日と本数の組、最後に変えた日時、version | Material |
| StaffAccount（スタッフ） | StaffAccess | loginName | 表示する名前、元に戻せない形のパスワード、使えるか | なし |
| LoginFailure（ログインの失敗） | StaffAccess | loginName | 続けて誤った回数、最後に誤った日時 | なし。登録のないログイン名でも記録するため、StaffAccount とは結び付けない |
| StaffSession（ログイン中の状態） | StaffAccess | sessionId | ログイン名、最後に操作した日時 | 同じ部品の StaffAccount |

## External Dependencies

| Component | Dependency | Kind | Purpose |
| :--- | :--- | :--- | :--- |
| ProductCatalog | 業務データの保存先 | database | 花材と花束を残す |
| ProductCatalog | 写真の保存先 | object-store | 花束の写真を残す |
| Ordering | 業務データの保存先 | database | 受注を残す |
| Inventory | 業務データの保存先 | database | 在庫と入荷予定を残す |
| StaffAccess | 業務データの保存先 | database | スタッフ、ログインの失敗、ログイン中の状態を残す |
| StorefrontUI | PC の時計 | other | 日本時間の今の日時を読み、業務の部品に渡す |
| StorefrontUI | 店の連絡先の設定 | other | 注文の完了の画面に示す |
| StaffUI | PC の時計 | other | 日本時間の今の日時を読み、業務の部品に渡す |

管理用のコマンド（US5.2）は、StaffAccess を呼び出す入り口です。業務の規則を持たないため、部品には数えません。コマンドも、今の日時が要るときは時計を読んで渡します。架空のデータを作り直す手順（NFR13）は、開発のための道具として後のステージで決めます。

## Rationale

| Component | 分ける理由 |
| :--- | :--- |
| ProductCatalog | 花材と花束は、登録する人が決めたときだけ変わる。ほかのすべての土台になる |
| Ordering | 注文ごとに増え、確定したあとは内容を変えない。個人情報を持つのはここだけにする |
| Inventory | 実物を数えた結果で、毎日入れ替わる。受注のことは知らなくてよい |
| InventoryProjection | 一番不確かな計算を、データの保存から切り離して試す |
| CatalogRemoval | 3 つの部品にまたがる規則の置き場所にし、頼り合いを作らない |
| StaffAccess | 業務と関係なく、安全の決まりで変わる |
| StorefrontUI、StaffUI | 使う人、画面の幅、見せてよい情報が違う |

### 分け方の比べ

| 案 | 良い点 | 悪い点 | あとから変えるとき |
| :--- | :--- | :--- | :--- |
| A. 計算と削除を独立させ、8 つに分ける | 頼る向きがそろい、計算だけを試せる | 部品の数が多い | 部品をまとめるのは簡単 |
| B. 計算を在庫に入れ、削除は商品が直接尋ねる（6 つ） | 部品が少ない | 商品が受注と在庫を頼り、互いに頼り合う | 頼り合いをほどく手直しが要る |

A を選びました（質問の Q1 から Q3）。計算が一番不確かで、先に確かめたいためです。

**Alternatives Rejected**: B のほか、在庫推移を受注に入れる案、花材だけの部品を作る案、使用中の記録を商品が持つ案を退けました。理由は [decisions.md](decisions.md) の ADR-002 から ADR-004 にあります。

## 後のステージに引き継ぐこと

| 内容 | 決めるステージ |
| :--- | :--- |
| 在庫推移の「そのほか」などの中の並び順、花材名と花束名の長さの上限、在庫に同じ入荷日の行や空の行があるときの扱い（画面の設計のレビューの R-01、R-04） | Functional Design |
| ログインを止める 15 分の終わりの境目（ストーリーのレビューの R-10） | Functional Design |
| 利用を停止したスタッフが、すでにログイン中のときの扱い。要件に書かれていない | Functional Design |
| 誤りの文、「入荷した」の図、自動ログアウトの知らせの窓、電話注文の支払いの文（画面の設計のレビューの R-02、R-03、R-05、R-06） | Functional Design |
| 部品どうしの受け渡しの形 | Contract Design |
| 確かめと削除、注文の確定、「入荷した」をひとまとまりにする方法 | Functional Design、NFR Design |
