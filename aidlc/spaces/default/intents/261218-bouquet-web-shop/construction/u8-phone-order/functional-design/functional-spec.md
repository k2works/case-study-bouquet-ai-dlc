# 機能の設計：U8 電話注文

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U8 の動きを決めます。手順と、状態の移り変わりは、この文書が正本です。データの形は [entities.md](entities.md)、決まりは [rules.md](rules.md)、判断の理由は[質問の回答](functional-design-questions.md)にあります。

もとにしたのは、次の文書です。

- [stories.md](../../../inception/user-stories/stories.md)（stories）の US6.1 と US2.2、[ストーリーの対応表](../../../inception/units-generation/unit-of-work-story-map.md)（unit-of-work-story-map）
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR6、NFR7、NFR8、NFR11
- [画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）の S2 と S7、[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）
- [部品の一覧](../../../inception/domain-design/components.md)（components）と、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT4、CT5
- [U1](../../u1-walking-skeleton/functional-design/functional-spec.md)、[U4](../../u4-web-order/functional-design/functional-spec.md)、[U5](../../u5-order-desk/functional-design/functional-spec.md) の機能の設計
- 今あるコード（`apps/bouquet/` の `ordering`、`storefrontui`、`staffui`、ブランチ `bolt/u8-phone-order`）

## 受け持つストーリー

| ストーリー | U8 で作る範囲 | ほかの単位 |
| :--- | :--- | :--- |
| US6.1 電話で受けた注文を登録する | すべて | 入力の決まりと確定は U1 と U4、受注一覧は U5、在庫推移は U1 と U6 |

受入条件ごとの受け持ちは [traceability.json](traceability.json) にあります。

## 今の動きから変わること

| 今の動き | U8 での動き | 決まり |
| :--- | :--- | :--- |
| 受注は WEB からしかできない | スタッフが S7 で電話の注文を入力し、受け付けられる | BR38.1 から BR39.7 |
| S2 に入口がない | S2 に「電話の注文を入力する」を置く | BR41.1 |
| 目印の欄はいつも空 | 電話の受注に「電話」と示す | BR40.3 |
| 確定の記録に経路がない | 記録の行に `channel=web` か `channel=phone` を入れる | BR42.1 |
| 記録の花材の番号は届いた文字のまま | 決まった形のときだけそのまま書き、ほかは `unreadable` | BR42.2 |

## Workflows

スタッフ用の手順は、どれもログインしたあとにだけ使えます（U7）。画面は、1 回の操作で時計を 1 回だけ読み、`now` として渡します（U1 の BR9.3）。

### W46 電話の注文を入力する（US6.1）

1. スタッフが S2 で「電話の注文を入力する」を押す（BR41.1）
2. StaffUI が、ProductCatalog から「出す」の花束を読み、CT4 の `getDeliveryRange` と `getInputRules` を読み、新しい submissionKey を作って、S7 の入力の画面を返す（BR38.1、BR38.2、BR38.4、BR39.2）
3. 「出す」の花束が 0 件なら、欄を示さず、BR39.7 の文と S6 へのリンクを示す。花束を読めなければ、BR39.6 の文と番号を示す
4. S7 の先頭に、受け付けたかどうか分からないときの進め方の文を示す（BR39.8）。その下に、花束の選択欄、届け日（範囲の中の日だけ）、届け先、お届けメッセージ、支払いの案内（BR41.3）、注文者の欄を、この順に並べる
5. スタッフが入力して「内容を確認する」を押す。画面で属性の決まりにより確かめ、誤りがあれば送らずに、一覧と欄の下に示す（BR38.3、BR38.5）

### W47 内容を確かめて受け付ける（US6.1）

1. StaffUI が、届いた submissionKey が 16 進の小文字 32 桁かを確かめる。違えば Ordering を呼ばず、HTTP の状態 400 を返す（BR39.2）
2. StaffUI が、花束が選ばれているか（花束の番号が UUID の正規の形か）を確かめる（BR38.2）
3. StaffUI が、花束の番号と OrderInput を CT4 の `checkOrder` に渡す（BR38.1）
4. 答えを読む
   - 花束が選ばれていないとき：invalidInput なら「花束を選んでください」を一覧の最初に置き、届いた誤りを続ける。notOrderable なら「花束を選んでください」だけを示す。「この花束は、いま注文できません」は示さない（BR38.2）
   - 花束が選ばれているとき：invalidInput なら、入力を残した入力の画面に誤りを示す。届け日が範囲の外なら、範囲を示す（BR38.3、BR38.4）。notOrderable なら、花束を選ばれていない状態にし、「この花束は、いま注文できません。別の花束を選んでください」を示す（BR38.2）
5. ok なら、確認の画面に、C3 と同じ内容と、「この内容で受け付ける」「入力に戻って直す」を示す（BR39.1）
6. 「入力に戻って直す」を押すと、入力と submissionKey を残した入力の画面に戻る（BR39.1）
7. 「この内容で受け付ける」を押すと、StaffUI が、submissionKey の形を確かめたうえで（BR39.2）、OrderInput、Quote、submissionKey、channel の `phone`、`now` を `placeOrder` に渡す（BR39.3）
8. placed なら、S2 に移り、受け付けた受注を選んだ状態で、「電話の注文 A-0014 を受け付けました」を示す。知らせを示したら、全画面用の動きのファイルが、アドレスから `phoneOrder` と `differs` を除く（BR39.4、Q16）
9. S2 が一覧か内容を読めないときも、受注番号が決まった形なら「電話の注文 A-0014 は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください」を示す（BR39.4、Q14）
10. 断られたときは BR39.5、故障か結果が分からないときは BR39.6 のとおりに示す。送り直しても受注は 1 件だけ（BR39.2、BR39.8）

**例**（AC6.1.1、AC6.1.2）：今日が 12/19 で、バラ（赤）5 本の花束「赤いバラの花束」が「出す」になっています。

| 手順 | 結果 |
| :--- | :--- |
| S7 で花束を選び、届け日 12/22 と必須の欄を入れて受け付ける | S2 に「電話の注文 A-0014 を受け付けました」。一覧の A-0014 の目印に「電話」 |
| S3 を開き直す | 12/21 のバラ（赤）の出庫予定が 5 本増えている |

**例**（AC6.1.3）：

| 入力 | 結果 |
| :--- | :--- |
| 届け日に 12/21 を送る（注文日の 2 日後） | 受け付けない。「届け日は、12/22 から 1/18 までの日を選んでください」（C2 と同じ文） |
| 届け先のお名前を空にする | 受け付けない。「届け先のお名前を入力してください」を、一覧と欄の下に示す |
| 花束を選ばない | 受け付けない。「花束を選んでください」を、一覧の最初と欄の下に示す |

**例**（AC6.1.4）：U4 の入力の例の表の各行を、S7 と C2 に同じように入れると、進めるかどうかと文が同じになります（BR38.1）。

### W48 電話の受注を一覧と内容で見分ける（US6.1）

1. スタッフが S2 を開くか開き直す。電話の受注も、WEB の受注と同じ範囲、並び、絞り込みで一覧に載る（BR40.2）
2. 目印の欄に、channel が phone の受注は「電話」、web の受注は空を示す（BR40.3）
3. 受注番号を押すと、内容にも「電話」の目印を示す（BR40.3）

## State Machines

### S7 の画面の状態

```mermaid
stateDiagram-v2
    [*] --> Entering : S2 で「電話の注文を入力する」
    [*] --> NoBouquet : 出す花束が 0 件
    [*] --> LoadFailed : 花束を読めない
    Entering --> Entering : 誤りがある、確認に進めない
    Entering --> Confirming : checkOrder が ok
    Confirming --> Entering : 入力に戻って直す、届け日を選び直す、invalidInput、notOrderable
    Confirming --> Confirming : quoteChanged、送れなかった、結果が分からない、戻れなかった
    Confirming --> Accepted : placeOrder が placed
    Accepted --> [*] : S2 に移って知らせを示す
    Entering --> Leaving : メニュー、戻る、ログアウト
    Confirming --> Leaving : メニュー、戻る、ログアウト
    Leaving --> Entering : この画面に残る
    Leaving --> Confirming : この画面に残る
    Leaving --> [*] : 保存せずに移る
```

文章で表すと、次のとおりです。

| 状態 | 意味 | 次の状態 |
| :--- | :--- | :--- |
| Entering | 入力の画面。誤りを示していることもある | 確認に進めれば Confirming。移ろうとすると Leaving |
| NoBouquet | 「いま注文できる花束はありません」と S6 へのリンクを示している | S6 か S2 に移る |
| LoadFailed | 花束を読めず、文と番号を示している | 開き直すと Entering か NoBouquet |
| Confirming | 確認の画面。断りや故障の文を示していることもある | 受け付けると Accepted。戻ると Entering。移ろうとすると Leaving |
| Leaving | 保存していない入力の確認の窓を示している | 残れば元の状態、移れば S7 を離れる |
| Accepted | 受け付けた。S2 に移る | S2 で知らせを示す |

どの状態でも、受注は、Confirming から Accepted に移るときにだけ作られます。

## データのつながり

| 示すもの・作るもの | 読む先・書く先 | 受け渡し |
| :--- | :--- | :--- |
| 「出す」の花束の並び | ProductCatalog | CT1（StaffUI が呼ぶ） |
| 届け日の範囲、入力の決まり | Ordering | CT4 の `getDeliveryRange`、`getInputRules` |
| 確認、受け付け | Ordering の受注の表と必要な花材の表 | CT4 の `checkOrder`、`placeOrder`（channel は phone） |
| 一覧、内容、目印 | Ordering の受注の表 | CT5 の `listOrders`、`getOrder` |
| 出庫予定 | Ordering の必要な花材の表 | CT6 の在庫推移の計算（U1、U6 のまま） |

## 決まりのまとめ

| 決まり | 内容 |
| :--- | :--- |
| BR38.1 から BR38.5 | WEB と同じ入力の決まり、花束の選択、誤りの示し方、届け日、画面での確かめ |
| BR39.1 から BR39.8 | 確認の画面、送り直しと印の形、受け付け、S2 の知らせ（読めないときを含む）、断り、故障、花束がないとき、2 件作らない進め方 |
| BR40.1 から BR40.3 | channel、一覧と在庫推移に入ること、「電話」の目印 |
| BR41.1 から BR41.5 | 入口、言葉、支払いの案内、保存していない入力、幅 |
| BR42.1 から BR42.3 | 記録の channel、花材の番号、個人情報 |

## 用語集に足す言葉

| 業務用語 | コードの名前 | 意味 |
| :--- | :--- | :--- |
| 電話の注文 | `channel` の `phone` | スタッフが S7 で入力して受け付けた受注 |
| 電話の注文の入力 | `PhoneOrderInput` | S7 の花束の選択と、注文の入力の欄 |
| 電話の注文を受け付けた知らせ | `PhoneOrderOutcome` | S2 に戻ったときに示す知らせの値 |
| 電話の目印 | 目印の欄の「電話」 | 一覧と内容で、電話の注文と分かる印 |

## 承認済みの文書に合わせて直したこと

この段階では、承認済みの文書を書き換えていません。次の点は、Code Generation で画面を作るときに、rules.md の文を正とします。最後の承認で、画面の設計の見本も合わせて直すかを決めていただきます。

| 文書 | 違い | 正とするもの |
| :--- | :--- | :--- |
| [mockups.md](../../../inception/refined-mockups/mockups.md) の S7 | 見出しとボタンの「電話注文の登録」「電話の注文を登録する」、知らせの「A-0014 を登録しました」 | BR41.2 の「電話の注文を入力する」「この内容で受け付ける」「電話の注文 A-0014 を受け付けました」（Q2） |
| stories.md の US6.1 | 受入条件の「登録する」 | 受入条件の意味（受注番号が示され、一覧に載る）は変えず、画面の文だけを BR41.2 にする |
| [unit-of-work.md](../../../inception/units-generation/unit-of-work.md) の U8 | 作るものの「S2 の「電話の注文を登録する」のボタン」 | BR41.1、BR41.2 の「電話の注文を入力する」のボタン。作るもの（S2 のボタン）は変えない |
| [mockups.md](../../../inception/refined-mockups/mockups.md) の S2 | 見本のボタンの「電話の注文を登録する」 | BR41.2 の「電話の注文を入力する」 |

## 前提

- 今日を 12/19 とする例では、届け日の選べる範囲は 12/22 から 1/18 です（U1 の BR3.2）
- 電話の受注で使える花束は、WEB と同じく「出す」の花束だけです（Q6）
- 受けたスタッフと、電話を受けた時刻は残しません（Q7）

## 範囲の外

| 範囲の外のもの | 受け持つ単位 |
| :--- | :--- |
| 電話の受注を取り消すこと、取り消しの目印 | U9 |
| 電話の受注を、受け付けたあとに直すこと | どの単位にもない（要件にない） |
| 受けたスタッフを残すこと | どの単位にもない（表の形の変更が要る。Q7） |

## 後のステージに引き継ぐこと

- NFR Requirements：S7 の確認と受け付けの速さは、C2 と C3 と同じ目標にする。電話の受注が 1,000 件の中に混ざっても、S2 と S3 の速さが変わらないことを確かめる
- NFR Design：StaffUI の S7 の受け付けと C2 の受け付けが同じ答えになることを、U4 の入力の例の表で確かめる試験の置き場所を決める（BR38.1）。StaffUI の submissionKey の作り方（安全な乱数の 16 バイトを 16 進の小文字 32 桁）と形の確かめ（違えば 400、値は記録しない）を、StorefrontUI の `SubmissionKeys` と `SubmissionKeyCheck` と同じにする作り方を決める（StaffUI は StorefrontUI に頼れないので、shared に移すか、StaffUI に同じものを持つか。BR39.2）。S7 の欄の属性を C2 と比べる試験の置き場所も決める（BR38.1）。全画面用の動きのファイルの `data-drop-address-values` の動きを決める（BR39.4）
- Code Generation：記録の試験のうち行の形を比べているもの（BR42.1）と、花材の番号を書く記録の試験（BR42.2）を、名前を挙げて書き直す。S2 の目印の欄と、知らせの場所（U5 の `data-part-status`）を使う

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | W47 に、submissionKey の形の確かめ、花束を選んでいないときの順序、S2 が読めないときの知らせ、アドレスの値を除くことを足した。W46 に BR39.8 の文を足した | 見直し（review-01）の R-01、R-02、R-03、R-05 |
| 2026-12-24 | 「承認済みの文書に合わせて直したこと」に、unit-of-work.md の U8 と mockups.md の S2 のボタンを足した | R-06 |
| 2026-12-24 | 「後のステージに引き継ぐこと」の NFR Design に、印の形の確かめ、属性を比べる試験、アドレスの値を除く動きを足した | R-02、R-03、R-04 |
