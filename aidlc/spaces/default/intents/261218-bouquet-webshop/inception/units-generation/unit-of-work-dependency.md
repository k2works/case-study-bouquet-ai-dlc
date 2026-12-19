# ユニットの依存（Unit Dependencies）

矢印は「先に要る」関係です。どれを先に作るかのおすすめや日程は、ここには書きません（Delivery Planning で決めます）。ユニットの中身は `unit-of-work.md` にあります。

## 機械が読む形

```yaml
units:
  - name: u1-walking-skeleton
    kind: service
    depends_on: []
  - name: u2-accounts
    kind: service
    depends_on: [u1-walking-skeleton]
  - name: u3-catalog
    kind: service
    depends_on: [u1-walking-skeleton, u2-accounts]
  - name: u4-ordering
    kind: service
    depends_on: [u1-walking-skeleton, u2-accounts]
  - name: u5-inventory
    kind: service
    depends_on: [u1-walking-skeleton, u2-accounts]
  - name: u6-stock-projection
    kind: service
    depends_on: [u4-ordering, u5-inventory]
  - name: u7-operations-tools
    kind: service
    depends_on: [u2-accounts, u4-ordering]
  - name: u8-phone-order
    kind: service
    depends_on: [u4-ordering]
  - name: u9-stock-chart
    kind: ui
    depends_on: [u6-stock-projection]
```

## 図

```mermaid
graph LR
  U1["U1 最初に通す版"] --> U2["U2 アカウントと役割"]
  U1 --> U3["U3 商品"]
  U2 --> U3
  U1 --> U4["U4 注文と受注"]
  U2 --> U4
  U1 --> U5["U5 在庫と入荷予定の入力"]
  U2 --> U5
  U4 --> U6["U6 在庫推移"]
  U5 --> U6
  U2 --> U7["U7 手順書の道具"]
  U4 --> U7
  U4 --> U8["U8 電話注文"]
  U6 --> U9["U9 在庫推移のグラフ"]
```

図の矢印は、先に要るユニットから、それを使うユニットへ向いています。

## 依存の理由

| ユニット | 先に要るもの | 理由 |
| :--- | :--- | :--- |
| U1 | なし | 最初の土台 |
| U2 | U1 | 会員登録とログインの最小限の版に、決まりを足す |
| U3 | U1、U2 | 商品の登録の最小限の版に足す。役割に応じたメニューと、使えない画面の動きを使う |
| U4 | U1、U2 | 注文の最小限の版に足す。役割に応じたメニューと、ログインの期限の動きを使う |
| U5 | U1、U2 | 単品と、役割に応じたメニュー、ログインの期限の動きを使う |
| U6 | U4、U5 | 出庫予定の集計と、在庫・入荷予定を読む |
| U7 | U2、U4 | アカウントの停止と期限の決まりを使う。受注の取り消しと状態を見て、個人情報を消す |
| U8 | U4 | 届け日と受注の決まりを使う |
| U9 | U6 | 在庫推移の値からグラフを描く |

U3 と U4 の間に依存はありません。届け日の計算に使うリードタイムと、確定のときに見る販売状態は、U1 が作るデータにあります。U4 のテストは、その値をテスト用のデータで用意します。

## 同時に作れる組み合わせ

- U2 が終わると、U3、U4、U5 は、どの順でも、同時にでも作れます。
- U4 と U5 が終わると U6 を、U4 が終わると U7 と U8 を作れます。U6、U7、U8 は互いに依存しません。
- U3、U4、U5 を同時に作るときは、共通のメニューを同時に書き換えることがあります。

## ユニットどうしの受け渡し

すべて同じプログラムの中での直接の呼び出しです。詳しい形は Contract Design で決めます。

| 受け渡すもの | 作る側 | 使う側 |
| :--- | :--- | :--- |
| 操作者の確認と、入口で断る仕組み | U1 | U2〜U6、U8 |
| 役割に応じたメニューと画面の動き、ログインの期限 | U2 | U3〜U6、U8 |
| 単品の日数の計算、花束の内容、受注への写し | U1 | U3、U4、U5、U6、U8 |
| 単品ごと、出荷日ごとの出庫予定 | U4 | U6 |
| 数えた在庫と入荷予定 | U5 | U6 |
| 受注の作成と、届け日の範囲 | U4 | U8 |
| 道具だけが使う入口（アカウント） | U7 | U7 のコマンド |
| 道具だけが使う入口（受注の個人情報の消去） | U7 | U7 のコマンド |
| 在庫推移の値 | U6 | U9 |

## 最初に通す版（Walking Skeleton）

U1 は、依存のないただ 1 つのユニットなので、必ず最初に作られます。開発用の初期データと、自分が作る画面だけで、単品の登録、花束の登録、会員登録、注文、受注一覧での確認までを通せます。後のユニットは要りません。

## Sources

- `inception/domain-design/components.md`（部品の依存）、`inception/domain-design/decisions.md`
- `inception/user-stories/stories.md`（「先に要るもの」）
- `inception/requirements-analysis/requirements.md`
