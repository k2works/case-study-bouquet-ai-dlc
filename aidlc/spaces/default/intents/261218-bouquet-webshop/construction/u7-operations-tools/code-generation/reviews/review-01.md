## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-25
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | apps/bouquet/src/main/java/com/bouquet/accounts/internal/AccountRecoveryService.java > resetPassword / replaced（AccountEdits.lockByEmail） | パスワードの再設定は、消した会員のメールアドレスの形（`erased-<番号>@erased.invalid`）を弾かない。`eraseCustomer` と `verifyCustomer` は `EmailAddress.isErased` で弾くが、`resetPassword` は弾かない。そのため `-Pkind=customer -Pemail=erased-5@erased.invalid` を渡すと、消した会員の行が見つかり、保存用の値 `erased` が本物の Argon2id の値に置き換わる。ログインの入口は `hasShape` を使っていないので、消した会員がもう一度ログインできる状態になる。BR32.1 の「消した会員には、元のメールアドレスがないので、探せない」に反する。`PasswordRecoveryTest` の「消した会員」のケースは、元のメールアドレス（taro@）で呼ぶだけで、この経路を通らない | `resetPassword`（会員の場合）で、正規化したメールアドレスが消した会員の形なら、DB を引く前に NOT_FOUND で断る。消した会員の形のメールアドレスで再設定を呼び、NOT_FOUND になり、保存用の値が `erased` のままであることを確かめるテストを足す | New |
| R-02 | Major | apps/bouquet/src/main/java/com/bouquet/accounts/internal/CustomerErasureService.java > remaining（AccountEdits.hasSession は未使用） | BR35.1 は、会員の番号があるとき「その会員のログインの状態が残っていないか」も調べると定めている。`remaining` は氏名、メールアドレス、電話番号、保存用の値だけを調べ、ログインの状態を調べない。`AccountEdits.hasSession` は作られたが、main にも test にも呼び出しがない。このため、ログインの状態が残っていても `checkErased` は `残り: なし` を返しうる。手順書 5.3 は「消えたことの確かめ」としてこの結果を信じる前提で書かれている | `remaining` に、`hasSession(CUSTOMER, customerId)` が true なら「会員 n のログインの状態」を返す検査を足す。ログインの状態が残った会員で、`checkErased` が場所を返すテストを足す | New |
| R-03 | Major | docs/operation/bouquet/アカウントと受注の運用手順書.md > 1. 前提 3、7. 記録に残さないもの / traceability.json の NFR6.22（OK） | NFR6.22 と BR30.2 は、メールアドレスが引数でシェルの履歴に残りうるため、手順書に「履歴に残さない打ち方」を書くことを求める。手順書の 1 章 3 は、パスワードの履歴対策だけを書いている。メールアドレスを `-Pemail=` で渡す例（`eraseCustomer`、`checkErased` など）には、履歴を切る、履歴に残さないなどの方法がない。7 章は「メールアドレスもできるだけ書かないでください」とだけ書く。それなのに traceability.json は NFR6.22 を OK とし、対応先をこの手順書にしている | 手順書に、メールアドレスを履歴に残さない打ち方（履歴を切ってから動かす、履歴に残さない設定、など）を書き、実機で動くことを確かめる。書くまでは traceability の NFR6.22 を GAP にする | New |
| R-04 | Minor | aidlc/spaces/default/intents/261218-bouquet-webshop/construction/u7-operations-tools/code-generation/code-summary.md > テスト | `verifyAll` の 1 回目に `OrderLogTest` が「テスト用のログインに失敗しました」で落ち、原因は調べていない。U7 は `LoginSteps`、`LoginOpener` に共有ロックと確かめを足したので、この落ち方がロックの待ちによるものか分からない。U6 の `AccessTest` と同じ種類としているが、根拠は書かれていない | 落ちたときのログを探し、ロックの待ちかを確かめて書く。確かめられなければ、不安定として Build and Test に引き継ぐ | New |
| R-05 | Minor | apps/bouquet/src/main/java/com/bouquet/ordering/internal/ErasureStore.java > ERASED / accounts/internal/ErasedValues.java > TEXT | 消した後の文言「消去済み」を、2 つのまとまりが別々に持つ。片方だけ変えると、`checkErased` が「残っている」と誤って返し、消す側と確かめる側の判断が食い違う。2 つが同じ値であることを確かめるテストが見当たらない | 値が同じであることを確かめるテストを足すか、shared に 1 つ置く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| テストの実行（verifyAll、約 14 分） | 実行していない | code-summary の主張（1,192 件成功、全体 96.86%）は、このレビューでは確かめていない。実行しなかったことは、判定の根拠にしていない |
| 読んで確かめた点 | 次のとおり | tool が依存するのは shared と各まとまりの parts だけで、画面側は tool に依存しない。ロックの順（有効なスタッフを番号順に更新用でロックしてから数える。消去は会員の行、受注の順）、受け付けと消去の競合（共有ロックと更新用のロック、同じ取引の中。`Entrance.run` が取引で包む）、OPEN_ORDER_EXISTS の判定（`ACCEPTED` かつ出荷日が今日以降）、置き換える項目（氏名、住所、電話番号、メッセージ、メール、パスワード、ログインの失敗の記録、ログインの状態）、再実行（NOT_FOUND）は、設計どおり。パスワードは標準入力だけで、読んだ配列は 0 で埋める。出力とログには値を出さず、`%nopex` と `ToolLog`、`EventLog.fault` が種類と場所だけを残す。ログは標準エラー、`結果:` の行は標準出力。Flyway は動かさず、Web の Bean はない |
| code-summary の正直さ | 良い | `shared/RefusalReason` の変更、計画外のテスト、前半のテストに Red がないこと、AC5.3.1 の別の人の確かめが未であることが、書かれている。手順書の確かめの欄も空で、未と書かれている |
| `CustomerErasureTest`、`OrderErasureTest` の中身 | 弱くない | 置き換え、残す項目の不変、ほかの受注への不影響、取り消し済みと昨日以前の扱い、元からないメッセージ、同時の受け付け、途中の失敗での巻き戻し、命令数が件数で増えないことを確かめている |

### Summary

消去、停止、ロック、パスワードの扱い、モジュールの依存の向きは、設計どおりに作られている。ただし、再設定が消した会員を探せてしまい（N1）、消えたことの確かめがログインの状態を調べず（N2）、手順書がメールアドレスの履歴対策を書かないのに NFR6.22 を OK としている（N3）。この 3 件は、実装、テスト、手順書の直しで解け、解けたあとに再レビューすれば READY にできる。
