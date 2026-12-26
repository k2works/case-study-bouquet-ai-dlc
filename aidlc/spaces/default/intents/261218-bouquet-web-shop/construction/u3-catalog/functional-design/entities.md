# データの設計：U3 花材と花束

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U3 で使うデータを決めます。もとにしたのは、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT1、CT2、CT3、CT5、CT7、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR1 と、[質問の回答](functional-design-questions.md)です。値の決まりの詳しい動きは [rules.md](rules.md) にあります。

使う技術には依りません。下の一覧が正本です。U3 は、[U1](../../u1-walking-skeleton/functional-design/entities.md) の Material と Bouquet に、最後に変えた日時と写真を足します。RecipeLine は変えません。受注、在庫、入荷予定のデータは、U1 と [U2](../../u2-inventory/functional-design/entities.md) のまま読むだけで、形を変えません。

2026-12-23 依頼者の指示で変更：測った値 プログレッシブの JPEG 5,000 万画素 173.5 MB、1,200 万画素 61.4 MB、2,000 万画素 80.5 MB。BouquetPhoto の画素数の決まりを、プログレッシブの JPEG は 12,000,000 以下にした。保存する列は変えていない。

2026-12-25 Build and Test の戻し（NFR2.9）で変更：1 枚あたりのメモリーが全体の測りで 64.8 MB になり、64 MB の基準を超えたため、プログレッシブの JPEG の画素数の上限を 1,200 万画素（12,000,000）から 1,000 万画素（10,000,000）に下げた。基準の 64 MB、5 MB、ふつうの形式の 5,000 万画素は変えていない。2026-12-23 の記録（案 A、測った値）は、そのときの決定として残す。

## Entities

```yaml
entities:
  - name: Material
    term: 花材
    owned_by: ProductCatalog
    description: 花束の材料になる花や葉。U1 の形に、最後に変えた日時を足す
    attributes:
      - {name: materialId, type: Id, required: true, unique: true, note: 部品が決め、あとから変えない}
      - {name: name, type: 文字, required: true, unique: true, min_length: 1, max_length: 50, constraints: 前後の空白を除いて保存し、除いた形で比べる（BR18.1、BR18.2）}
      - {name: shelfLifeDays, type: 整数, required: true, min: 1, max: 扱える整数の上限, note: 品質維持日数。直すと、すでに入荷した分も新しい日数で計算する（BR18.5）}
      - {name: registeredOrder, type: 整数, required: true, unique: true, min: 1, note: 登録した順。直しても変えない}
      - {name: changedAt, type: 日時（日本時間）, required: false, note: 最後に直した日時。登録したまま一度も直していなければ、ない。since U3}
      - {name: version, type: 整数, required: true, default: 1, min: 1, note: 直すたびに 1 増える}
    constraints:
      - 名前は、前後の空白を除いた文字がすべて同じものを 2 つ持たない（Q7）

  - name: Bouquet
    term: 花束
    owned_by: ProductCatalog
    description: 得意先が選ぶ商品。U1 の形に、写真、写真の説明、最後に変えた日時を足す
    attributes:
      - {name: bouquetId, type: Id, required: true, unique: true, note: 部品が決め、あとから変えない}
      - {name: name, type: 文字, required: true, min_length: 1, max_length: 50, constraints: 前後の空白を除いて保存する。ほかの花束と同じ名前でもよい（FR1.4）}
      - {name: price, type: 整数（税込みの円）, required: true, min: 1, max: 扱える整数の上限}
      - {name: recipe, type: RecipeLine の並び, required: true, min_items: 1, note: 入力した順}
      - {name: listed, type: はい・いいえ, required: true, note: 商品一覧に出すか}
      - {name: photo, type: BouquetPhoto, required: false, note: 1 枚まで。since U3}
      - {name: photoDescription, type: 文字, required: photo があるとき, min_length: 1, max_length: 100, constraints: 前後の空白を除いて保存する。photo がないときは持たない（BR20.3、Q6）。since U3}
      - {name: registeredOrder, type: 整数, required: true, unique: true, min: 1, note: 登録した順。直しても変えない}
      - {name: changedAt, type: 日時（日本時間）, required: false, note: 最後に直した日時。since U3}
      - {name: version, type: 整数, required: true, default: 1, min: 1, note: 直すたびに 1 増える。写真だけを変えたときも増える}
    constraints:
      - recipe に、同じ花材は 1 回だけ入る
      - recipe の花材は、どれも今ある Material を指す
      - photo と photoDescription は、両方あるか、両方ないかのどちらか

  - name: RecipeLine
    term: 構成の行
    owned_by: ProductCatalog
    description: 花束の中の値。単独では存在しない。U1 のまま
    attributes:
      - {name: materialId, type: Id, required: true, references: Material}
      - {name: quantity, type: 整数, required: true, min: 1, max: 扱える整数の上限}

  - name: BouquetPhoto
    term: 花束の写真
    owned_by: ProductCatalog
    description: 花束の中の値。単独では存在せず、花束と一緒に保存し、一緒に消える（Q2）
    attributes:
      - {name: format, type: 文字, required: true, allowed: [jpeg, png, webp], note: ファイルの名前ではなく、中身の先頭の印から決める（BR20.1）}
      - {name: bytes, type: バイトの並び, required: true, note: 受け取ったまま持つ。作り直さない}
      - {name: byteSize, type: 整数, required: true, min: 1, max: 5000000}
      - {name: width, type: 整数, required: true, min: 1, note: 画像として読めたことの証。示すときに使う}
      - {name: height, type: 整数, required: true, min: 1}
    constraints:
      - width と height を掛けた画素数は、プログレッシブの JPEG が 10,000,000 以下、それ以外が 50,000,000 以下（BR20.1、Q8）
      - JPEG と PNG は画像の全体を読み解けたもの、WebP はファイルの組み立てが合うもの（BR20.1）

  - name: RemovalCheck
    term: 消せるかの確かめ
    owned_by: CatalogRemoval
    description: 花材か花束を消せるかを確かめた結果。保存しない。確かめるたびに作る
    attributes:
      - {name: target, type: 文字, required: true, allowed: [material, bouquet]}
      - {name: outcome, type: 文字, required: true, allowed: [removable, inUse, notFound]}
      - {name: bouquetNames, type: 文字の並び, required: target が material で outcome が inUse のとき, min_items: 0, note: その花材を構成に入れている花束の名前。登録した順}
      - {name: orderCount, type: 整数, required: outcome が inUse のとき, min: 0, note: 受注の件数。取り消したものと過去のものを含む}
      - {name: remainingStock, type: 整数, required: target が material で outcome が inUse のとき, min: 0, note: 在庫の本数の合計}
      - {name: remainingArrivals, type: 整数, required: target が material で outcome が inUse のとき, min: 0, note: 入荷予定の本数の合計。日を過ぎた予定も数える}
    constraints:
      - outcome が inUse のとき、花材では、bouquetNames が 1 つ以上、orderCount、remainingStock、remainingArrivals のどれかが 1 以上になる。花束では、orderCount が 1 以上になる

  - name: PendingPhoto
    term: 預かった写真
    owned_by: StaffUI
    description: >
      花束の保存の前に、選んだ写真を受け取って確かめ、一時的に預かったもの（Q1）。業務のデータではない。
      保存先には残さず、アプリの中だけで持つ。アプリを起動し直すと消える
    attributes:
      - {name: photoToken, type: 推測できない文字, required: true, unique: true, note: 画面は、この番号だけを持って花束の保存に送る}
      - {name: sessionId, type: 文字, required: true, references: StaffSession, note: 預けたログイン中の状態。ほかの人の写真は使えない}
      - {name: staffId, type: 番号, required: true, references: Staff, note: 預けたスタッフ。ログインし直したときに、前の状態の分を捨てるために使う（BR20.5）}
      - {name: screenUnreadable, type: 真偽, required: true, default: false, note: 画面の確かめで読めなかった印。真なら使えない写真として扱う（BR20.2）}
      - {name: format, type: 文字, required: false, allowed: [jpeg, png, webp], note: 使えない写真では持たない}
      - {name: bytes, type: バイトの並び, required: true, note: 使えない写真も、保存のときに同じ誤りを返すために持つ（BR20.2）。画面は 5,000,001 バイトまでしか送らない}
      - {name: checkResult, type: checkPhoto の答え, required: true, note: ok か、invalidInput の誤りの一覧}
      - {name: fileName, type: 文字, required: true, max_length: 255, note: 選んだファイルの名前。別の頭で受け取る。届かなければ「選んだファイル」。誤りの文と、預かった写真の表示だけに使う。保存せず、アドレスと記録に出さない（BR20.8）}
      - {name: receivedAt, type: 日時（日本時間）, required: true}
    constraints:
      - 1 つのログイン中の状態につき、最後に預けた 1 枚だけを持つ（BR20.5）
      - 預けたログイン中の状態のほかには、取り出させも示させもしない（BR20.8）
      - ログアウト、同じスタッフのログインし直し、期限切れの掃除、起動し直しで捨てる（BR20.5）

relationships:
  - {from: Bouquet, to: RecipeLine, cardinality: 1 対 1 以上, direction: Bouquet が RecipeLine を持つ}
  - {from: RecipeLine, to: Material, cardinality: 0 以上 対 1, direction: RecipeLine が Material を番号で指す}
  - {from: Bouquet, to: BouquetPhoto, cardinality: 1 対 0 か 1, direction: Bouquet が BouquetPhoto を持つ}
  - {from: RemovalCheck, to: Material, cardinality: 0 以上 対 0 か 1, direction: RemovalCheck が Material を番号で指す}
  - {from: RemovalCheck, to: Bouquet, cardinality: 0 以上 対 0 か 1, direction: RemovalCheck が Bouquet を番号で指す}
  - {from: PendingPhoto, to: StaffSession, cardinality: 0 か 1 対 1, direction: PendingPhoto が StaffSession を番号で指す}
```

## まとめ

| データ | U1 から | U3 で足すもの |
| :--- | :--- | :--- |
| Material（花材） | 名前、品質維持日数、登録した順、版の番号 | 最後に変えた日時。名前の 50 文字と重なりの決まり |
| Bouquet（花束） | 名前、価格、構成、出すか、登録した順、版の番号 | 写真、写真の説明、最後に変えた日時。名前の 50 文字の決まり |
| RecipeLine（構成の行） | 花材と本数 | なし |
| BouquetPhoto（花束の写真） | なし | すべて。花束と一緒に、業務データと同じ保存先に入れる |
| RemovalCheck（消せるかの確かめ） | なし | すべて。保存しない |
| PendingPhoto（預かった写真） | なし | すべて。スタッフ用の画面の側で、アプリの中だけに持つ |

- 花材と花束を消すと、その行はなくなります。消したことの記録は残しません。消せるのは、受注にも、花束にも、在庫と入荷予定にも使われていないものだけなので、消しても、ほかのデータが指す先がなくなりません（BR21.1、BR21.2）
- 花材を消すときは、0 本の在庫の記録と、0 本の入荷予定の行も一緒に消えます。これは Inventory のデータで、CatalogRemoval が Inventory に頼んで消します（CT7 の clearMaterial）
- 受注が持つ花束名、価格、花材の本数は、注文時の値の写しです（U1 の Order）。花束を直しても変わりません（FR1.7）
- 得意先の個人情報は、受け取りも返しもしません。Ordering から受け取るのは、受注の件数だけです（CT5 の countOrdersUsing）

### 部品の一覧との違い

| 違い | 理由 |
| :--- | :--- |
| Bouquet の `photo` を、形式、中身、大きさ、幅、高さを持つ値（BouquetPhoto）にした | 形式は中身から決め、画像として読めたことを残すため（R-01） |
| 写真の保存先を、業務データと同じ場所にした | 花束と写真が 1 回の保存で一緒に変わるようにするため（Q2）。部品の一覧の「写真の保存先」は、業務データの保存先と同じものになる |
| StaffUI に、保存しない PendingPhoto を置いた | 誤りや先の変更で画面が戻っても、選んだ写真を消さないため（Q1）。業務の決まりは持たず、写真の確かめは ProductCatalog に頼む（CT3 の checkPhoto） |
| CatalogRemoval に、保存しない RemovalCheck を置いた | 確認の窓を開く前に、消せない理由を示すため（Q3） |

後の単位がデータの形を足すときと同じく、U3 でも、架空のデータから作り直します。古いデータを移す仕組みは作りません（NFR13）。
