# 使う技術：U6 在庫推移

U6 で新しく選ぶ技術はありません。[U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）と、画面にライブラリを足さないという [U2 の決定](../../u2-inventory/nfr-requirements/tech-stack-decisions.md)（TSD-7）を、版も含めてそのまま使います。変えないことは、[要約](nfr-requirements-questions.md)で確かめました。

もとにしたのは、[機能の設計](../functional-design/functional-spec.md)（functional-spec）、[業務の決まり](../functional-design/rules.md)（rules）、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、[今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）です。

## U6 で要ることと、使う技術

| 要ること | 使う技術 | 足りると考えた理由 |
| :--- | :--- | :--- |
| 見込みの計算 | Java の標準の部品だけ | 日付と整数の足し引きで書ける。画面と保存先なしで試験できる（NFR12.8） |
| 同じ時点の内容を読む | H2 2.2.224、Spring のひとまとまりの仕組み | U1 で、在庫と出庫予定に使っている、読み取り専用の SERIALIZABLE のひとまとまりに、入荷予定を足す。これより弱い水準は使わない。U1 の試験で、REPEATABLE READ では、あとから初めて読む表に、途中の変更が混ざると分かったため（NFR3.10） |
| 期間、絞り込み、内訳の切り替え | Thymeleaf、ライブラリなしの JavaScript | 選び方をアドレスに入れるので、受け取る側で画面を作れる |
| 表の横の動きと、止まったままの列 | CSS | ブラウザーがもともと持つ仕組みで足りる |
| でたらめなデータでの試験 | JUnit、Java の標準の乱数 | 種を決めれば、失敗を同じデータで調べられる。専用の部品は足さない |

## 判断の記録

### TSD-8: でたらめなデータの試験に、専用の部品を足さない

- **Context**: 計算の決まりが組み合わさったときの誤りは、例の試験だけでは見つけにくい（NFR3.11）
- **Decision**: JUnit の中で、種を決めた標準の乱数から 1,000 通りを作る
- **Consequences**: 外から取り寄せるものが増えない。失敗したデータを自動で小さくする働きはないので、種の値と、失敗したデータを文に出して調べる
- **安全への影響**: 取り寄せるものが増えないので、U1 の守り方のままになる
- **見直す条件**: 失敗したデータが大きすぎて、原因を調べにくいことが続いたとき
- **Alternatives Rejected**: jqwik などの専用の部品（小さくする働きはあるが、取り寄せるものと覚えることが増える）、例の試験だけ（決まりの組み合わせの漏れが残る）
