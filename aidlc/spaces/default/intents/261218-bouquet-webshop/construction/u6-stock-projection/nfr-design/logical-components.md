# まとまりと境目 - U6 在庫推移

U1 のまとまり（パッケージ）を使います。新しいまとまりは、`projection` の 1 つです。新しい設定も、外部ライブラリもありません。

## まとまりごとに足すもの

| まとまり | 足すもの |
| :--- | :--- |
| projection（新規） | `internal`：計算（渡された値だけで結果を返す）、入口の部品（C3、C6、C5 を読んで計算に渡す）。`screen`：C7 の画面向けの型。`parts`：なし（U6 の部品を呼ぶユニットは今はない） |
| staffconsole | S-07（単品の選択、表、不足と廃棄の注意、条件のまとめ、案内）、メニューの「在庫推移」（仕入スタッフと受注スタッフ）、S-06 へのボタン（仕入スタッフだけ） |
| inventory | C6 の読み取りを、新しい取引で始める形に直す（構造の変更として別のコミット） |
| catalog、ordering | 変えない（C3、C5 を使う） |
| shared | `EventLog` の項目は足さない。必要なら画面の文章の部品だけ |

## projection の中の受け持ち（NFR11.17、NFR11.18）

| 受け持ち | すること |
| :--- | :--- |
| 計算 | 1 日ずつ、入荷、出庫、廃棄、不足の持ち越し。渡された値だけで決まる。import は標準のクラスだけ |
| 入口 | 操作者の確認、今日の決定、C3、C6、C5 の読み取り、計算の呼び出し、案内の状態の判断 |
| 画面向けの型 | C7 の出力（item、countedOn、openingBalance、days）。個人情報の項目を持たない |

## 変えない約束

- C3、C5、C6 の項目と意味は変えません。C6 の読み取りの取引の作りだけ、内側で直します。
- projection は、在庫の表、入荷予定の表、受注の表を直接読みません（NFR11.17）。U6 に表はありません。
- U1 の条件（カバレッジ、警告、複雑度、境目の検査）は、U1 と同じ「すべて確かめる」操作で確かめます（NFR11.16）。計算の部分は 90% を目標にします。

## 今あるテストの直し

見込みはありません。C6 の内側の取引を直すだけで、U5 のテストの期待値は変わりません（外側の取引の中から呼ぶテストを足す）。メニューのテストと許可の表のテストに、行を足します。

## コミットの分け方

- 構造の変更（C6 の取引の形、`projection` のまとまりの追加）は、機能を足す変更と別のコミットにします。

## 故障の広がり

| 故障する所 | 影響 |
| :--- | :--- |
| 計算 | S-07 だけ。決まった文章を出す |
| C3、C5、C6 の読み取り | S-07 だけ。ほかの画面は使える |
| 画面の JavaScript | 選んだ時点での切り替えがなくなる。「表示する」ボタンで使える |
| データベース | U1 と同じく、すべての画面 |

## Sources

- `nfr-requirements/tech-stack-decisions.md`、`nfr-requirements/scalability-requirements.md`
- `functional-design/functional-spec.md`、`functional-design/entities.md`、`inception/domain-design/components.md`
- `inception/contract-design/contract-summary.md`、`construction/u5-inventory/nfr-design/logical-components.md`
