# 規模の設計：U2 在庫と入荷予定

[規模の要件](../nfr-requirements/scalability-requirements.md)（scalability-requirements）をどう満たすかを決めます。技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、部品の境目は[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、依頼者が確かめた内容は[要約](nfr-design-questions.md)にあります。[U1 の SC1 から SC3](../../u1-walking-skeleton/nfr-design/scalability-design.md) は、そのまま続きます。番号はその続きです。

## SC4 同時の利用（NFR2.4）

| 操作 | 同時に来たとき |
| :--- | :--- |
| 違う花材の操作 | 並んで進む。押さえるのは、その花材の行だけ |
| 同じ花材の在庫の保存と、入荷予定の保存 | 並んで進む |
| 同じ花材の「入荷した」と、ほかの変更 | 先のほうが終わるのを待つ。待つ時間の上限は RD9 で決めた |
| 画面を開く | 変更を待たない |

ひとまとまりの中では、保存先の読み書きと確かめだけを行い、画面は作りません。

### 測り方

U1 の SC3 の 1 分間の試験で、スタッフ 3 人の繰り返しに、入荷予定の保存と「入荷した」を足します。3 人は別々の花材を使い、「入荷した」で減った予定は、次の保存で足します。操作ごとに 95% 以上が 2 秒以内で、故障が 0 件なら合格です。`conflict` が返ったら、同時に数えずに件数を別に残します。別々の花材なので、0 件になる見込みです。

## SC5 行の多い花材（NFR2.5）

在庫 20 行と入荷予定 30 行の花材を 1 つ作り、表示、2 つの保存、「入荷した」を 20 回ずつ行います。

1 行で送る量は、番号、今の値、開いたときの値、欄の名前を合わせて、およそ 200 バイトです。50 行で 10 KB ほどになり、1 回に送れる 100 KB（[U1 の SD4](../../u1-walking-skeleton/nfr-design/security-design.md)）に収まります。試験で、実際に送った量も残します。100 KB を超えたときは、U1 のとおり中身を読む前に断り、今の画面の入力を残します（[RD12](reliability-design.md)）。

## 限り

アプリは 1 つだけ動かします。行の数の上限は置きません。増やし方と、超えたときの道は U1 と同じです。
