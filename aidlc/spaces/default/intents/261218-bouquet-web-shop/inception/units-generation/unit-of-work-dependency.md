# 作る単位の依存関係

[作る単位](unit-of-work.md)のうち、どれがどれを必要とするかを示します。もとにしたのは、部品の一覧（components）、判断の記録（decisions）、要件（requirements）、ストーリー（stories）です。

「必要とする」は、相手のコードがないと、自分のコードか試験が動かないという意味です。このほかに、作る順番を 1 つに決めるための「順番のための矢印」を、Delivery Planning のステージで 5 本足しました。2 つは分けて書きます。

## 依存関係の図

```mermaid
flowchart TD
    U1["U1 細く通す"] --> U2["U2 在庫と入荷予定"]
    U1 --> U3["U3 花材と花束"]
    U2 --> U3
    U1 --> U4["U4 WEB 注文"]
    U3 --> U4
    U1 --> U5["U5 受注の確認"]
    U1 --> U6["U6 在庫推移"]
    U2 --> U6
    U1 --> U7["U7 ログインとスタッフの管理"]
    U4 --> U8["U8 電話注文"]
    U5 --> U8
    U5 --> U9["U9 キャンセル"]
    U6 -.-> U3
    U4 -.-> U5
    U5 -.-> U7
    U7 -.-> U8
    U8 -.-> U9
```

実線の矢印は、先に要る単位から、それを使う単位に向けています。点線は、順番のための矢印です。実線を文章で表すと、次のとおりです。U1 は何も必要とせず、ほかのすべての土台になります。U2、U5、U7 は U1 だけを必要とします。U3 と U6 は U2 も必要とします。U4 は U3 も必要とします。U8 は U4 と U5 を、U9 は U5 を必要とします。

## 機械で読む依存関係

作る順番は、この一覧から決まります。必要とする単位と、順番のための矢印の両方を入れています。

```yaml
units:
  - name: u1-walking-skeleton
    kind: service
    depends_on: []
  - name: u2-inventory
    kind: service
    depends_on: [u1-walking-skeleton]
  - name: u3-catalog
    kind: service
    depends_on: [u1-walking-skeleton, u2-inventory, u6-projection]
  - name: u4-web-order
    kind: service
    depends_on: [u1-walking-skeleton, u3-catalog]
  - name: u5-order-desk
    kind: service
    depends_on: [u1-walking-skeleton, u4-web-order]
  - name: u6-projection
    kind: service
    depends_on: [u1-walking-skeleton, u2-inventory]
  - name: u7-staff-access
    kind: service
    depends_on: [u1-walking-skeleton, u5-order-desk]
  - name: u8-phone-order
    kind: service
    depends_on: [u4-web-order, u5-order-desk, u7-staff-access]
  - name: u9-order-cancel
    kind: service
    depends_on: [u5-order-desk, u8-phone-order]
```

## 順番のための矢印

コードは必要としませんが、決めた順番で作るために足した矢印です。理由は、Delivery Planning の「順番の理由とリスク」（risk-and-sequencing-rationale）にあります。順番を変えるときは、この 5 本だけを見直します。

| 先に作る単位 | 後に作る単位 | 理由 |
| :--- | :--- | :--- |
| U6 | U3 | 一番不確かな在庫推移を、早めに確かめる |
| U4 | U5 | 注文がそろった形で入るようになってから、探す画面を仕上げる |
| U5 | U7 | 入り口は U1 にあるため、残りは Must の最後でよい |
| U7 | U8 | Should は、Must のあとに作る |
| U8 | U9 | バックログの順に合わせる |

## 必要とする理由

| 単位 | 必要とする単位 | 理由 |
| :--- | :--- | :--- |
| U2 | U1 | 花材、現在の在庫の保存、S4 の枠 |
| U3 | U1 | 花材と花束の登録、受注の保存 |
| U3 | U2 | 花材を消せるかの確かめで、入荷予定を見る（AC1.1.5、AC1.1.7） |
| U4 | U1 | 注文の一通りの流れ |
| U4 | U3 | 商品一覧の写真（AC2.1.1）と、確かめている間に花束が直されたときの表示（AC2.4.4） |
| U5 | U1 | 受注の保存と、S2 の一覧 |
| U6 | U1 | 在庫推移の画面と、簡単な計算、出庫予定 |
| U6 | U2 | 入荷予定と、「入荷した」のあとの在庫 |
| U7 | U1 | ログインの入り口と、スタッフの保存 |
| U8 | U4 | 入力の検査と確定。WEB の注文と同じものを使う（AC6.1.4） |
| U8 | U5 | 受注一覧の目印の欄 |
| U9 | U5 | 受注の内容の表示と、目印の欄 |

U8 と U9 も、U5 や U4 を通して U1 を使います。

U9 と U3 の間には、依存がありません。取り消した受注があると消せないこと（AC1.1.5、AC1.3.3）は、U1 で作る受注の「状態」に取り消しの値を入れたデータで、U3 の中で試せます。

## 単位の間の受け渡し

受け渡しは、すべて 1 つのアプリの中の呼び出しです（ADR-007）。

| 受け渡し | 出す部品（作る単位） | 使う部品（作る単位） |
| :--- | :--- | :--- |
| 花束の今の内容 | ProductCatalog（U1、U3） | Ordering（U1、U4、U8） |
| 花材の名前と品質維持日数 | ProductCatalog（U1、U3） | InventoryProjection（U1、U6）、Ordering（U5） |
| 日ごとの出庫予定 | Ordering（U1、U9） | InventoryProjection（U1、U6） |
| 在庫、入荷予定、入力した日時 | Inventory（U1、U2） | InventoryProjection（U1、U6） |
| 使われているかの回答と、片づけ | Ordering、Inventory（U3 で足す） | CatalogRemoval（U3） |
| 注文の検査と確定 | Ordering（U1、U4） | StorefrontUI（U1、U4）、StaffUI（U8） |
| ログイン中かの確かめ | StaffAccess（U1、U7） | StaffUI（すべてのスタッフ用の画面） |

受け渡しの形は、Contract Design のステージで決めます。

## 同時に作れる単位

コードの上では、依存がない単位どうしは同時に作れます。ただし、確かめる人が 1 人なので、同時には作らず、1 つずつ作ると決めました。

- U1 のあと：U2、U5、U7
- U2 のあと：U3 と U6
- U4 と U5 のあと：U8。U9 は、U5 のあとならいつでも

必要とする単位だけを見ると、正しい順番はいくつもあります。その中から、U1、U2、U6、U3、U4、U5、U7、U8、U9 の順に決めました。同じ画面に手を入れる単位（S2 の U8 と U9 など）を同時に作るときは、あとから合わせる手間が要ります。

## 最初に動く単位

依存関係をたどると、最初になるのは U1 だけです。U1 は、ほかの単位がなくても次の流れを本物の保存と画面で動かせます。

1. 管理用のコマンドでスタッフを登録し、ログインする
2. 花材「バラ（赤）」と、それを 5 本使う花束を登録し、在庫 30 本を入力する
3. ログインせずに花束を注文し、受注番号を受け取る
4. 受注一覧に、その受注が載っていることを見る
5. 在庫推移で、出荷日の見込みが 30 本から 25 本に減ることを見る

この流れを、依頼者が動かして確かめ、承認してから、ほかの単位に進みます（team-practices）。
