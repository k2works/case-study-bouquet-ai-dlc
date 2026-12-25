# 使う技術：U5 受注の確認

U5 で新しく足すライブラリはありません。次の技術を、版も含めてそのまま使います。

- [U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）
- [U2 の決定](../../u2-inventory/nfr-requirements/tech-stack-decisions.md)（TSD-7）
- [U6 の決定](../../u6-projection/nfr-requirements/tech-stack-decisions.md)（TSD-8）
- [U3 の決定](../../u3-catalog/nfr-requirements/tech-stack-decisions.md)（TSD-9、TSD-10）
- [U4 の決定](../../u4-web-order/nfr-requirements/tech-stack-decisions.md)（TSD-11、TSD-12）

もとにした文書：

- [機能の設計](../functional-design/functional-spec.md)（functional-spec）
- [業務の決まり](../functional-design/rules.md)（rules）
- [要件](../../../inception/requirements-analysis/requirements.md)（requirements）
- [受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）
- [今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）

今の技術の一覧はアプリを作る前のもので、アプリの技術は U1 の決定が正です。

## U5 で要ることと、使う技術

| 要ること | 使う技術 | 足りると考えた理由 |
| :--- | :--- | :--- |
| 1 ページ分の受注、全件数、選べる日を読む | H2 と JdbcClient（U1 のまま）。出荷日の索引（U1 の PD1） | 表と索引を足さない（機能の設計の Q3）。読み方は NFR Design で決める |
| 受注 1 件と必要な花材を読み、花材の名前を補う | JdbcClient と、ProductCatalog の窓口（CT2 の listMaterials） | 部品どうしの矢印は増えない（機能の設計の entities） |
| 画面（一覧、絞り込み、内容） | Spring MVC と Thymeleaf（U1 のまま） | 画面はスクリプトなしでも動く形で返す（NFR10.9） |
| 一部の入れ替えと、選択欄を答えに合わせる動き | 全画面用の動きのファイル（ライブラリなしの JavaScript。TSD-7） | U6 の `data-replaces-part` に、`select` を足すだけで足りる（機能の設計の Q10） |
| 画面とアクセシビリティの試験 | Playwright for Java と axe（U1 のまま） | Chrome と Edge、JavaScript を止めた試験、通信を止める試験（route）ができる（NFR10.9、NFR11.24） |
| 故障の起こし方 | 試験用の壊せる部品（`BreakableOrders`、`BreakableCatalog`） | 今ある部品に、読み取りの故障を足すだけで足りる（Q5） |
| 速さと同時の試験 | `PerfSeed`、`ConcurrentUsePerf`（U4 のまま）と `npx gulp bouquet:perf` | 測りのデータを変えない（Q1、Q3） |

## 判断の記録

U5 には、新しい技術の判断はありません。TSD の番号は増やしません。

全画面用の動きのファイルに選択欄の動きを足すことは、技術を選ぶことではなく、TSD-7（画面の動きにライブラリを足さない）のまま、U6 で作った一部の入れ替えの使い方を広げることです。決めた内容は、機能の設計の Q10 と、[reliability-requirements.md](reliability-requirements.md) の NFR12.15 にあります。
