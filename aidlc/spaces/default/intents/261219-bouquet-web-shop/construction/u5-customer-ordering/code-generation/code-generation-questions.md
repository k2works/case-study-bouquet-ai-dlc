# Code Generation Plan Approval

AI-DLC writes this file when it asks you to approve the plan. To answer here
instead of in chat, write your answer after `[Answer]:` and tell me in chat when you are done.

## Plan Approval

Approve the code plan for u5-customer-ordering?

- Builds: 得意先の登録とログイン（C1、C1-2）、花束の一覧と詳細と届け日の暦（C2）、注文の入力と確かめと確定（C3）、注文の完了と履歴（C4）、社内の受注の検索と表示（S6）、得意先の検索と仮のパスワードの発行（S9）、受注の状態の移し口（`changeStatus`）、受けられるかの判定（K7）、下書きと期限切れの一括の削除、注文番号の連番、受注と使用予定のずれの確認（`./b...
- Touches: `src/` の `web`（`staffweb` から取り出す新しい共通の部分）、`customerweb`（新）、`ordering`（新。`ordering/calculation` の保存を知らない計算を含む）、`accounts`（得意先を足す。`accounts/calculation` を新しく作る）、`stockplanning`（K7 を足す。`ShipJ...
- Tests: 約 330 件を足す（小さなテスト約 90、本物の PostgreSQL とつないだテスト約 170、ブラウザを動かすテスト約 50、ほかに速さの測定 12 場面と入れ物の確かめ 11 手順）。失敗するテストを先に書く。件数は計画の見積もりで、部品ごとに 5 から 8 件（Standard）を下限にする
- Adds: なし。新しい表 6 つと連番 1 つ（`customer`、`customer_session`、`customer_login_attempt`、`shop_order`、`shop_order_material`、`order_draft`、`order_number_seq`）は、機能の設計（`entities.md`）と NFR の設計（`nfr-design/relia...
- もと: 同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`（見直し後の版）、`infrastructure-design/`（見直し後の版）、`contract-summary.md`（K1、K2、K4、K5、K6、K7、K8、K9、K10、K11）、`unit-of-work-story-map.md`。実装の順は `n...

Full plan: aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/code-generation/code-generation-plan.md
Test instructions: aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u5-customer-ordering/code-generation/unit-test-instructions.md

[Approval Fingerprint]: sha256:v3:114f109ecef6b28fc0a8a2d9e1b383549f9c319669304d7d080b9c081dfac008
[Planned Source]: 449bffb465a5e03512d94023153f2b97ba40364677d936a258dc43c5a7c8911f

- A. Approve Plan
- B. Request Changes
- C. I'll edit the files

[Answer]: A. Approve Plan
