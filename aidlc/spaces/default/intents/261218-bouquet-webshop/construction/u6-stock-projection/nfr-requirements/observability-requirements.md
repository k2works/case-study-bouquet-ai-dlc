# 様子を知るための条件 - U6 在庫推移

U1 の条件（故障の記録、問い合わせ番号、呼び出しごとの記録、断った理由の記録）は、U6 の入口にもそのまま当てはまります。番号は U5 の続きです。

| ID | 条件 | 確かめ方 |
| :--- | :--- | :--- |
| NFR10.23 | 在庫推移を開いたとき、成功のログは残さない。U6 は読むだけで、変えたものがない（Q2） | 開いた後に、U6 の成功の行がないことを調べる自動テスト |
| NFR10.24 | 想定外のエラー（C3、C6、C5 の読み取りの失敗、計算の失敗）は、U1 の決まりのとおり、日時、操作の名前、起きた場所、問い合わせ番号をログに残す。個人情報と、スタッフの氏名は残さない。利用者には、何が起きたかと次にできること（NFR8.56 の文）を示す | 読み取りを失敗させる自動テスト。ログに氏名と受注の情報がないことも確かめる |
| NFR10.25 | 断った理由（LOGIN、ROLE、NOT_FOUND）は、理由の名前で見分けられ、故障の件数に入れない | 断り方ごとの自動テスト |

- ログを残す期間、集める仕組み、知らせる仕組み、目標の値（SLO）は、本番の環境を決めるときに決めます。
- 速さは、Build and Test の負荷テストで確かめ、動かしている間の測定は、本番の環境を決めるときに決めます。

## Sources

- `inception/requirements-analysis/requirements.md`（NFR10、NFR6）、`inception/contract-design/contract-summary.md`（C0）
- `nfr-requirements-questions.md`（Q2）、`construction/u5-inventory/nfr-requirements/observability-requirements.md`
