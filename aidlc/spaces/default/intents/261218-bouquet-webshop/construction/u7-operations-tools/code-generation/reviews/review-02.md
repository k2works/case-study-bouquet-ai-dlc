## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | apps/bouquet/src/main/java/com/bouquet/accounts/internal/AccountRecoveryService.java > resetPassword / replaced（AccountEdits.lockByEmail） | パスワードの再設定は、消した会員のメールアドレスの形（`erased-<番号>@erased.invalid`）を弾かない。`eraseCustomer` と `verifyCustomer` は `EmailAddress.isErased` で弾くが、`resetPassword` は弾かない。そのため `-Pkind=customer -Pemail=erased-5@erased.invalid` を渡すと、消した会員の行が見つかり、保存用の値 `erased` が本物の Argon2id の値に置き換わる。ログインの入口は `hasShape` を使っていないので、消した会員がもう一度ログインできる状態になる。BR32.1 の「消した会員には、元のメールアドレスがないので、探せない」に反する。`PasswordRecoveryTest` の「消した会員」のケースは、元のメールアドレス（taro@）で呼ぶだけで、この経路を通らない | `resetPassword`（会員の場合）で、正規化したメールアドレスが消した会員の形なら、DB を引く前に NOT_FOUND で断る。消した会員の形のメールアドレスで再設定を呼び、NOT_FOUND になり、保存用の値が `erased` のままであることを確かめるテストを足す | Resolved (reviewer) |
| R-02 | Major | apps/bouquet/src/main/java/com/bouquet/accounts/internal/CustomerErasureService.java > remaining（AccountEdits.hasSession は未使用） | BR35.1 は、会員の番号があるとき「その会員のログインの状態が残っていないか」も調べると定めている。`remaining` は氏名、メールアドレス、電話番号、保存用の値だけを調べ、ログインの状態を調べない。`AccountEdits.hasSession` は作られたが、main にも test にも呼び出しがない。このため、ログインの状態が残っていても `checkErased` は `残り: なし` を返しうる。手順書 5.3 は「消えたことの確かめ」としてこの結果を信じる前提で書かれている | `remaining` に、`hasSession(CUSTOMER, customerId)` が true なら「会員 n のログインの状態」を返す検査を足す。ログインの状態が残った会員で、`checkErased` が場所を返すテストを足す | Resolved (reviewer) |
| R-03 | Major | docs/operation/bouquet/アカウントと受注の運用手順書.md > 1. 前提 3、7. 記録に残さないもの / traceability.json の NFR6.22（OK） | NFR6.22 と BR30.2 は、メールアドレスが引数でシェルの履歴に残りうるため、手順書に「履歴に残さない打ち方」を書くことを求める。手順書の 1 章 3 は、パスワードの履歴対策だけを書いている。メールアドレスを `-Pemail=` で渡す例（`eraseCustomer`、`checkErased` など）には、履歴を切る、履歴に残さないなどの方法がない。7 章は「メールアドレスもできるだけ書かないでください」とだけ書く。それなのに traceability.json は NFR6.22 を OK とし、対応先をこの手順書にしている | 手順書に、メールアドレスを履歴に残さない打ち方（履歴を切ってから動かす、履歴に残さない設定、など）を書き、実機で動くことを確かめる。書くまでは traceability の NFR6.22 を GAP にする | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/code-generation/code-summary.md > テスト | `verifyAll` の 1 回目に `OrderLogTest` が「テスト用のログインに失敗しました」で落ち、原因は調べていない。U7 は `LoginSteps`、`LoginOpener` に共有ロックと確かめを足したので、この落ち方がロックの待ちによるものか分からない。U6 の `AccessTest` と同じ種類としているが、根拠は書かれていない | 落ちたときのログを探し、ロックの待ちかを確かめて書く。確かめられなければ、不安定として Build and Test に引き継ぐ | Unresolved |
| R-05 | Minor | apps/bouquet/src/main/java/com/bouquet/ordering/internal/ErasureStore.java > ERASED / accounts/internal/ErasedValues.java > TEXT | 消した後の文言「消去済み」を、2 つのまとまりが別々に持つ。片方だけ変えると、`checkErased` が「残っている」と誤って返し、消す側と確かめる側の判断が食い違う。2 つが同じ値であることを確かめるテストが見当たらない | 値が同じであることを確かめるテストを足すか、shared に 1 つ置く | Resolved (reviewer) |
| R-06 | なし | なし | なし | なし | New |

> R-01 Reviewer note: `AccountRecoveryService.replaced` が、会員で消した会員の形のアドレスなら、DB を引く前に NOT_FOUND を返す（420d083）。`PasswordRecoveryTest` に、`erased-1@erased.invalid` と、空白と大文字を混ぜた形の 2 通りを渡し、NOT_FOUND と保存用の値が `erased` のままであることを確かめるテストが入った。

> R-02 Reviewer note: `remainingOf` が `edits.hasSession(CUSTOMER, customerId)` を受け、true なら「会員 n のログインの状態」を返す（a856634）。`OrderErasureTest` に、ログインの状態を足した会員で `remaining` が場所を返すテストが入った。

> R-03 Reviewer note: 手順書 1 章に「メールアドレスを、シェルの履歴に残さない」を足した（a981751）。zsh の `HIST_IGNORE_SPACE` と bash の `HISTCONTROL`、`unset HISTFILE` の 2 通りを書き、`set +o history` は zsh で効かないと注意している。7 章も「メールアドレスは書きません」に直った。zsh で確かめた方法と書かれている。

> R-04 Reviewer note: code-summary は、落ちた事実と 5 回の再実行で再現しなかったことを書き、原因は未確認と正直に認めている。Build and Test への引き継ぎ（失敗の文章にログインの結果の種類を出す）も書かれている。原因は未確定のままだが、Minor で止まらない。

> R-05 Reviewer note: `OrderErasureTest` に、会員の側（`accounts.customer.name`）と受注の側（`recipient_name`）の消去済みの値が同じで、消した直後の `remaining` が空であることを確かめるテストが入った。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| テストの実行 | 実行していない | code-summary の主張（1,195 件成功、行カバレッジ 96.98%）は、このレビューでは確かめていない。差分（3 コミット）を読み、各 Major に対応するテストが入っていることだけを確かめた。実行しなかったことは、判定の根拠にしていない。 |
| 差分の読み取り | 問題なし | 直しは、アカウントの内側の 2 ファイルと、テスト 2 ファイル、手順書だけに収まり、モジュールの依存の向きは変わらない。traceability の NFR6.22 は OK のまま、対応先の手順書に実際に書かれた。 |

### Summary

前回の Major 3 件（R-01、R-02、R-03）と Minor の R-05 は、実装、テスト、手順書の直しで解けている。R-04 は原因未確認のまま Build and Test に引き継がれる Minor で、Major はなく、新しい指摘もないため READY とする。
