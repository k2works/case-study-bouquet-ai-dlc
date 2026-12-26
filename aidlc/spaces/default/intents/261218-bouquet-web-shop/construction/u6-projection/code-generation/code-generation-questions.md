# Code Generation Plan Approval

AI-DLC built this plan without asking because plan approval is off for this
piece of work. This file is the record and asks nothing; to look at a plan
before it is built, ask in chat.

## Plan Approval

Built without asking: plan approval is off for this piece of work (set by you).

- Builds: 廃棄、入荷予定、期限切れ、確認待ちまで入れた在庫推移の計算と、その画面。30 日間への切り替え、絞り込み、花材ごとの内訳を足す。2 つの段階に分け、段階ごとに止まって、動くものを見てもらう
- Touches: `apps/bouquet/` の在庫推移の部品と画面、全画面用の動きと見た目のファイル、作り直しで入る架空のデータ、試験。ほかに `docs/operation/bouquet/` の手順書、`docs/log.md`、U6 の設計の文書の補い。表の形は変えないので、今あるデータはそのまま使える。新しいライブラリはない
- Tests: 自動の試験を約 85 件足す。計算と並びの規則が約 40、読み取りと受け付けが約 25、Chrome と Edge で動かす画面の試験が約 20。ほかに、でたらめなデータ 1,000 通りの確かめと、速さと同時利用の測定

Full plan: aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/code-generation-plan.md
Test instructions: aidlc/spaces/default/intents/261218-bouquet-web-shop/construction/u6-projection/code-generation/unit-test-instructions.md

[Approval Fingerprint]: sha256:v3:af1d33faaf455e19425647023222763e04d491c33a2482576295ddeb8adb29fd
[Planned Source]: 5cddf82fa01cf57f818bec381ec0eafac3c9900a14a50e940a117aee46414ef3


[Answer]: Plan approval off
