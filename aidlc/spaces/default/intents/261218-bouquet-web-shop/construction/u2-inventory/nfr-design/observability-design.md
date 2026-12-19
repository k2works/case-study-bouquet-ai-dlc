# 見通しの設計：U2 在庫と入荷予定

[見通しの要件](../nfr-requirements/observability-requirements.md)（observability-requirements）をどう満たすかを決めます。失敗したときの画面は [reliability-design.md](reliability-design.md) の RD12、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、答えの形は[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、依頼者が確かめた内容は[要約](nfr-design-questions.md)にあります。[U1 の OD1 から OD3](../../u1-walking-skeleton/nfr-design/observability-design.md) は、そのまま続きます。番号はその続きです。

## OD4 記録に書くもの（NFR11.7、NFR11.8、NFR11.9）

U1 の記録の部品に、次を足します。

```text
2026-12-19T12:34:56.789+09:00 INFO id=7k2m9x4p op=receiveArrival kind=done material=m-123 stock=added
2026-12-19T12:35:10.120+09:00 INFO id=q81zt0ab op=replaceArrivalPlan kind=conflict material=m-123
```

| 答え | 種類（`kind`） | 重さ | 書く項目 |
| :--- | :--- | :--- | :--- |
| 入荷予定の `saved` | `done` | INFO | 操作の名前、花材の番号 |
| `received` | `done` | INFO | 同じ。加えて `stock=added`（在庫に足した）か `stock=unchanged`（予定だけを消した） |
| `conflict`、「入荷した」の `arrivalGone` | `conflict` | INFO | 操作の名前、花材の番号 |
| `invalidInput`（保存での `arrivalGone` を含む）、`countedAnswerRequired`、`stockNotEntered`、`materialNotFound` | 書かない | — | 使う人がその場で直す答えのため（U1 と同じ） |
| 故障 | `fault` | ERROR | U1 と同じ |

- 在庫の保存の `conflict` も、同じ形で書く
- 花材の番号は、登録されていると分かったものだけを書く。届いたままの文字を書かない
- 本数、日付、予定の番号、だれが行ったかは書かない

試験では、在庫に足す、予定だけを消す、先の変更、保存先の故障を起こし、種類と重さを確かめます。故障では、画面の番号で記録の行を 1 つ見つけます。

## 作らないもの

数字の収集、通知、SLI と SLO は、U1 と同じ理由で作りません。速さは PD8 と SC4 の試験で確かめます。
