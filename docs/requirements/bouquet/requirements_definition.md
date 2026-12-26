---
type: Requirements
title: "要件定義 - フレール・メモワール WEB ショップシステム"
description: "フレール・メモワール WEB ショップシステムの要件を、RDRA 2.0 の 4 層（システム価値・外部環境・境界・システム）で整理した要件定義の初稿。未確定事項 12 件を含む。"
tags: [requirements]
status: draft
generated: { by: claude-code/claude-sonnet-5-5, at: 2026-12-26T11:35:04Z }
---

# 要件定義 - フレール・メモワール WEB ショップシステム

RDRA 2.0 の 4 層（システム価値 → システム外部環境 → システム境界 → システム）で、フレール・メモワール WEB ショップシステムの要件を整理します。入力は [ビジネスアーキテクチャ](../../strategy/business_architecture.md) と [インセプションデッキ](../../strategy/inception_deck.md) です。

入力から読み取れなかった事項は仮定で埋めず、末尾の [未確定事項](#未確定事項) にまとめています。

## システム価値

### システムコンテキスト

```plantuml
@startuml

title システムコンテキスト図 - WEB ショップシステム

left to right direction

actor "得意先" as customer
actor "受注スタッフ" as order_staff
actor "仕入スタッフ" as purchase_staff
actor "フローリスト" as florist
actor "経営者" as owner
actor "仕入先" as supplier

usecase "WEB ショップシステム" as system
note top of system
  「新鮮な花を大切な記念日に」を、
  受注が増えても実現し続ける。
  受注から出荷までの業務を効率化し、
  在庫推移の可視化で廃棄ロスを最小化する。
  リピーターが簡単に注文できるようにする。
end note

customer -- system
order_staff -- system
purchase_staff -- system
florist -- system
system -- owner
system -- supplier

@enduml
```

| アクター | 種別 | システムとの関わり |
| :--- | :--- | :--- |
| 得意先 | 社外・利用者 | 花束を注文し、届け日を変更し、過去の届け先を再利用する |
| 受注スタッフ | 社内・利用者 | 受注を確認し、届け日変更の可否を判断する |
| 仕入スタッフ | 社内・利用者 | 在庫推移を見て発注を判断し、入荷を記録する |
| フローリスト | 社内・利用者 | 出荷日に結束する花束と、必要な花材を確認する |
| 経営者 | 社内・利害関係者 | 廃棄ロス、受注件数、利益率の改善に関心を持つ |
| 仕入先 | 社外・取引先 | 発注を受け、単品を納品する。システムを直接は操作しない |

### 要求モデル

```plantuml
@startuml

title 要求モデル図 - WEB ショップシステム

left to right direction

actor "得意先" as customer
note "記念日に確実に花束を届けたい" as c_r1
note "手間をかけずに注文したい" as c_r2
note "届け日の都合が変わったら変更したい" as c_r3
note as c_dr1 #Turquoise
  WEB から商品・届け日・届け先・
  メッセージを指定して注文できること
end note
note as c_dr2 #Turquoise
  過去の届け先をコピーして
  再注文できること
end note
note as c_dr3 #Turquoise
  届け日の変更を申し込み、
  可否をすぐに知ることができること
end note
customer -- c_r1
customer -- c_r2
customer -- c_r3
c_r1 -- c_dr1
c_r2 -- c_dr1
c_r2 -- c_dr2
c_r3 -- c_dr3

actor "受注スタッフ" as order_staff
note "増える受注を手作業なしで処理したい" as o_r1
note "届け日変更にミスなく対応したい" as o_r2
note as o_dr1 #Turquoise
  受注を一覧で確認でき、
  出荷日ごとに絞り込めること
end note
note as o_dr2 #Turquoise
  届け日変更の可否を、変更後の
  在庫推移から判断できること
end note
order_staff -- o_r1
order_staff -- o_r2
o_r1 -- o_dr1
o_r2 -- o_dr2

actor "仕入スタッフ" as purchase_staff
note "廃棄を出さない量だけ仕入れたい" as p_r1
note "花材が足りなくなる日を事前に知りたい" as p_r2
note "発注の判断は自分で行いたい" as p_r3
note as p_dr1 #Turquoise
  単品ごとに日別の在庫予定数を
  確認できること
end note
note as p_dr2 #Turquoise
  品質維持日数・購入単位・リードタイムを
  踏まえて発注を登録できること
  （自動発注はしない）
end note
purchase_staff -- p_r1
purchase_staff -- p_r2
purchase_staff -- p_r3
p_r1 -- p_dr1
p_r2 -- p_dr1
p_r3 -- p_dr2

actor "フローリスト" as florist
note "結束に必要な花材が確実に揃っていてほしい" as f_r1
note as f_dr1 #Turquoise
  出荷日ごとに、結束する花束と
  必要な単品の数量を確認できること
end note
florist -- f_r1
f_r1 -- f_dr1

actor "経営者" as owner
note "廃棄ロスを減らして利益率を上げたい" as w_r1
note "受注キャパシティを広げたい" as w_r2
owner -- w_r1
owner -- w_r2
w_r1 -- p_dr1
w_r2 -- o_dr1

@enduml
```

#### 要求とビジネス目標の対応

| 要求 | アクター | 対応するビジネス目標（インセプションデッキ 3 章） |
| :--- | :--- | :--- |
| WEB から注文できる | 得意先 | 受注処理の効率化、受注キャパシティの拡大 |
| 過去の届け先をコピーして再注文できる | 得意先 | リピート率の向上 |
| 届け日の変更を申し込み、可否をすぐに知る | 得意先・受注スタッフ | 届け日変更対応の迅速化 |
| 受注を一覧で確認できる | 受注スタッフ | 受注処理の効率化 |
| 日別の在庫予定数を確認できる | 仕入スタッフ | 廃棄ロスの削減 |
| 発注を登録できる（判断は人が行う） | 仕入スタッフ | 廃棄ロスの削減 |
| 出荷日ごとに結束する花束と花材を確認できる | フローリスト | 受注キャパシティの拡大 |

## システム外部環境

### ビジネスコンテキスト

```plantuml
@startuml

title ビジネスコンテキスト図 - フレール・メモワール WEB ショップ事業

left to right direction

actor "得意先" as customer
actor "仕入先" as supplier

node "フレール・メモワール" {
  rectangle "店舗運営" {
    actor "フローリスト" as florist
  }
  rectangle "営業・受注" {
    actor "受注スタッフ" as order_staff
  }
  rectangle "仕入・在庫" {
    actor "仕入スタッフ" as purchase_staff
  }

  usecase "商品管理" as b_product
  usecase "受注管理" as b_order
  usecase "仕入・在庫管理" as b_purchase
  usecase "結束・出荷" as b_ship

  artifact "花束（商品）" as a_bouquet
  artifact "花材（単品在庫）" as a_item
}

customer -- b_order
b_order -- order_staff
b_product -- florist
b_purchase -- purchase_staff
b_purchase -- supplier
b_ship -- florist

b_product -- a_bouquet
b_order -- a_bouquet
b_purchase -- a_item
b_ship -- a_item
b_ship -- a_bouquet

@enduml
```

| 業務 | 説明 | 現状の成熟度 |
| :--- | :--- | :--- |
| 商品管理 | 花束の構成と単品のマスタ（品質維持日数・購入単位・リードタイム・仕入先）を定義する | 高（運用は確立。システムの基盤データとして登録が必要） |
| 受注管理 | 注文の受付、届け日変更への対応、得意先と届け先の管理 | 低 |
| 仕入・在庫管理 | 在庫推移の把握、発注、入荷 | 低〜中 |
| 結束・出荷 | 出荷日当日の結束と出荷 | 高〜中 |

### ビジネスユースケース

#### 商品管理

```plantuml
@startuml

title ビジネスユースケース図 - 商品管理

left to right direction

actor "フローリスト" as florist
actor "仕入スタッフ" as purchase_staff

agent "店舗運営" as place

usecase "単品を定義する" as buc_01
usecase "花束を商品として定義する" as buc_02

artifact "単品マスタ" as af_01
artifact "商品（花束）" as af_02
artifact "商品構成" as af_03

purchase_staff -- buc_01
florist -- buc_02

buc_01 -- place
buc_02 -- place

buc_01 -- af_01
buc_02 -- af_02
buc_02 -- af_03

@enduml
```

#### 受注管理

```plantuml
@startuml

title ビジネスユースケース図 - 受注管理

left to right direction

actor "得意先" as customer
actor "受注スタッフ" as order_staff

agent "WEB ショップ" as place

usecase "花束を注文する" as buc_03
usecase "届け日を変更する" as buc_04
usecase "得意先情報を管理する" as buc_05

artifact "受注" as af_01
artifact "届け先" as af_02
artifact "得意先" as af_03

customer -- buc_03
customer -- buc_04
order_staff -- buc_03
order_staff -- buc_04
order_staff -- buc_05

buc_03 -- place
buc_04 -- place
buc_05 -- place

buc_03 -- af_01
buc_03 -- af_02
buc_04 -- af_01
buc_05 -- af_03
buc_05 -- af_02

@enduml
```

#### 仕入・在庫管理

```plantuml
@startuml

title ビジネスユースケース図 - 仕入・在庫管理

left to right direction

actor "仕入スタッフ" as purchase_staff
actor "仕入先" as supplier

agent "仕入・在庫" as place

usecase "在庫推移を把握する" as buc_06
usecase "単品を発注する" as buc_07
usecase "入荷を受け入れる" as buc_08

artifact "在庫推移" as af_01
artifact "発注" as af_02
artifact "入荷" as af_03
artifact "花材（単品在庫）" as af_04

purchase_staff -- buc_06
purchase_staff -- buc_07
purchase_staff -- buc_08
supplier -- buc_07
supplier -- buc_08

buc_06 -- place
buc_07 -- place
buc_08 -- place

buc_06 -- af_01
buc_07 -- af_02
buc_08 -- af_03
buc_08 -- af_04

@enduml
```

#### 結束・出荷

```plantuml
@startuml

title ビジネスユースケース図 - 結束・出荷

left to right direction

actor "フローリスト" as florist
actor "得意先" as customer

agent "店舗運営" as place

usecase "花束を結束して出荷する" as buc_09

artifact "受注" as af_01
artifact "花材（単品在庫）" as af_02
artifact "花束（商品）" as af_03

florist -- buc_09
buc_09 -- customer
buc_09 -- place

buc_09 -- af_01
buc_09 -- af_02
buc_09 -- af_03

@enduml
```

#### ビジネスユースケース一覧

| ID | ビジネスユースケース | 業務 | 主アクター | リリースの段階（インセプションデッキ 10 章） |
| :--- | :--- | :--- | :--- | :--- |
| BUC-01 | 単品を定義する | 商品管理 | 仕入スタッフ | フェーズ 1（MVP） |
| BUC-02 | 花束を商品として定義する | 商品管理 | フローリスト | フェーズ 1（MVP） |
| BUC-03 | 花束を注文する | 受注管理 | 得意先 | フェーズ 1（MVP） |
| BUC-04 | 届け日を変更する | 受注管理 | 得意先 | フェーズ 3 |
| BUC-05 | 得意先情報を管理する | 受注管理 | 受注スタッフ | フェーズ 3 |
| BUC-06 | 在庫推移を把握する | 仕入・在庫管理 | 仕入スタッフ | フェーズ 1（MVP） |
| BUC-07 | 単品を発注する | 仕入・在庫管理 | 仕入スタッフ | フェーズ 2 |
| BUC-08 | 入荷を受け入れる | 仕入・在庫管理 | 仕入スタッフ | フェーズ 2 |
| BUC-09 | 花束を結束して出荷する | 結束・出荷 | フローリスト | フェーズ 2 |

### 業務フロー

#### 花束を注文する（BUC-03）の業務フロー

```plantuml
@startuml

title 業務フロー図 - 花束を注文する

|得意先|
start
partition 注文 {
  :商品（花束）を選ぶ;
  :届け日を指定する;
  :届け先を入力する（過去の届け先をコピーできる）;
  :お届けメッセージを入力する;
  :注文を確定する;
}

|WEB ショップシステム|
:受注を登録する;
:出荷日（届け日の前日）を求める;
:在庫推移に受注分の出庫予定を反映する;

|受注スタッフ|
partition 受注確認 {
  :受注一覧で新しい受注を確認する;
}
stop

@enduml
```

#### 届け日を変更する（BUC-04）の業務フロー

```plantuml
@startuml

title 業務フロー図 - 届け日を変更する

|得意先|
start
:届け日の変更を申し込む;

|WEB ショップシステム|
:変更後の出荷日での在庫推移を示す;

|受注スタッフ|
:変更後の出荷日に花材が足りるか確認する;
if (出荷できるか？) then (できる)
  :届け日の変更を確定する;
  |WEB ショップシステム|
  :受注の届け日と出荷日を更新する;
  :在庫推移を更新する;
  |得意先|
  :変更完了の連絡を受ける;
else (できない)
  |受注スタッフ|
  :変更できない旨を得意先に連絡する;
  |得意先|
  :変更不可の連絡を受ける;
endif
stop

@enduml
```

#### 在庫推移を把握して発注する（BUC-06・BUC-07）の業務フロー

```plantuml
@startuml

title 業務フロー図 - 在庫推移を把握して発注する

|仕入スタッフ|
start
:単品ごとの日別の在庫予定数を確認する;
if (不足する日があるか？) then (ある)
  :発注数量と入荷希望日を決める;
  note right
    判断材料
    ・リードタイム（発注から入荷までの日数）
    ・購入単位（発注できる数量の単位）
    ・品質維持日数（入荷後に使える日数）
  end note
  :発注を登録する;
  |WEB ショップシステム|
  :在庫推移に入荷予定を反映する;
  |仕入スタッフ|
  :仕入先に発注を伝える;
  |仕入先|
  :発注を受ける;
else (ない)
endif
|仕入スタッフ|
:廃棄になりそうな在庫がないか確認する;
stop

@enduml
```

#### 入荷を受け入れる（BUC-08）の業務フロー

```plantuml
@startuml

title 業務フロー図 - 入荷を受け入れる

|仕入先|
start
:単品を納品する;

|仕入スタッフ|
:納品された単品と数量を発注と照合する;
:入荷を登録する;

|WEB ショップシステム|
:発注を入荷済みにする;
:在庫を増やし、品質維持期限を記録する;
:在庫推移を更新する;
stop

@enduml
```

#### 花束を結束して出荷する（BUC-09）の業務フロー

```plantuml
@startuml

title 業務フロー図 - 花束を結束して出荷する

|フローリスト|
start
:当日が出荷日の受注を確認する;
:必要な単品と数量を確認する;
:花束を結束する;
:お届けメッセージを添える;
:出荷する;
:出荷を登録する;

|WEB ショップシステム|
:受注を出荷済みにする;
:使用した単品の在庫を減らす;

|得意先|
:翌日（届け日）に届け先で花束が受け取られる;
stop

@enduml
```

### 利用シーン

```plantuml
@startuml

title 利用シーン図 - WEB ショップシステム

left to right direction

actor "得意先" as customer
actor "受注スタッフ" as order_staff
actor "仕入スタッフ" as purchase_staff
actor "フローリスト" as florist

frame "記念日の花束を注文する" as s1
note right of s1
  記念日が近づいた得意先が、
  WEB から花束を選んで注文する。
  リピーターは前回の届け先をコピーする。
end note

frame "届け日の都合が変わる" as s2
note right of s2
  注文後に届け日を変えたい得意先に、
  在庫推移を根拠に可否を答える。
end note

frame "毎日の発注を判断する" as s3
note right of s3
  仕入スタッフが日別の在庫予定数を見て、
  不足と廃棄の両方を避ける量を発注する。
end note

frame "朝の出荷準備をする" as s4
note right of s4
  フローリストが当日出荷分の受注と
  必要な花材を確認し、結束して出荷する。
end note

usecase "商品を注文する" as uc_order
usecase "届け先をコピーする" as uc_copy
usecase "届け日を変更する" as uc_change
usecase "受注を確認する" as uc_list
usecase "在庫推移を確認する" as uc_stock
usecase "発注を登録する" as uc_po
usecase "入荷を登録する" as uc_arrival
usecase "出荷対象を確認する" as uc_shiplist
usecase "出荷を登録する" as uc_ship

customer -- s1
order_staff -- s1
s1 -- uc_order
s1 -- uc_copy
s1 -- uc_list

customer -- s2
order_staff -- s2
s2 -- uc_change
s2 -- uc_stock

purchase_staff -- s3
s3 -- uc_stock
s3 -- uc_po
s3 -- uc_arrival

florist -- s4
s4 -- uc_shiplist
s4 -- uc_ship

@enduml
```

### バリエーション・条件

#### 業務ルール

| ID | ルール | 出典 |
| :--- | :--- | :--- |
| BR-01 | 1 受注 = 1 届け先 = 1 商品 | ビジネスアーキテクチャ（シナリオ 1 の環境） |
| BR-02 | 出荷日 = 届け日の前日 | 同上 |
| BR-03 | 結束は出荷日当日に行う | ビジネスアーキテクチャ（バリューストリーム詳細） |
| BR-04 | 商品（花束）は、単品と数量の組合せとして事前に定義する | 同上 |
| BR-05 | 単品ごとに仕入先が 1 つ決まっている | ビジネスアーキテクチャ（アクター一覧） |
| BR-06 | 単品は入荷から品質維持日数を超えると廃棄対象になる | ビジネスアーキテクチャ（ケイパビリティ階層化） |
| BR-07 | 発注は購入単位の倍数で行い、発注からリードタイム後に入荷する | 同上（単品マスタ管理） |
| BR-08 | 発注の判断は人が行う。システムは自動で発注しない | ビジネスプリンシプル 4 |
| BR-09 | 得意先は個人に限る。決済はクレジットカードの事前登録で行い、請求処理は扱わない | インセプションデッキ（スコープ外） |

#### 単品の属性による条件

| 属性 | 説明 | 影響する判断 |
| :--- | :--- | :--- |
| 品質維持日数 | 入荷後に花束へ使える日数 | 在庫推移（使える在庫の範囲）、廃棄対象の特定 |
| 購入単位 | 発注できる数量の単位 | 発注数量 |
| リードタイム | 発注から入荷までの日数 | 発注できる最短の入荷日 |
| 仕入先 | その単品を供給する仕入先 | 発注先 |

#### 在庫推移の構成要素

| 要素 | 増減 | 元になる情報 |
| :--- | :--- | :--- |
| 現在の在庫 | 基準 | 入荷済みで、品質維持期限内の単品 |
| 入荷予定 | 増 | 発注（入荷予定日・数量） |
| 出庫予定 | 減 | 受注（出荷日）と商品構成から求めた単品の数量 |
| 廃棄予定 | 減 | 品質維持期限を過ぎる在庫 |

## システム境界

### ユースケース複合図

#### 商品管理

```plantuml
@startuml

title ユースケース複合図 - 商品管理

left to right direction

actor "仕入スタッフ" as purchase_staff
actor "フローリスト" as florist

frame "商品の基盤データを整える" as f01
usecase "単品を登録する" as UC1
usecase "商品（花束）を登録する" as UC2
boundary "単品管理画面" as b01
boundary "商品管理画面" as b02
entity "単品" as e01
entity "仕入先" as e02
entity "商品" as e03
entity "商品構成" as e04
control "単品ごとに仕入先は 1 つ" as c01

purchase_staff -- f01
florist -- f01
f01 -- UC1
f01 -- UC2

b01 -- UC1
UC1 -- e01
UC1 -- e02
UC1 -- c01

b02 -- UC2
UC2 -- e03
UC2 -- e04
UC2 -- e01

@enduml
```

#### 受注管理

```plantuml
@startuml

title ユースケース複合図 - 受注管理

left to right direction

actor "得意先" as customer
actor "受注スタッフ" as order_staff

frame "記念日の花束を注文する" as f01
usecase "商品を注文する" as UC3
usecase "届け先をコピーする" as UC4
usecase "受注を確認する" as UC5
boundary "商品一覧画面" as b01
boundary "注文画面" as b02
boundary "受注一覧画面" as b03
entity "受注" as e01
entity "届け先" as e02
entity "得意先" as e03
entity "商品" as e04
control "1 受注 = 1 届け先 = 1 商品" as c01
control "出荷日 = 届け日の前日" as c02

customer -- f01
order_staff -- f01
f01 -- UC3
f01 -- UC4
f01 -- UC5

b01 -- UC3
b02 -- UC3
UC3 -- e01
UC3 -- e02
UC3 -- e04
UC3 -- c01
UC3 -- c02

b02 -- UC4
UC4 -- e02
UC4 -- e03

b03 -- UC5
UC5 -- e01

frame "届け日の都合が変わる" as f02
usecase "届け日を変更する" as UC6
usecase "得意先を管理する" as UC7
boundary "注文履歴画面" as b04
boundary "届け日変更画面" as b05
boundary "得意先管理画面" as b06
control "変更後の出荷日に花材が足りる" as c03

customer -- f02
order_staff -- f02
f02 -- UC6
f02 -- UC7

b04 -- UC6
b05 -- UC6
UC6 -- e01
UC6 -- c02
UC6 -- c03

b06 -- UC7
UC7 -- e03
UC7 -- e02

@enduml
```

#### 仕入・在庫管理

```plantuml
@startuml

title ユースケース複合図 - 仕入・在庫管理

left to right direction

actor "仕入スタッフ" as purchase_staff

frame "毎日の発注を判断する" as f01
usecase "在庫推移を確認する" as UC8
usecase "発注を登録する" as UC9
usecase "入荷を登録する" as UC10
boundary "在庫推移画面" as b01
boundary "発注画面" as b02
boundary "入荷画面" as b03
entity "在庫" as e01
entity "発注" as e02
entity "入荷" as e03
entity "受注" as e04
entity "単品" as e05
control "品質維持日数を超えた在庫は廃棄対象" as c01
control "発注は購入単位の倍数" as c02
control "入荷予定日は発注日 + リードタイム以降" as c03
interface "仕入先への発注連絡" as i01

purchase_staff -- f01
f01 -- UC8
f01 -- UC9
f01 -- UC10

b01 -- UC8
UC8 -- e01
UC8 -- e02
UC8 -- e04
UC8 -- e05
UC8 -- c01

b02 -- UC9
UC9 -- e02
UC9 -- e05
UC9 -- c02
UC9 -- c03
UC9 -- i01

b03 -- UC10
UC10 -- e03
UC10 -- e02
UC10 -- e01

@enduml
```

#### 結束・出荷

```plantuml
@startuml

title ユースケース複合図 - 結束・出荷

left to right direction

actor "フローリスト" as florist

frame "朝の出荷準備をする" as f01
usecase "出荷対象を確認する" as UC11
usecase "出荷を登録する" as UC12
boundary "出荷一覧画面" as b01
entity "受注" as e01
entity "商品構成" as e02
entity "在庫" as e03
entity "出荷" as e04
control "出荷日が当日の受注が対象" as c01

florist -- f01
f01 -- UC11
f01 -- UC12

b01 -- UC11
UC11 -- e01
UC11 -- e02
UC11 -- c01

b01 -- UC12
UC12 -- e04
UC12 -- e01
UC12 -- e03

@enduml
```

### システムユースケース一覧

| ID | システムユースケース | アクター | 対応する BUC | 優先度（インセプションデッキ 4 章） |
| :--- | :--- | :--- | :--- | :--- |
| UC-01 | 単品を登録する | 仕入スタッフ | BUC-01 | 必須 |
| UC-02 | 商品（花束）を登録する | フローリスト | BUC-02 | 必須 |
| UC-03 | 商品を注文する | 得意先 | BUC-03 | 必須 |
| UC-04 | 届け先をコピーする | 得意先 | BUC-03 | 高 |
| UC-05 | 受注を確認する | 受注スタッフ | BUC-03 | 必須 |
| UC-06 | 届け日を変更する | 得意先・受注スタッフ | BUC-04 | 高 |
| UC-07 | 得意先を管理する | 受注スタッフ | BUC-05 | 高 |
| UC-08 | 在庫推移を確認する | 仕入スタッフ・受注スタッフ | BUC-06・BUC-04 | 必須 |
| UC-09 | 発注を登録する | 仕入スタッフ | BUC-07 | 必須 |
| UC-10 | 入荷を登録する | 仕入スタッフ | BUC-08 | 必須 |
| UC-11 | 出荷対象を確認する | フローリスト | BUC-09 | 必須 |
| UC-12 | 出荷を登録する | フローリスト | BUC-09 | 必須 |
| UC-13 | 廃棄を登録する | 仕入スタッフ | BUC-06 | 高（Bolt 2 で追加。未確定事項 7 の決定） |

### 画面・帳票モデル

| 画面 | 区分 | 利用者 | 主な内容 | 関連 UC |
| :--- | :--- | :--- | :--- | :--- |
| 商品一覧画面 | 顧客向け | 得意先 | 注文できる花束の一覧 | UC-03 |
| 注文画面 | 顧客向け | 得意先 | 届け日・届け先・メッセージの入力、過去の届け先のコピー | UC-03、UC-04 |
| 注文履歴画面 | 顧客向け | 得意先 | 自分の受注の一覧と状態 | UC-06 |
| 届け日変更画面 | 顧客向け・管理 | 得意先、受注スタッフ | 変更後の届け日の指定、可否の確認 | UC-06 |
| 受注一覧画面 | 管理 | 受注スタッフ | 受注の一覧、届け日・出荷日・状態での絞り込み | UC-05 |
| 得意先管理画面 | 管理 | 受注スタッフ | 得意先と届け先、注文履歴 | UC-07 |
| 単品管理画面 | 管理 | 仕入スタッフ | 単品の品質維持日数・購入単位・リードタイム・仕入先 | UC-01 |
| 商品管理画面 | 管理 | フローリスト | 花束と、その構成（単品と数量） | UC-02 |
| 在庫推移画面 | 管理 | 仕入スタッフ、受注スタッフ | 単品ごとの日別の在庫予定数（入荷予定・出庫予定・廃棄予定） | UC-08 |
| 発注画面 | 管理 | 仕入スタッフ | 単品・数量・入荷予定日の登録、発注の一覧 | UC-09 |
| 入荷画面 | 管理 | 仕入スタッフ | 発注に対する入荷の登録 | UC-10 |
| 出荷一覧画面 | 管理 | フローリスト | 当日出荷の受注、必要な単品の数量、出荷の登録 | UC-11、UC-12 |

### イベントモデル

| イベント | 向き | 相手 | 内容 | 関連 UC |
| :--- | :--- | :--- | :--- | :--- |
| 仕入先への発注連絡 | システム外へ | 仕入先 | 発注する単品・数量・入荷希望日。連絡の手段は未確定 | UC-09 |
| 届け日変更の結果連絡 | システム外へ | 得意先 | 届け日変更の可否。連絡の手段は未確定 | UC-06 |

## システム

### 情報モデル

```plantuml
@startuml

title 情報モデル図 - WEB ショップシステム

left to right direction

' 商品関連
entity "商品" as product
entity "商品構成" as composition
entity "単品" as item
entity "仕入先" as supplier

' 受注関連
entity "得意先" as customer
entity "届け先" as destination
entity "受注" as order
entity "出荷" as shipment

' 仕入・在庫関連
entity "発注" as purchase_order
entity "入荷" as arrival
entity "在庫" as stock

product -- composition
composition -- item
item -- supplier

customer -- order
customer -- destination
order -- destination
order -- product
order -- shipment

item -- purchase_order
purchase_order -- supplier
purchase_order -- arrival
arrival -- stock
item -- stock

@enduml
```

| 情報 | 説明 | 主な項目 |
| :--- | :--- | :--- |
| 商品 | 事前に定義した花束 | 商品名、価格 |
| 商品構成 | 商品を構成する単品と数量 | 商品、単品、数量 |
| 単品 | 花束の材料になる花 | 単品名、品質維持日数、購入単位、リードタイム、仕入先 |
| 仕入先 | 単品を供給する取引先 | 仕入先名、連絡先 |
| 得意先 | 花束を注文する個人顧客 | 氏名、連絡先 |
| 届け先 | 花束を届ける相手と場所 | 氏名、住所、電話番号 |
| 受注 | 得意先からの 1 件の注文 | 得意先、商品、届け先、届け日、出荷日、お届けメッセージ、状態 |
| 出荷 | 受注に対する出荷の実績 | 受注、出荷日 |
| 発注 | 仕入先への単品の発注 | 単品、仕入先、数量、発注日、入荷予定日、状態 |
| 入荷 | 発注に対する入荷の実績 | 発注、入荷日、数量 |
| 在庫 | 入荷した単品の残り | 単品、入荷日、品質維持期限、数量 |

在庫推移は保存する情報ではなく、在庫・発注・受注・商品構成から求める表示です（「在庫推移の構成要素」を参照）。

### 状態モデル

#### 受注の状態遷移

```plantuml
@startuml
title 受注の状態遷移図

[*] --> 受注済 : 商品を注文する

受注済 --> 受注済 : 届け日を変更する
受注済 --> 出荷済 : 出荷を登録する

出荷済 --> [*]
@enduml
```

#### 発注の状態遷移

```plantuml
@startuml
title 発注の状態遷移図

[*] --> 発注済 : 発注を登録する

発注済 --> 入荷済 : 入荷を登録する

入荷済 --> [*]
@enduml
```

#### 在庫の状態遷移

```plantuml
@startuml
title 在庫の状態遷移図

[*] --> 利用可能 : 入荷を登録する

利用可能 --> 使用済 : 出荷を登録する
利用可能 --> 廃棄対象 : 品質維持期限を過ぎる

使用済 --> [*]
廃棄対象 --> [*]
@enduml
```

## 未確定事項

入力から決められなかった事項です。ユースケースの詳細化に進む前に、判断が必要です。形式手法の学習プロジェクト（getting-started-formal-methods）で検証して決めた暫定の扱いは、該当の行に追記しています（要件の本文は変更していません）。

| # | 事項 | 影響する範囲 | 出典・背景 |
| :--- | :--- | :--- | :--- |
| 1 | 品質維持期限のアラートを設けるか、在庫推移の表示で足りるとするか | UC-08、在庫の状態 | インセプションデッキの TBD |
| 2 | 得意先向けの配送状況の通知が必要か | 受注の状態、イベント | インセプションデッキの TBD |
| 3 | 受注のキャンセルを扱うか。扱う場合、いつまで可能か | 受注の状態、在庫推移 | 入力に記載なし <br>**暫定決定（2026-12-21、[ADR 0007](https://github.com/k2works/getting-started-formal-methods/blob/main/docs/adr/bouquet/0007-open-issues-3-5-9.md)）**：扱わない。受注の状態は受注済・出荷済の 2 つ。TLA+ の検証で、取消済を足すと L-01 が「出荷済または取消済になる」への書き換えを要することを確認済み。 |
| 4 | 届け日の変更は、いつまで申し込めるか。得意先が自分で確定できるか、受注スタッフの確認を必ず通すか | UC-06、業務フロー | 入力では、変更可否の判断と通知はスタッフの業務とされている <br>**検証で分かったこと（Bolt 6・7）**：回数に上限が無いと、繰り返す変更で L-01 が成り立たない（A-35）。**決定（2026-12-23、k2works）**：回数の上限は 1 受注につき 3 回とする（暫定は 1 回だった）。上限を 3 回にしても、モデル検査で L-01・L-02 は成り立つことを確かめた。変更後の出荷日は現在日以降とする（A-30）。<br>**決定（2026-12-26、k2works。Bolt 7 の計画。ADR-0010）**：不可は変更回数に数えない（確定のときだけ +1）。申込の期限は、元の出荷日が今日より後のあいだ。確定の主体は受注スタッフ。結果は画面で伝える（メールは別の判断）。 |
| 5 | 注文の時点で、届け日に花材が足りない場合はどうするか（受け付けない、受け付けて発注で対応する、など） | UC-03 | 入力に記載なし <br>**暫定決定（2026-12-21、[ADR 0007](https://github.com/k2works/getting-started-formal-methods/blob/main/docs/adr/bouquet/0007-open-issues-3-5-9.md)）**：受け付けない（境界で拒否する）。受け付けて発注で補う案は、補う入荷が無いと出荷できず L-01 に反例が出る。 |
| 6 | 得意先の会員登録とログインの方式。クレジットカードの事前登録との関係 | UC-03、UC-07、認証 | 「クレジットカード事前登録済み」とあるが、登録の手段は記載なし <br>**決定（2026-12-25、[ADR-0007](../../adr/bouquet/0007-authentication.md)、k2works の指示）**: Spring Security によるパスワード認証と OTP の二段階認証。スタッフと得意先の両方。OTP の方式などの細部は Bolt 3 の Plan Approval で確認する。カード情報は扱わない（BR-09） |
| 7 | 電話での注文を、スタッフが代わりに登録できるようにするか | UC-03、受注一覧画面 | リスク 2 の対策に「電話注文も並行して受け付ける」とある |
| 8 | 仕入先への発注連絡の手段（システムからメールを送る、帳票を出す、連絡は人が別に行う、など） | UC-09、イベント | 概念アーキテクチャに「仕入管理 → 仕入先: 発注」とあるが、手段は記載なし |
| 9 | 入荷の数量が発注と違う場合や、分けて入荷する場合の扱い | UC-10、発注の状態 | 入力に記載なし <br>**暫定決定（2026-12-21、[ADR 0007](https://github.com/k2works/getting-started-formal-methods/blob/main/docs/adr/bouquet/0007-open-issues-3-5-9.md)）**：発注の数量どおり 1 回とする。分割入荷は「残りがいずれ届く」の公平性のもとで L-01・L-02 が成り立つが、残りの期限と期限超過時の運用が要る。 |
| 10 | 廃棄を実績として記録するか。ビジネス目標 1 の廃棄率を測るには、廃棄数量と仕入数量が必要 | 在庫の状態、情報モデル | インセプションデッキ 3 章の測定指標 |
| 11 | 出荷を担当するのは誰か。本書ではフローリストとしたが、組織マップには「配送」部門がある | アクター、UC-11、UC-12 | ステークホルダーの一覧に配送の担当者がいない |
| 12 | 商品（花束）と単品の登録を誰が行うか。本書では、単品を仕入スタッフ、商品をフローリストとした | アクター、UC-01、UC-02 | 入力に担当の記載なし |
