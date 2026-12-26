# まとまりと境目 - U4 注文と受注

U1 のまとまり（パッケージ）を使い、新しいまとまりも、呼べる相手の変更もありません。新しい設定も、外部ライブラリもありません。

## まとまりごとに足すもの

| まとまり | 足すもの |
| :--- | :--- |
| shared | 断る理由 1 つ（CANCEL_TOO_LATE）、`Limits.MESSAGE_LENGTH` を 200 に、届け日の範囲の計算（`DeliveryWindow`）、`EventLog` の U4 の行、`Cache-Control` を付ける応答の部品の設定 |
| ordering | 確定の確かめ直しと順番、同じ番号の探索、期限、受注の一覧とページ、詳細、取り消し、出庫予定（C5）、表の手順 V6 |
| web | 欄の誤りの部品に、届け日とメッセージの文章を渡す。表の手順が止まった理由を出す部品に、V6 の理由を足す |
| storefront | S-02a の範囲の表示と、範囲が空のとき、S-02b の確かめ直しの結果の知らせ、S-02c の取り消しの表示 |
| staffconsole | S-03（絞り込み、ページ、並び）、S-11（詳細、取り消し、小窓と確認の画面）、メニューの「受注」 |
| catalog | 変えない（C3 の `bouquetForOrder` を使う） |
| accounts | 変えない |

## ordering の中の受け持ち（NFR11.11、NFR11.12）

| 受け持ち | すること |
| :--- | :--- |
| 注文の検査 | 4 つの欄とメッセージの検査。WEB（U4）と電話（U8）で同じものを使う。範囲の外は `DeliveryWindow` に任せる |
| 確定 | 操作者の確認、同じ番号の探索、番号の期限、花束の読み取り、範囲の確かめ、受注の書き込み |
| 受注の読み取り | 一覧のページと全件数、詳細、自分の注文 |
| 取り消し | 1 回の更新の命令と、0 行のときの読み直し |
| 出庫予定 | 取り消していない受注の構成の集計。C5 の入口 |

今の `OrderingScreenService`（217 行）は、確定と読み取りの両方を持っています。取り消しと一覧を足すと大きくなるので、動きを変えずに検査と読み取りを分けてから、機能を足します。

## 変えない約束

- 契約 C3 の項目と意味は変えません。C4 には、`OwnOrder` の状態と取り消した日、確定の戻り値の `created` を足します（足すだけ）。C5 は、読む入口を足します。
- 受注の表に触るのは ordering だけです。U6 は C5 の入口だけを呼び、受注の表を直接読みません（NFR11.12）。
- U1 の条件（カバレッジ、警告、複雑度、境目の検査）は、U1 と同じ「すべて確かめる」操作で確かめます（NFR11.10）。

## 今あるテストの直し

コードの計画で、次の直しを見込みます。業務の決まりを確かめる中身は弱めません。

- `OrderingRulesTest`、`OrderingStoreTest`：受注の一覧が注文番号順から出荷日順になるので、期待する順を直す。確定の確かめの順番を決めるので、断りの順の期待を直す。
- メッセージの上限が 200 文字になるので、1,000 文字を通すテストを直す。
- `OrderingSchemaTest`：V6 の制約と索引を足す。
- `StoppedBouquetOrderTest`：断る順が変わらないことを確かめる。
- 画面のテスト（`ScreenTest`、`AccessibilityTest`）：S-02a の範囲の文、S-03 のページ、S-11 を足す。

## コミットの分け方

- 構造の変更（`OrderingScreenService` の検査と読み取りの分け、`DeliveryWindow` の取り出し、`Limits` の値の直し）は、機能を足す変更と別のコミットにします。

## 故障の広がり

| 故障する所 | 影響 |
| :--- | :--- |
| 確定の保存 | その操作だけ。受注も番号の記録も変わらない。同じ番号で再送できる |
| 取り消しの保存 | その操作だけ。受注はそのまま |
| 一覧の問い合わせ | S-03 だけ。ほかの画面は使える |
| 表の手順 V6 | プログラムが始まらない。データは元のまま。手順書で直して、もう一度動かす |
| 画面の JavaScript | 取り消しの小窓が、別の確認の画面になる。ほかは使える |
| データベース | U1 と同じく、すべての画面 |

## Sources

- `nfr-requirements/tech-stack-decisions.md`、`nfr-requirements/scalability-requirements.md`
- `functional-design/functional-spec.md`（部品の受け持ち）、`inception/domain-design/components.md`
- `inception/contract-design/contract-summary.md`、`construction/u3-catalog/nfr-design/logical-components.md`
