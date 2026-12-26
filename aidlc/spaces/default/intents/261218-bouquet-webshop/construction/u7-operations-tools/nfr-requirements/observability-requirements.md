# 様子を知るための条件 - U7 手順書の道具

U1 の条件（故障の記録、問い合わせ番号、呼び出しごとの記録、断った理由の記録）は、U7 の入口にもそのまま当てはまります。番号は U6 の続きです。

| ID | 条件 | 確かめ方 |
| :--- | :--- | :--- |
| NFR10.26 | 道具の操作ごとに、アプリのログに 1 行残す。入れるのは、操作の名前、結果（成功、断り、故障）、断りの理由、会員の番号、注文番号、日時だけ。実行した人の名前と、個人情報は残さない。専用の表は作らない（Q3。V8 なし） | 操作ごとの自動テスト。ログの 1 行の形と、値が含まれないことを調べる |
| NFR10.27 | 想定外のエラーは、U1 の決まりのとおり、日時、操作の名前、起きた場所、処理の番号を残す。例外の文面と SQL の引数は残さない（NFR6.21）。利用者（操作者）には、何が起きたかと次にできること（もう一度実行する、など）を示す | データベースの制約の違反などを起こす自動テスト。ログに値がないことも確かめる |
| NFR10.28 | 断った理由（NOT_FOUND、INVALID_INPUT、OPEN_ORDER_EXISTS、LAST_ACTIVE_STAFF。BR37.1）は、理由の名前で見分けられ、故障の件数に入れない | 断り方ごとの自動テスト |

- ログを残す期間、集める仕組み、知らせる仕組み、目標の値（SLO）は、本番の環境を決めるときに決めます。
- 道具は、1 回動いて終わるので、動いている間の測定の仕組みは、必要ありません。

## Sources

- `inception/requirements-analysis/requirements.md`（NFR10、NFR6）、`inception/contract-design/contract-summary.md`（C0、C8）
- `nfr-requirements-questions.md`（Q3）、`functional-design/rules.md`（BR30.2、BR37.1）、`construction/u6-stock-projection/nfr-requirements/observability-requirements.md`
