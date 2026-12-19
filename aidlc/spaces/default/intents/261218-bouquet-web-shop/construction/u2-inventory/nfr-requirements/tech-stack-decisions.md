# 使う技術：U2 在庫と入荷予定

U2 で新しく選ぶ技術はありません。[U1 で決めた技術](../../u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md)（TSD-1 から TSD-6）を、版も含めてそのまま使います。U1 で決めた技術は、9 つの単位すべてで使うと依頼者が決めています。U2 でも変えないことは、[要約](nfr-requirements-questions.md)で確かめました。

もとにしたのは、[機能の設計](../functional-design/functional-spec.md)（functional-spec）、[業務の決まり](../functional-design/rules.md)（rules）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）、[今の技術の一覧](../../../../../codekb/case-study-bouquet-ai-dlc/technology-stack.md)（technology-stack）です。

## U2 で要ることと、使う技術

| 要ること | 使う技術 | 足りると考えた理由 |
| :--- | :--- | :--- |
| 在庫と入荷予定を、ひとまとまりで変える | H2 2.2.224、Spring のひとまとまりの仕組み、JdbcClient | U1 の在庫の保存と同じ形に、表を 1 つか 2 つ足せばよい |
| 入荷の窓、確認の窓 | Thymeleaf、ライブラリなしの JavaScript | ブラウザーがもともと持つ窓の仕組み（`dialog`）で、操作の場所の移動と Esc を扱える |
| 行ごとの押せる条件、保存していない入力の確かめ | ライブラリなしの JavaScript | 欄の初めの値と比べれば決められる |
| 2 つの画面からの同時の変更の試験 | JUnit、Playwright の Java 版 | U1 で、同時の保存と 2 つのブラウザーの試験に使った |

`dialog` が、axe とキーボードの要件（NFR9.3、NFR9.4）を Chrome と Edge で満たすかは、実装の初めに動かして確かめます。満たさないときは、使う技術は変えずに、窓の作り方を直します。

## 判断の記録

### TSD-7: 画面の動きに、ライブラリを足さない

- **Context**: U2 では、窓、行の操作、入力の比べ方が増える（BR13.2 から BR13.4）。画面の JavaScript は、カバレッジの対象にならない
- **Decision**: U1 のまま、ライブラリを足さない。業務の決まりは受け取る側に置き、JavaScript は見せ方だけを受け持つ
- **Consequences**: 外から取り寄せるものが増えない。比べ方と窓は自分で書き、画面の試験で確かめる（NFR12.5）。U3 と U8 で使い回すので、共通の形にする（NFR12.6）
- **安全への影響**: 外のスクリプトを読み込まないので、U1 の守り方のままになる
- **見直す条件**: 画面の JavaScript が大きくなり、画面の試験だけでは直しにくくなったとき
- **Alternatives Rejected**: 画面の一部を差し替えるライブラリ（HTMX など。書く量は減るが、取り寄せるものと覚えることが増える）、React（作り方が画面ごとに分かれる）
