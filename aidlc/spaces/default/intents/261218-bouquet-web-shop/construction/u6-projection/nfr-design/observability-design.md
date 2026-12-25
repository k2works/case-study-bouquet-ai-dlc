# 見通しの設計：U6 在庫推移

[見通しの要件](../nfr-requirements/observability-requirements.md)（observability-requirements）をどう満たすかを決めます。手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、答えの形は[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT1 と CT8、技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、依頼者が確かめた内容は[要約](nfr-design-questions.md)にあります。[U1 の OD1 から OD3](../../u1-walking-skeleton/nfr-design/observability-design.md) と [U2 の OD4](../../u2-inventory/nfr-design/observability-design.md) は、そのまま続きます。番号はその続きです。

## OD5 故障だけを残す（NFR11.10、NFR11.11）

| 起きたこと | 記録 | 画面 |
| :--- | :--- | :--- |
| 開く、期間や絞り込みや花材を選ぶ | 書かない | ふつうの表示 |
| アドレスの正しくない値 | 書かない | 決めた値での表示（[SD13](security-design.md)） |
| 4 つの読み取りか、計算の故障 | U1 と同じ形で 1 行。操作の名前と原因。本数、花材の番号、アドレスの値は書かない | U1 の故障の画面と、記録と結び付く番号 |

- 在庫推移では故障を受け止めず、U1 の入り口の仕組みに任せる。画面を作り始める前にすべて計算し終えるので、途中まで作った表が返ることはない
- 表だけを入れ替える途中の故障も、同じ故障の画面が返る。ブラウザーは本文をまるごとその画面に替え、番号を示す（[RD19](reliability-design.md)）
- 答えが 10 秒以内に届かなかったことは、ブラウザーの側で分かることなので、記録しない。アプリで故障が起きていれば、その記録が残る

試験では、4 つの読み取りのそれぞれで失敗を起こします。画面に本数がなく、番号で記録の行が 1 つ見つかることを、開いたときと、入れ替えの途中の両方で確かめます。ふつうに使ったときと、正しくない値で開いたときは、記録の行が増えないことを確かめます。

## 作らないもの

見た回数や計算の時間の記録、数字の収集、通知、SLI と SLO は、U1 と同じ理由で作りません。速さは PD12 と SC6 の試験で確かめます。
