## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-24
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/functional-design/rules.md > BR31.2、BR32.1、BR33.2 | 停止、再設定、消去は、その人のログインの状態を「消す」ことで、次の操作から使えなくすると決めている。しかし、同じ時にログインの処理が、停止や再設定の前の状態を読んだまま、あとからログインの状態を作ると、停止したスタッフや、前のパスワードで入った人が、ログインの状態を持ち続けうる。操作のたびに、有効かどうか（active）を確かめるのか、ログインの処理がアカウントの行をロックするのかが、書かれていない（AC5.3.2 と AC5.3.3 の「次の操作から」「前のパスワードではログインできない」に関わる） | ログインの状態を使うときに、スタッフの有効（active）を毎回確かめる、またはログインの処理が、アカウントの行を共有ロックして読む、のどちらかを、U2 に足す変更として決まりに書く | New |
| R-02 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/functional-design/rules.md > BR31.3 | 有効なスタッフの行を「すべてロックする」と書いてあるが、ロックする順番が決まっていない。2 つの停止が違う順でロックすると、デッドロックになり、片方が想定外の故障（終了の状態 2）になりうる | ロックの順番（例：スタッフの番号の昇順）を決まりに書く。同時に 2 人を停止する自動テストが、デッドロックにならないことも確かめる | New |
| R-03 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/functional-design/rules.md > BR37.1 | 未知の操作の名前や、引数の数の誤りなど、引数の書き方の誤りが、断り（1）と故障（2）のどちらの終了の状態になるかが書かれていない。BR30.2 は、そのときの案内に値を書き写さないとだけ決めている | 引数の書き方の誤りは、断り（INVALID_INPUT、終了の状態 1）とし、案内に値を書き写さないことを BR37.1 に 1 行足す | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に、検証の道具の指定はない） | 該当なし | 受入条件の対応は、traceability.json を stories.md の AC3.4.7、AC5.3.1〜AC5.3.5、AC5.4.1〜AC5.4.6 と手で突き合わせた。欠けも、余りもなかった |

### Summary

Critical と Major の指摘はありません。道具だけの入口、1 回の保存での消去、最後の 1 人の停止、会員の消去と受注の受け付けの同時実行、ログと出力の漏れ止めは、実装者が迷わず作れる程度に決まっています。残るのは、ログインの処理との同時実行、ロックの順番、引数の誤りの終了の状態という、Minor の 3 点だけです。

**確かめたこと**

- AC3.4.7、AC5.3.1〜AC5.3.5、AC5.4.1、AC5.4.3〜AC5.4.6 が、決まり（BR）に対応しています。AC5.4.2 は欠番として扱われています。
- contract-summary.md の C8 に、足した入力と断る理由（照合、LAST_ACTIVE_STAFF、確かめの target）が反映済みで、functional-spec.md の記述と食い違いません。
- unit-of-work.md の U7 の受け持ちと境目（AC3.4.7 を注文番号の指定で消す）と、設計が一致しています。
- 消した後の値（erasedValues）と、残す項目（keptFields）に、重なりや抜けはありません。メールアドレスの一意の制約には、会員ごとに重ならない値で対応しています。
- BR33.3 は、消去が一意の制約で故障する経路を塞いでいます。
