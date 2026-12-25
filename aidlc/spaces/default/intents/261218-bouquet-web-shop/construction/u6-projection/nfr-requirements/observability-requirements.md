# 見通しの要件：U6 在庫推移

[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の NFR11 を、U6 で確かめられる形にします。もとにしたのは、[機能の設計](../functional-design/functional-spec.md)（functional-spec）の「うまくいかないとき」、[業務の決まり](../functional-design/rules.md)（rules）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT1 と、依頼者が確かめた[要約](nfr-requirements-questions.md)です。番号は [U2](../../u2-inventory/nfr-requirements/observability-requirements.md) の続きです。

## 要件

| ID | 要件 | 確かめ方 | もとの決まり |
| :--- | :--- | :--- | :--- |
| NFR11.10 | 在庫推移の読み取りか計算が故障したとき、途中の本数も古い本数も示さず、U1 と同じ故障の画面に、次にすることと、記録と結び付ける番号を示す | 花材、在庫、入荷予定、出庫予定のそれぞれの読み取りで失敗を起こす。画面に本数がなく、画面の番号で記録の行が 1 つ見つかる | U1 の BR9.2 |
| NFR11.11 | 在庫推移を見たことは、記録に残さない。アドレスの正しくない値も、故障として残さない | 開く、絞り込む、内訳を見る、正しくない値で開く、のあとに、記録の行が増えていない | BR16.4、要約 |

## 記録するもの

| 種類 | 重さ | 残すもの |
| :--- | :--- | :--- |
| 故障 | U1 と同じ | U1 と同じ。本数とアドレスの値は残さない |

見るだけの画面なので、だれがいつ見たかを残す理由がありません。監視、通知、SLI と SLO は、U1 と同じ理由で置きません。
