# 見通しの要件：U2 在庫と入荷予定

[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の NFR11 を、U2 で確かめられる形にします。もとにしたのは、[機能の設計](../functional-design/functional-spec.md)（functional-spec）の W11 から W14、[業務の決まり](../functional-design/rules.md)（rules）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT1 と、依頼者が確かめた[要約](nfr-requirements-questions.md)です。番号は [U1](../../u1-walking-skeleton/nfr-requirements/observability-requirements.md) の続きです。入力を残すこと（NFR11.5、NFR11.6）は [reliability-requirements.md](reliability-requirements.md) にあります。

## 要件

| ID | 要件 | 確かめ方 | もとの決まり |
| :--- | :--- | :--- | :--- |
| NFR11.7 | 入荷予定の保存と「入荷した」が故障したとき、何が起きたかと次にすることを示し、画面と記録を結び付ける番号を付ける | 保存先の失敗を起こし、画面の番号で記録の行を 1 つ見つける | U1 の BR9.2 |
| NFR11.8 | 入荷予定の保存と「入荷した」ができたことを、記録に残す。「入荷した」は、在庫に足したか、予定だけを消したかも分かるようにする | それぞれの操作のあと、記録の行を調べる | BR10.3、BR11.1 |
| NFR11.9 | 先に変更があったための断りは、故障と違う種類で記録する | 先の変更と、保存先の失敗とで、記録の種類と重さが違う | BR12.1 |

## 記録するもの

| 種類 | 重さ | 残すもの |
| :--- | :--- | :--- |
| 入荷予定を保存した | 情報 | 操作の名前、花材の番号 |
| 在庫に移した | 情報 | 操作の名前、花材の番号、在庫に足したかどうか |
| 先に変更があった | 情報 | 操作の名前、花材の番号 |
| 形に合わない入力、故障 | U1 と同じ | U1 と同じ。値は残さない |

本数、日付、だれが行ったかは残しません。入荷の履歴は作らないと決めているためです（要件の範囲外、要約）。

監視、通知、SLI と SLO は、U1 と同じ理由で置きません。
