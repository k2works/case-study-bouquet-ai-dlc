# 受け渡しの設計：フレール・メモワール WEB ショップ（最初の版）

[作る単位](../units-generation/unit-of-work.md)（unit-of-work）と[依存関係](../units-generation/unit-of-work-dependency.md)（unit-of-work-dependency）にある、単位と単位の間の受け渡しを決めます。渡す内容は[部品の一覧](../domain-design/components.md)（components）、守る条件は[要件](../requirements-analysis/requirements.md)（requirements）と[ストーリー](../user-stories/stories.md)から取りました。

- 受け渡しは、すべて 1 つのアプリの中の呼び出しです。アプリの外に向けた API はありません（C-01）
- 使う技術に依らない形で書きます。技術を決めたあと、コードの型に写します
- 呼び出す側は、その場で答えを待ちます。待ち時間の上限と自動のやり直しは置きません（ADR-007）

2026-12-23 依頼者の指示で変更：測った値 プログレッシブの JPEG 5,000 万画素 173.5 MB、1,200 万画素 61.4 MB、2,000 万画素 80.5 MB。CT3 の写真の確かめの深さに、プログレッシブの JPEG の画素数の上限 12,000,000 を足した。

2026-12-25 Build and Test の戻し（NFR2.9）で変更：1 枚あたりのメモリーが全体の測りで 64.8 MB になり、64 MB の基準を超えたため、プログレッシブの JPEG の画素数の上限を 1,200 万画素（12,000,000）から 1,000 万画素（10,000,000）に下げた。基準の 64 MB、5 MB、ふつうの形式の 5,000 万画素は変えていない。2026-12-23 の記録（案 A、測った値）は、そのときの決定として残す。

## Contracts

| # | 受け渡し | Provider Unit | Consumer | Mechanism | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- |
| CT1 | 共通の決まり | U1 | U2 から U9 | 共有する型 | U1 |
| CT2 | 商品を読む | U1。U3 が写真と使用の確かめを足す | U2、U3、U4、U5、U6、U8 | アプリの中の呼び出し | ProductCatalog（U1、U3） |
| CT3 | 商品を登録する、直す、消す | U1。U3 が変更、写真、削除を足す | U3 | アプリの中の呼び出し | ProductCatalog、CatalogRemoval（U1、U3） |
| CT4 | 注文を確かめる、確定する | U1。U4 が検査を足す | U4、U8 | アプリの中の呼び出し | Ordering（U1、U4） |
| CT5 | 受注を見る、取り消す | U1。U3 が使用の確かめ、U5 が絞り込みと内容、U9 が取り消しを足す | U3、U5、U8、U9 | アプリの中の呼び出し | Ordering（U1、U3、U5、U9） |
| CT6 | 日ごとの出庫予定 | U1 | U6 | アプリの中の呼び出し | Ordering（U1） |
| CT7 | 在庫と入荷予定 | U1。U2 が入荷予定と「入荷した」、U3 が片づけを足す | U2、U3、U6 | アプリの中の呼び出し | Inventory（U1、U2、U3） |
| CT8 | 在庫推移 | U1。U6 がすべての計算を足す | U6 | アプリの中の呼び出し | InventoryProjection（U1、U6） |
| CT9 | ログインと、ログイン中かの確かめ | U1。U7 が止める決まりと管理を足す | U2、U3、U5、U6、U7、U8、U9 | アプリの中の呼び出し | StaffAccess（U1、U7） |

「Owner」は、受け渡しの意味を決める部品と、そのコードと試験を作る単位です。「Consumer」には、別の単位だけを書きます。U1 は 9 つすべてを自分でも使いますが、U1 の中で閉じるため書いていません。

### 依存関係との対応

| 依存 | 使う受け渡し |
| :--- | :--- |
| U2 → U1 | CT1、CT2、CT7、CT9 |
| U3 → U1 | CT1、CT2、CT3、CT5、CT7、CT9 |
| U3 → U2 | CT7（入荷予定の残り） |
| U4 → U1 | CT1、CT2、CT4 |
| U4 → U3 | CT2（写真）。U3 で花束を直せるようになると、CT4 の quoteChanged と notOrderable を実際の操作で試せる。CT3 は呼ばない |
| U5 → U1 | CT1、CT2、CT5、CT9 |
| U6 → U1 | CT1、CT2、CT6、CT7、CT8、CT9 |
| U6 → U2 | CT7（入荷予定） |
| U7 → U1 | CT1、CT9 |
| U8 → U4、U5 | CT4、CT5。U1 の CT1、CT2、CT9 も、この 2 つを通して使う |
| U9 → U5 | CT5。U1 の CT1、CT9 も、U5 を通して使う。CT6 は呼ばない。取り消した受注は、U1 で作る CT6 が除く |

## 読み方

- `since` は、その操作や項目を最初に作る単位です。書いていないものは U1 で作ります
- `outcomes` は、返る答えの種類です。呼び出す側は、どれが返ったかを必ず見分けます
- `optional` は、ないことがある項目です。`list of` は並びです
- 操作と項目の名前は英語です。業務用語との対応は、Functional Design で用語集に書きます

## CT1 共通の決まり

```yaml
contract: CT1-common
kind: shared-schema
types:
  Date: 日本時間の日付。形は 2026-12-22
  DateTime: 日本時間の日時。形は 2026-12-19T09:40:00。秒まで
  Yen: 1 以上の整数。税込みの円
  Quantity: 0 以上の整数。本
  Id: 部品が決める、意味を持たない文字。使う側は中身を読み取らない
  Version: 1 以上の整数。保存するたびに 1 増える。まだ保存がないときは 0
  FieldError:
    field: 欄の名前。例 recipient.phone
    row: optional。並びの中の誤りのとき、先頭を 0 とした行の番号
    kind: 誤りの種類。各操作の errorKinds にあるもの
    limit: optional。文字数などの上限。tooShort のときは下限
  Conflict:
    current: 今の内容。読む操作が返すものと同じ形
    changedAt: DateTime。先の変更が保存された日時
rules:
  - 業務の部品は時計を読まない。今の日時が要る操作は now を受け取る
  - 入力の誤りは、最初の 1 つで止めず、見つかった分をすべて返す
  - 業務の部品は、示す文を返さない。文は画面が作る
  - 版の番号が違うときは、何も変えずに conflict を返す
  - 変更する操作は、すべて成功するか、何も変わらないかのどちらかになる
  - 成功の答えは、保存が終わってから返す
fault:
  meaning: 保存先が使えないなど、業務の決まりではない故障
  delivery: 答えではなく、例外のような別の道で知らせる
  contents: [発生した日時, 操作の名前, 原因]
  rules:
    - 個人情報とパスワードを入れない
    - 呼び出す側の画面で受け止め、記録を残し、次にすることを示す
    - 途中の部品で握りつぶさない
```

## CT2 商品を読む

```yaml
contract: CT2-catalog-read
provider: ProductCatalog
types:
  Recipe: list of materialId と quantity の組。quantity は 1 以上の整数
  Material: [materialId, name, shelfLifeDays, version]
  ListedBouquet:
    bouquetId: Id
    name: 文字
    price: Yen
    photoDescription: optional。写真があるときだけ入る。since U3
  Bouquet: [bouquetId, name, price, recipe, listed, photoDescription, version]
operations:
  listListedBouquets:
    input: なし
    outcomes:
      ok: list of ListedBouquet。「出す」の花束だけ。1 つもなければ空の並び
  listBouquets:
    input: なし
    outcomes:
      ok: list of Bouquet。「出さない」も含む
  getBouquet:
    input: [bouquetId]
    outcomes:
      ok: Bouquet
      notFound: なし
  listMaterials:
    input: なし
    outcomes:
      ok: list of Material
  getPhoto:
    since: U3
    input: [bouquetId]
    outcomes:
      ok: [format, bytes]
      notFound: 花束がないか、写真がない
  findBouquetsUsingMaterial:
    since: U3
    input: [materialId]
    outcomes:
      ok: list of 花束の名前。使われていなければ空の並び
rules:
  - 得意先用の画面は、CT2 では listListedBouquets と getPhoto だけを使う。「出さない」の花束と、商品一覧での構成は渡さない
  - 得意先用の画面が構成を受け取るのは、CT4 の Quote だけ
  - 花材の品質維持日数は、いつも今の値を返す
  - 花材と花束の並びは、登録した順に返す
  - 得意先用の画面は、listListedBouquets にある花束の写真だけを getPhoto で読む。「出さない」の花束や、ない花束の写真を求められたら、写真がないときと同じに断る。U3 で足した
```

## CT3 商品を登録する、直す、消す

```yaml
contract: CT3-catalog-write
provider: ProductCatalog
types:
  MaterialInput: [name, shelfLifeDays]
  BouquetInput: [name, price, recipe, listed, photo]
  PhotoInput:
    since: U3
    change: keep か replace か remove
    bytes: replace のとき必須
    description: 写真があるとき必須
operations:
  registerMaterial:
    input: [MaterialInput]
    outcomes:
      saved: Material
      invalidInput: list of FieldError
    errorKinds: [required, notPositiveInteger, duplicateName, tooLong]
  updateMaterial:
    since: U3
    input: [materialId, MaterialInput, expectedVersion, now]
    outcomes:
      saved: Material
      invalidInput: list of FieldError
      conflict: Conflict
      notFound: 先に消されていた
  registerBouquet:
    input: [BouquetInput]
    outcomes:
      saved: Bouquet
      invalidInput: list of FieldError
    errorKinds: [required, notPositiveInteger, tooLong, emptyRecipe, duplicateMaterial, unknownMaterial, photoFormat, photoTooLarge, photoUnreadable]
  updateBouquet:
    since: U3
    input: [bouquetId, BouquetInput, expectedVersion, now]
    outcomes:
      saved: Bouquet
      invalidInput: list of FieldError
      conflict: Conflict
      notFound: 先に消されていた
  checkPhoto:
    since: U3
    input: [bytes]
    outcomes:
      ok: [format, width, height]。format は jpeg か png か webp
      invalidInput: list of FieldError
    errorKinds: [photoFormat, photoTooLarge, photoUnreadable]
  checkMaterialRemoval:
    provider: CatalogRemoval
    since: U3
    input: [materialId]
    outcomes:
      removable: なし
      inUse: removeMaterial の inUse と同じ形
      notFound: 先に消されていた
  checkBouquetRemoval:
    provider: CatalogRemoval
    since: U3
    input: [bouquetId]
    outcomes:
      removable: なし
      inUse: removeBouquet の inUse と同じ形
      notFound: 先に消されていた
  removeMaterial:
    provider: CatalogRemoval
    since: U3
    input: [materialId]
    outcomes:
      removed: なし
      inUse:
        bouquetNames: list of 花束の名前
        orderCount: 受注の件数。取り消したものを含む
        remainingStock: Quantity
        remainingArrivals: Quantity
      notFound: 先に消されていた
  removeBouquet:
    provider: CatalogRemoval
    since: U3
    input: [bouquetId]
    outcomes:
      removed: なし
      inUse:
        orderCount: 受注の件数。取り消したものを含む
      notFound: 先に消されていた
rules:
  - U1 で返す errorKinds は required だけ。残りは U3 で足す
  - U1 では、必須の欄はそろっていても形に合わない値（1 以上の整数でない、同じ花材が 2 回ある、登録のない花材）は保存せず、故障として知らせる
  - 花材名と花束名の上限は 50 文字。検査は U3 で足す
  - 名前は、前後の空白を除いてから比べ、除いた形で保存する
  - 確かめと削除の間に、注文、花束の変更、在庫の入力が入っても、使われているものは消えない
  - 花材を消すと、0 本の在庫の記録と、0 本の入荷予定の行も一緒に消える
  - 画面が CatalogRemoval を通さずに削除する道は作らない
  - 以下は U3 で足した決まり
  - updateMaterial と updateBouquet の errorKinds は、registerMaterial と registerBouquet と同じ
  - updateMaterial と updateBouquet は、notFound、invalidInput、conflict の順に確かめる。どれでもなければ version を 1 増やし、最後に変えた日時を now にする
  - 写真の形式は、ファイルの名前ではなく中身の先頭の印で決める。5,000,000 バイトちょうどは受け付ける。registerBouquet と updateBouquet も、checkPhoto と同じ確かめをもう一度行う
  - 写真の説明は 100 文字まで。長いときは photo.description の tooLong を返す
  - checkMaterialRemoval と checkBouquetRemoval は何も変えない。確認の窓を開く前に呼ぶ。removeMaterial と removeBouquet は、同じ確かめをもう一度行ってから消す
  - 削除と、同じ花材か花束を指す操作（花束の登録と変更、在庫と入荷予定の保存、receiveArrival、placeOrder）は、その花材か花束ごとに 1 つずつ順に行う。削除が先なら後の操作は unknownMaterial、notFound、materialNotFound、notOrderable のどれかを返し、後の操作が先なら削除は inUse を返す
  - 写真を預けるアドレスだけは、1 回に 5,102,400 バイトまで受け付ける。花束の保存を含むほかのアドレスは 100 KB のまま
  - 以下は U3 の機能の設計の見直しで足した決まり
  - checkPhoto、registerBouquet、updateBouquet の確かめる深さ。JPEG と PNG は、幅と高さを掛けた画素数が上限（プログレッシブの JPEG は 10,000,000、それ以外は 50,000,000）以下であることを確かめてから、画像の全体を読み解く。WebP は、RIFF の長さとファイルの大きさ、中の区切りの長さ、幅と高さを確かめる。画素数が上限を超えれば photoTooLarge（limit にその上限。10,000,000 か 50,000,000）、読み解けなければ photoUnreadable
  - PhotoInput の change が replace で、写真が使えないときは、ほかの欄の誤りと一緒に invalidInput を返し、何も保存しない。写真なしで保存することはしない
  - 画面は、写真の欄の最後の操作（写真を選ぶ、写真を除く、選んだ写真を取り消す）だけを PhotoInput の change にする。後の操作が勝つ
  - 同時に同じ名前の花材を登録するか直しても、保存されるのは 1 件だけで、もう 1 件は name の duplicateName を返す。同じ version からの updateMaterial と updateBouquet は、1 件だけが通り、もう 1 件は conflict を返す
  - 削除と順に行う操作には updateMaterial も入る。花束の登録と変更は、直す前と直したあとの構成のすべての花材を押さえる。placeOrder は、花束と、その花束の今の構成のすべての花材を押さえる
  - 写真を預けるときは、ファイルの中身をそのまま本文にして送る。multipart は使わない。操作の確かめの値は頭（ヘッダー）で送る
  - 写真を示すアドレスは、どれも同じ場所のアドレスにする。預かった写真は預けたログイン中の状態にだけ、登録済みの写真は「出さない」の花束も含めてスタッフに返す。得意先用の写真のアドレスは、ログインなしで開けるアドレスの一覧に足す
  - 以下は U3 の機能の設計の 2 回目の見直しで足した決まり
  - PhotoInput に、省略できる screenUnreadable（真偽、since U3）を足す。replace で screenUnreadable が真なら、BR20.1 の結果に関わらず photo の photoUnreadable を、ほかの欄の誤りと一緒に返し、何も保存しない
  - JPEG と PNG を読み解く途中で警告が出たものも、photoUnreadable とする
  - 写真を預けるときのファイルの名前は、パーセントの形にして別の頭で送る。アドレスと記録には出さない
  - 以下は U3 の NFR Requirements で足した決まり
  - checkPhoto、registerBouquet、updateBouquet に、答えの種類 busy（since U3）を足す。写真を読み解く数が埋まっていて 5 秒待っても空かないときに返す。入力の誤りでも故障でもない。busy のときは何も預からず、何も保存しない
  - PNG は、区切りの確かめの値（CRC）が合わなければ photoUnreadable とする
  - 以下は U3 の NFR Design で足した決まり
  - ProductCatalog に lockMaterials（since U3。input [materialIds]、答えは今ある花材の番号の集まり）と lockBouquet（since U3。input [bouquetId]、答えは花束の今の内容かなし。写真の中身は含まない）を足す。どちらも呼んだ側のひとまとまりの中でだけ動き、なければ誤りにする
  - registerBouquet の BouquetInput に、省略できる submissionKey（since U3。送り直しの印）を足す。同じ印の花束がすでにあれば、新しく作らずに、その花束を saved で返す
  - registerBouquet は、submissionKey を、写真と欄の確かめより先に調べる。同じ印の花束があれば、何も確かめずにその花束を saved で返す。印の重なりの制約に当たったときも、1 回目が終わるのを待って読み直し、その花束を saved で返す
  - updateBouquet は、写真の扱いが中身なしの replace で、version が今と違うときに限り、invalidInput より先に conflict を返す
  - lockMaterials と lockBouquet は、省略できる deadline を受け取る。渡されたときは、締め切りまでの残りだけ行を待ち、過ぎたら呼んだ側に待ちきれないことを返す
  - registerBouquet と updateBouquet は、写真の確かめ直しの席を 1.5 秒、ひとまとまりの中で行を待つのを合わせて 2 秒まで待ち、過ぎたら何も保存せずに busy を返す
  - 行を押さえる順番は、注文の番号の行、花束、花材（番号の小さい順に 1 行ずつ）、在庫、入荷予定とする。Inventory の replaceStock、replaceArrivalPlan、receiveArrival、clearMaterial は始めに lockMaterials を呼び、花材があるかを押さえたあとに確かめる。placeOrder は番号の行のあとに lockBouquet と、その構成の lockMaterials を呼ぶ
  - 以下は U3 の Code Generation で直した決まり（2026-12-23 依頼者の指示）
  - プログレッシブの JPEG（頭の部分の区切りが SOF2、SOF6、SOF10、SOF14）の画素数の上限を 10,000,000 にする。超えれば photoTooLarge（limit 10,000,000）を返す。項目と errorKinds は変えない
```

## CT4 注文を確かめる、確定する

```yaml
contract: CT4-order-placement
provider: Ordering
types:
  Person: [name, address, phone]
  OrderInput:
    bouquetId: Id
    deliveryDate: Date
    recipient: Person
    message: optional
    customer: [name, phone, email]
  Quote:
    bouquetName: 文字
    price: Yen
    materials: list of materialId と materialName と quantity の組。花束の構成
  DeliveryRange: [firstDate, lastDate]
operations:
  getDeliveryRange:
    input: [now]
    outcomes:
      ok: DeliveryRange。注文日の 3 日後から 30 日後まで。両端を含む
  checkOrder:
    input: [OrderInput, now]
    outcomes:
      ok: [Quote, deliveryDate, shippingDate]
      invalidInput: list of FieldError
      notOrderable: 花束が「出さない」か、消されている
    errorKinds: [required, outOfRange, tooLong, badFormat]
  placeOrder:
    input:
      order: OrderInput
      quote: checkOrder が返した Quote をそのまま渡す
      submissionKey: 1 回の注文を見分ける値
      channel: web か phone
      now: DateTime
    outcomes:
      placed:
        orderNumber: 受注番号
        bouquetName: 受け付けた花束の名前
        deliveryDate: 受け付けた届け日
        differsFromAccepted: optional。送り直した内容が、受け付けた内容と違うとき「はい」
      invalidInput: list of FieldError
      notOrderable: 花束が「出さない」か、消されている
      deliveryDateOutOfRange: DeliveryRange
      quoteChanged:
        before: Quote。画面が渡したもの
        current: Quote。今の内容。このまま次の placeOrder に渡せる
limits:
  recipient.name: 50
  recipient.address: 200
  message: 200
  customer.name: 50
  customer.email: 254
rules:
  - customer.email と message は任意。ほかは必須
  - U1 で返す errorKinds は required と outOfRange だけ。残りは U4 で足す
  - submissionKey は画面が作る。注文の入力を始めたときに 1 つ作り、C4 に着くまで同じ値を使う
  - 同じ submissionKey の受注がすでにあれば、ほかの確かめより先に、その受注の placed を返す。新しい受注は作らない
  - そのとき、送られた OrderInput が受け付けた内容と違えば differsFromAccepted を付ける。受け付けた受注は変えない。画面は、直した内容が入っていないことを示す
  - placeOrder では、届け日が範囲の外のときは deliveryDateOutOfRange だけを返す。invalidInput の outOfRange は checkOrder だけが返す
  - quoteChanged は、価格か構成（materialId と quantity の組）が違うときだけ返す。花束と花材の名前だけが違うときは受け付け、花束の名前は今のものを写す
  - 画面は、ふだんは materials を示さない。quoteChanged のときだけ、価格は price の前と今を、構成は materials の前と今を、花材の名前と本数で示す（AC2.4.4）
  - checkOrder も placeOrder も、花材が足りない見込みを確かめず、答えにも入れない
  - checkOrder は何も保存しない
  - orderNumber は、取り消した受注を含めて重ならない
  - 住所、電話番号、名前、メールアドレス、メッセージを、アドレスと記録に出さない
  - 以下は U4 の機能の設計で足した決まり
  - placeOrder の invalidInput も、checkOrder と同じ決まりで required、tooLong、badFormat を返す。届け日の範囲の外は、今のとおり deliveryDateOutOfRange だけで返し、outOfRange は返さない
  - placeOrder は、同じ submissionKey の受注を探したあとで、入力の値の決まりをすべて確かめ直す。順は、送り直し、入力の値、届け日、花束、価格と構成
  - recipient.phone と customer.phone は、前後の空白を除いて、半角の数字とハイフンだけでできていて、数字が 10 個か 11 個のもの。ハイフンの位置と数は見ない。違えば badFormat。入力されたとおり保存する
  - customer.email は、入力があるときだけ確かめる。limits を超えれば tooLong、@ が 1 つでない、@ の前か後が空、空白を含むときは badFormat
  - limits の文字数は、前後の空白を除き、改行の形をそろえたあとの、見た目の 1 文字を 1 と数える。改行も 1 文字と数える
  - 改行は recipient.address と message だけで受け付ける。ほかの欄の改行と、改行のほかの制御の文字は badFormat
  - 1 つの欄には誤りを 1 つだけ返す（required、tooLong、badFormat の順で最初のもの）。並びは、deliveryDate、recipient.name、recipient.address、recipient.phone、message、customer.name、customer.phone、customer.email の順
  - この決まりは Ordering の 1 か所に置き、U8 の電話注文も同じ決まりを使う
  - 以下は U4 の機能の設計の見直しで足した決まり
  - getInputRules（since U4）は、読むだけの操作。input はなく、outcomes の ok は FieldRule の一覧と phone の決まり。何も保存せず、時刻に左右されない
  - FieldRule は、field（deliveryDate、recipient.name、recipient.address、recipient.phone、message、customer.name、customer.phone、customer.email のどれか。この順に並べる）、required、maxLength（見た目の文字数。上限がなければ省く）、maxCodePoints（符号の数。maxLength の 4 倍）、format（none、phone、email のどれか）、multiline（LF を受け付けるか。recipient.address と message だけ「はい」）
  - phone の決まりは、digits（10 と 11）と maxLength（20）。format は値の名前で渡し、正規表現は渡さない
  - StorefrontUI は getInputRules の答えを画面での確かめに使うだけで、受け取る側の確かめ（checkOrder、placeOrder）を省かない
  - 前後から除く文字と空白とみなす文字は、Unicode の White_Space の性質を持つ文字。U+FEFF と U+200B は含まない
  - 制御の文字は、Unicode の分類 Cc と、Zl（U+2028）、Zp（U+2029）。recipient.address と message の LF だけを受け付け、ほかは badFormat
  - recipient.phone と customer.phone は、全体が 21 文字以上なら badFormat
  - 文字の欄の符号の数が maxCodePoints を超えれば、見た目の文字数が limits の中でも tooLong
  - 以下は U4 の非機能の設計の見直しで足した決まり
  - placed に任意の項目 resent（since U4）を足す。同じ submissionKey の受注を見つけて、新しい受注を作らずに返したとき「はい」。新しい受注のときは付けない。differsFromAccepted は、resent が「はい」のときだけ付く
  - 使う側は、resent を記録の送り直しの印にだけ使う。画面の表示は、今のとおり differsFromAccepted で決める
```

## CT5 受注を見る、取り消す

```yaml
contract: CT5-order-desk
provider: Ordering
types:
  OrderSummary: [orderNumber, orderedAt, bouquetName, shippingDate, deliveryDate, recipientName, channel, status]
  OrderStatus: accepted か cancelled
  OrderDetail:
    summary: OrderSummary
    recipient: Person
    message: optional
    customer: [name, phone, email]
    price: Yen。注文時の値
    requiredMaterials: list of materialId と materialName と quantity の組。名前は今の値、本数は注文時の値
    cancelledAt: optional
    cancellation: possible か tooLate か alreadyCancelled。since U9
operations:
  listOrders:
    input:
      scope: upcoming か past。past は since U5
      deliveryDate: optional。since U5
      shippingDate: optional。since U5
      page: optional。1 から数える。1 ページは 50 件。省くと全件を返す。since U5
      now: DateTime
    outcomes:
      ok:
        orders: list of OrderSummary
        totalCount: 絞り込んだ後の全件数
        selectableDeliveryDates: その範囲に受注がある届け日の並び。since U5
        selectableShippingDates: その範囲に受注がある出荷日の並び。since U5
  getOrder:
    since: U5
    input: [orderNumber, now]
    outcomes:
      ok: OrderDetail
      notFound: なし
  cancelOrder:
    since: U9
    input: [orderNumber, now]
    outcomes:
      cancelled: なし。受注番号だけを返す。内容は移った先の S2 が getOrder で読む（BR43.5）
      alreadyCancelled: なし。受注番号だけを返す。内容は移った先の S2 が getOrder で読む（BR43.5）
      tooLate: 出荷日の当日か、過ぎている
      notFound: なし
  countOrdersUsing:
    since: U3
    input: materialId か bouquetId のどちらか 1 つ
    outcomes:
      ok: 件数。取り消した受注と過去の受注を含む
rules:
  - upcoming は、出荷日が今日以降。出荷日の近い順、同じ日は受注日時の早い順
  - past は、出荷日が昨日まで。出荷日の新しい順、同じ日は受注日時の早い順
  - deliveryDate と shippingDate の両方があれば、両方に当てはまる受注だけを返す
  - 取り消せるかは Ordering が now から決め、cancellation で返す。画面は日付から計算しない。開いている間に日付が変わったときは、cancelOrder の tooLate で断る
  - 取り消した受注も一覧に入れ、status で見分ける
  - channel と status は U1 から返す。U1 で作る受注は web と accepted だけ
  - 個人情報の扱いは CT4 と同じ
  - 得意先用の画面は、この受け渡しを使わない
  # 以下は U5 の機能の設計で足した決まり
  - listOrders の ok に、任意の項目 page（実際に返したページの番号）を足す。page を受け取ったときだけ返す。since U5
  - page は整数。0 以下なら 1 ページ目、最後のページより大きければ最後のページを返す。受注が 0 件なら 1 ページ目。page を省くと全件を返す決まりは変えない。S2 からは、StaffUI が page を必ず渡す（省いたときと読めない値は 1 にする）
  - deliveryDate は、出荷日が deliveryDate の前日の受注として探す。deliveryDate も shippingDate も、範囲に入るかは出荷日で判定し（deliveryDate はその前日）、範囲に入らない日は、指定がないものとして扱う
  - listOrders の ok に、任意の項目 appliedDeliveryDate と appliedShippingDate（実際に使った絞り込みの日）を足す。指定がないものとして扱ったときは返さない。since U5
  - selectableDeliveryDates と selectableShippingDates は、範囲だけで決め、もう一方の絞り込みには左右されない。受注がある日だけを入れ、選んだ日を足すのは使う側
  - getOrder は、受注番号の形に合わない値を、保存先を読まずに notFound で返す。requiredMaterials は、materialName の文字の順、同じなら materialId の順に並べる
```

## CT6 日ごとの出庫予定

```yaml
contract: CT6-demand
provider: Ordering
operations:
  getDemand:
    input:
      from: Date
      to: Date
    outcomes:
      ok: list of materialId と shippingDate と quantity の組
rules:
  - from と to の両端を含む
  - 花材と出荷日ごとに、受注の注文時の本数を足し合わせる。同じ組は 1 つだけ返す
  - 出庫のない花材と日は返さない。使う側は 0 本と読む
  - 取り消した受注は、U1 から除く
  - 在庫の入力日より前の受注を除くのは、InventoryProjection の仕事。ここでは除かない
```

## CT7 在庫と入荷予定

```yaml
contract: CT7-inventory
provider: Inventory
types:
  Lot: [arrivedOn, quantity]
  Stock:
    materialId: Id
    lots: list of Lot。1 つもなければ 0 本
    countedAt: DateTime。在庫を入力した日時
    version: Version
  PlannedArrival: [arrivalId, expectedOn, quantity]
  ArrivalPlan:
    since: U2
    materialId: Id
    arrivals: list of PlannedArrival。日を過ぎたものも、同じ日のものも含む
    changedAt: optional。DateTime。最後に変えた日時。まだ保存がなければ、ない
    version: Version。まだ保存がなければ 0
operations:
  getStock:
    input: [materialId]
    outcomes:
      ok: Stock
      notEntered: 一度も入力していない。version は 0 として扱う
  listStocks:
    input: なし
    outcomes:
      ok: list of Stock。未入力の花材は入れない
  replaceStock:
    input: [materialId, lots, expectedVersion, now]
    outcomes:
      saved: Stock
      invalidInput: list of FieldError
      conflict: Conflict
      materialNotFound: なし
    errorKinds: [required, notNonNegativeInteger, futureDate, duplicateDate]
  getArrivalPlan:
    since: U2
    input: [materialId]
    outcomes:
      ok: ArrivalPlan
  listArrivalPlans:
    since: U2
    input: なし
    outcomes:
      ok: list of ArrivalPlan
  replaceArrivalPlan:
    since: U2
    input:
      materialId: Id
      arrivals: list of PlannedArrival。新しい行は arrivalId を省く
      expectedVersion: Version
      now: DateTime
    outcomes:
      saved: ArrivalPlan
      invalidInput: list of FieldError
      conflict: Conflict
      materialNotFound: なし
    errorKinds: [required, notNonNegativeInteger, pastDate, arrivalGone]
  receiveArrival:
    since: U2
    input:
      materialId: Id
      arrivalId: Id
      arrivedOn: Date
      quantity: Quantity
      alreadyCounted: optional。はい か いいえ
      expectedStockVersion: Version
      expectedPlanVersion: Version
      now: DateTime
    outcomes:
      received: [Stock, ArrivalPlan]
      countedAnswerRequired: countedAt
      invalidInput: list of FieldError
      stockNotEntered: なし
      arrivalGone: その予定がない。ほかの人が先に移したか、消した
      conflict:
        stock: optional。Conflict。在庫の版が違うときに入る
        plan: optional。Conflict。入荷予定の版が違うときに入る
      materialNotFound: なし
    errorKinds: [required, notNonNegativeInteger, futureDate]
  getRemaining:
    since: U3
    input: [materialId]
    outcomes:
      ok: [stockQuantity, arrivalQuantity]
  clearMaterial:
    since: U3
    input: [materialId]
    outcomes:
      cleared: なし
      stillRemaining: [stockQuantity, arrivalQuantity]
rules:
  - replaceStock は前の内容と入れ替える。足し合わせない。countedAt は now になる
  - replaceArrivalPlan と receiveArrival は、countedAt を変えない
  - replaceArrivalPlan は、日を過ぎた行が保存済みのまま変わっていなければ受け付ける。新しい行と、日か本数を直した行には、今日より前の日を認めない
  - replaceArrivalPlan は、同じ日の行を別々の予定として受け付ける。送られた番号の行が今なければ、その行を arrivalGone の誤りとし、何も保存しない
  - replaceArrivalPlan は、保存済みの行と比べる誤り（日を過ぎた行の直しと arrivalGone）を、版の番号が合うときだけ返す。合わなければ conflict を返す
  - receiveArrival は、quantity が 1 以上、arrivedOn が countedAt の日と同じか前で、alreadyCounted がなければ countedAnswerRequired を返す
  - 答えが要るとき、alreadyCounted が「はい」なら予定だけを消し、「いいえ」なら在庫に足して予定を消す。答えが要らないときは、付いていても使わず、在庫に足して予定を消す
  - receiveArrival の conflict には、stock と plan の少なくとも 1 つが入る。両方が違えば、両方が入る
  - receiveArrival は、invalidInput、materialNotFound、stockNotEntered、arrivalGone、conflict、countedAnswerRequired の順に確かめる。足した本数の上限だけは、在庫に足すと決まった最後に確かめる
  - receiveArrival で足す入荷日の Lot があれば、その本数に足す。なければ新しい Lot を作る。quantity が 0 なら、予定だけを消し、Stock は変えない。足した本数が扱える整数の上限を超えるときは、何も変えずに quantity の notNonNegativeInteger を返す
  - 在庫に足したときは Stock の version が、予定を消したときは ArrivalPlan の version が増える
  - getRemaining の arrivalQuantity は、日を過ぎた予定も数える
  - clearMaterial は、0 本の在庫の記録と、0 本の入荷予定の行を両方とも消す。どちらかに 1 本以上あれば、何も消さずに stillRemaining を返す
  - clearMaterial は CatalogRemoval だけが呼ぶ
```

## CT8 在庫推移

```yaml
contract: CT8-projection
provider: InventoryProjection
types:
  DayFigure:
    date: Date
    demand: Quantity。出庫予定
    available: Quantity。1 日の終わりの見込み。不足があれば 0
    shortage: Quantity。前の日からの持ち越しを含む
    arrival: Quantity。入荷予定。since U6
    discard: Quantity。廃棄予定。since U6
  LotFigure:
    since: U6
    source: stock か planned
    arrivedOn: Date
    quantity: stock は、今日の朝の時点で残っているはずの本数。期限切れは除き、今日の廃棄と今日の出庫は、まだ引かない。planned は、その日に入荷する本数の合計
    lastUsableDate: Date
  MaterialProjection:
    materialId: Id
    name: 文字
    stockEntered: はい か いいえ
    countedAt: stockEntered が「はい」のとき必須
    stale: countedAt が今日でないとき「はい」。since U6
    days: list of DayFigure。今日から days 日分。日を飛ばさない
    expired: Quantity。期限切れ。since U6
    unconfirmedArrivals: list of expectedOn と quantity の組。since U6
    lots: list of LotFigure。since U6
operations:
  getProjection:
    input:
      days: 7 か 30。30 は since U6
      onlyProblems: はい か いいえ。不足か廃棄のある花材だけにする。since U6
      now: DateTime
    outcomes:
      ok:
        materials: list of MaterialProjection
        unenteredWithDemand: 整数。在庫が未入力で、期間の中に出庫予定がある花材の数。since U6
        anyMaterial: はい か いいえ。絞り込みによらず、登録した花材が 1 つでもあるか。since U6
rules:
  - 計算の手順は requirements の FR4 のとおり。計算の例 1 から例 3 と一致する
  - stockEntered が「いいえ」のとき、days には date と demand だけが入り、ほかの本数は入れない。0 で埋めない
  - stockEntered が「いいえ」のとき、expired は入れず、lots は空、stale は「いいえ」とする。unconfirmedArrivals は入れる
  - unconfirmedArrivals と lots に、0 本のものは入れない。planned は、示している期間に届く分だけを、同じ日は 1 つに合わせて入れる
  - unenteredWithDemand は、onlyProblems がどちらでも同じ値を返す
  - anyMaterial は、onlyProblems がどちらでも同じ値を返す。花材がないときに「花材がまだありません」を示すために使う
  - 花材の一覧だけの形だった答えを、U6 で materials と unenteredWithDemand の組に変えた。使う側は在庫推移の画面だけ
  - U1 では arrival、discard、expired、unconfirmedArrivals、lots、stale を入れない。画面は、ない項目を 0 と示さない
  - U6 から、不足、廃棄、そのほかの順に並べ、同じまとまりの中は登録した順にする。U1 では登録した順だけで並べる。期間は days で決める
  - 結果は保存しない。呼ばれるたびに計算する
  - 発注数の提案を入れない
```

## CT9 ログインと、ログイン中かの確かめ

```yaml
contract: CT9-staff-access
provider: StaffAccess
types:
  Session:
    sessionId: 推測できない文字
    displayName: 文字
    expiresAt: DateTime。操作がなければログアウトする日時。since U7
operations:
  login:
    input: [loginName, password, now]
    outcomes:
      loggedIn: Session
      rejected: ログイン名かパスワードが違う。どちらかは返さない。利用を停止した人も同じ
      suspended: 続けて誤ったため止めている。since U7
  checkSession:
    input: [sessionId, now]
    outcomes:
      active: Session
      expired: 30 分操作がなかった。since U7
      notLoggedIn: なし
  checkExpiry:
    since: U7
    input: [sessionId, now]
    outcomes:
      active: 使えなくなるまでの長さ。最後に操作した日時は変えない
      ended: 30 分の時間切れか利用の停止で、ログイン中の状態を終わらせた。どちらかは示さない
      notLoggedIn: なし
  logout:
    input: [sessionId]
    outcomes:
      loggedOut: すでにログアウトしていても同じ
  registerStaff:
    input: [loginName, displayName, password, now]
    outcomes:
      registered: なし
      invalidInput: list of FieldError
      alreadyExists: since U7
    errorKinds: [required, tooShort]
  resetPassword:
    since: U7
    input: [loginName, password, now]
    outcomes:
      reset: なし
      invalidInput: list of FieldError
      notFound: なし
    errorKinds: [required, tooShort]
  disableStaff:
    since: U7
    input: [loginName]
    outcomes:
      disabled: なし
      notFound: なし
rules:
  - ログインの画面を除くスタッフ用の画面と操作は、どれも最初に checkSession を呼ぶ
  - active 以外の答えは、知らない種類も含めて、すべて使わせない
  - active のとき、最後に操作した日時を now に進め、進めたあとの expiresAt を返す
  - 2 分前の知らせは、画面が手元の expiresAt だけを見て出す。知らせるために checkSession を呼ばない
  - 知らせの窓の「続けて使う」は checkSession を呼ぶ。active なら、新しい expiresAt から数え直す
  - 画面の時計が終わる時刻に着いたとき、ほかのタブから「終わった」を受けたときは、checkExpiry を呼ぶ。延ばさない（since U7）
  - パスワードは 12 文字以上。短いときは tooShort を返す
  - suspended は、登録のないログイン名でも同じように返す
  - U1 の registerStaff は、同じログイン名があれば何も変えず、故障として知らせる。U7 で alreadyExists に変える
  - registerStaff、resetPassword、disableStaff は、管理用のコマンドだけが呼ぶ。画面からは呼ばない
  - パスワードと sessionId を、記録とアドレスに出さない
```

## Contract ownership rules

- 受け渡しの意味は、答えを返す側の部品が決めます。文書の正本は、このファイルです
- 使う側は、相手の保存したデータを直接読み書きしません。必ず、この一覧の操作を通します
- **足す変更**（新しい操作、任意の項目）は、このファイルとコードを同じ変更で直して進めます。使う側は、知らない項目を無視します
- **変える変更**（名前、意味、必須かどうか、並び順）と**減らす変更**は、先に依頼者の承認を得ます。使う側もすべて同じ変更で直し、古い形は残しません
- 答えの種類（outcomes）と誤りの種類（errorKinds）を新しく足すことは、使う側の見分けが要るため、変える変更として扱います。この一覧に `since` 付きで書いてあるものは承認済みとして、その単位で足せます
- 受け渡しごとに、約束を確かめる試験を、答えを返す側の単位が作ります。広げる単位は、前の単位の試験を通したまま足します

## うまくいかないとき

| 起きること | 返し方 | 使う側の動き |
| :--- | :--- | :--- |
| 入力の誤り | `invalidInput` | 欄のそばと、画面の先頭に直し方を示す。入力は残す |
| 先に変更があった | `conflict` | 今の内容と自分の入力を並べて示す（NFR4） |
| 業務の決まりで断った | `inUse`、`tooLate`、`notOrderable` など | 理由と、次にできることを示す |
| 保存先が使えないなどの故障 | 故障の知らせ（CT1 の `fault`） | 記録を残し、入力を残したまま、もう一度試すように示す（NFR11） |
| 注文の結果が分からない | 答えが届かない | 同じ submissionKey で送り直す。受注は 1 件だけになる（FR2.9） |

## Open questions

どれも、単位の分け方と、上の操作の一覧は変えません。

| Contract | Question | Blocks |
| :--- | :--- | :--- |
| CT1 | 花材と花束の「最後に変えた日時」。在庫は U1、入荷予定は U2 から持つと決めた。残りは、変更を作る単位で足す。U3 の機能の設計で、花材と花束に足した（解決済み） | U3 |
| CT3、CT4、CT7 | いくつかの保存をひとまとまりにする方法。Functional Design と NFR Design で決める | U1、U2、U3 |
| CT9 | 利用を停止したスタッフがログイン中のとき、`checkSession` が何を返すか。要件に書かれていない | U7 |
| CT9 | ログインを止める 15 分の終わりの境目（ストーリーのレビューの R-10） | U7 |

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | CT5 の `cancelOrder` の `cancelled` と `alreadyCancelled` から OrderDetail を除き、受注番号だけを返すことにした（減らす変更。U9 で初めて作る操作で、使う側の部品はまだない） | U9 の機能の設計の BR43.5、NFR Design の Q12。承認は依頼者の指示（d7787c0d）で進め、U9 のコードの最後の承認で依頼者に見てもらう |
