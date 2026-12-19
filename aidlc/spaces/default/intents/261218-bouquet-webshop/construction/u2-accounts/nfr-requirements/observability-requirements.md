# 様子を知るための条件 - U2 アカウントと役割

U1 の条件（故障の記録、問い合わせ番号、呼び出しごとの記録、断った理由の記録）は、U2 の入口にもそのまま当てはまります。番号は U1 の続きです。

| ID | 条件 | 確かめ方 |
| :--- | :--- | :--- |
| NFR10.6 | ログインが停止になったとき、日時、得意先かスタッフかの種類、問い合わせ番号を、注意のログとして 1 回残す。誰のアドレスかは、値を変えたものも残さない | 自動テスト |
| NFR10.7 | 停止中、期限切れ、役割がない、停止されたスタッフで断ったことを、理由の名前で見分けられる | 断り方ごとの自動テスト |
| NFR10.8 | 掃除に失敗したことと、失敗した場所を、注意のログに残す | 掃除を失敗させる自動テスト |

- 画面に出す文章は、停止されたスタッフと、パスワードの誤りを区別しません。ログの理由だけで見分けます。
- 停止が続けて起きたときに知らせる仕組みと、目標の値（SLO）は、本番の環境を決めるときに決めます。そのときは、停止のログの件数を使います。

## Sources

- `inception/requirements-analysis/requirements.md`（NFR10、NFR6）、`inception/contract-design/contract-summary.md`（C0）
- `functional-design/functional-spec.md`（WF12、WF13）、`functional-design/rules.md`（BR9.4、BR9.5、BR10.7）
- `construction/u1-walking-skeleton/nfr-requirements/observability-requirements.md`
