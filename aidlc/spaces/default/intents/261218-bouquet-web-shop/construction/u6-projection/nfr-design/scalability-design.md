# 規模の設計：U6 在庫推移

[規模の要件](../nfr-requirements/scalability-requirements.md)（scalability-requirements）をどう満たすかを決めます。技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、部品の境目は[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、依頼者が確かめた内容は[要約](nfr-design-questions.md)にあります。[U1 の SC1 から SC3](../../u1-walking-skeleton/nfr-design/scalability-design.md) と [U2 の SC4、SC5](../../u2-inventory/nfr-design/scalability-design.md) は、そのまま続きます。番号はその続きです。

## SC6 同時の利用（NFR2.6、NFR2.7）

| 同時に来るもの | 起きること |
| :--- | :--- |
| 在庫推移どうし | 並んで進む |
| 在庫推移と、注文の確定、在庫や入荷予定の保存、「入荷した」 | 互いに待たない。在庫推移は行を押さえずに、始めた時点の内容を読む |

- 読み取りのひとまとまりの中では、4 つの読み取りだけを行う。計算は、つなぎを返してから行う。並べ替えと、画面を作ることも、ひとまとまりの外で行う
- U1 では、計算もひとまとまりの中で行っている。U6 で読み取りだけを分け、つなぎ（10 本）を持つ時間を短くする
- 続けて選んだときは、ブラウザーが前の答えを待つのをやめる（[RD19](reliability-design.md)）。アプリの中の計算は最後まで進むが、短いので、止める仕組みは作らない

### 測り方

U2 の SC4 の 1 分間の試験で、スタッフ 3 人の繰り返しに、30 日間の在庫推移を足します。7 日間の表示は残します。操作ごとに 95% 以上が 2 秒以内で、故障が 0 件なら合格です。終わったあとに、待ちすぎの故障が記録にないことも調べます。

## 限り

花材、受注、入荷予定、計算する日数に、決まりとしての上限は置きません。見込みの量を超えて遅くなったときの道は、PD12 のとおりです。アプリは 1 つだけ動かします。
