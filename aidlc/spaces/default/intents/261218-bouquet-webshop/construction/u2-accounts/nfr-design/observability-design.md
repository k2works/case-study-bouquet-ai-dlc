# 様子を知るための作り方 - U2 アカウントと役割

U1 の 3 種類のログ（呼び出し、断り、故障）と、問い合わせ番号を使い、注意のログを 1 種類足します。残す項目は、U1 の一覧と次の表だけです。

## 足すログ（NFR10.6〜NFR10.8）

| 種類 | いつ | 項目 | 強さ |
| :--- | :--- | :--- | :--- |
| 注意（`kind=notice`） | ログインが停止になったとき。5 回目の失敗の 1 回だけ | 日時、問い合わせ番号、`LOGIN_LOCKED`、得意先かスタッフか | 警告 |
| 注意 | 停止されたスタッフを断ったとき。ログインでも、操作の途中でも | 日時、問い合わせ番号、`STAFF_INACTIVE` | 情報 |
| 注意 | 掃除に失敗したとき | 日時、問い合わせ番号、`CLEANUP_FAILED`、故障の種類、起きた場所 | 警告 |

- 誰のことかは、どの行にも残しません。変えたアドレスやスタッフの ID も残しません。
- 画面と部品の間で返す理由は、停止されたスタッフでも NOT_LOGGED_IN か CREDENTIALS_MISMATCH です。見分けは、注意のログだけで付けます。
- 停止中と期限切れは、U1 の断りのログに、`LOGIN_STOPPED` と `SESSION_EXPIRED` として残ります。
- `/session` は、画面が確かめるたびに呼ばれます。ふだんの回数は、画面 1 つにつき、5 分前と期限と、画面が表に戻ったときだけなので、呼び出しのログはそのまま残します。期限切れを確かめた場合も、断りのログに 1 行残ります。

## 確かめ方

- U1 の「ログに個人情報がないこと」のテストに、ログインの失敗、停止、期限切れ、会員登録の誤り、ログアウト、延長を足します。探す値に、変えたアドレスと鍵を足します。
- 注意のログが、決まった回数だけ出ることを、理由ごとに確かめます。

## 入れないもの

停止が続いたときに知らせる仕組み、数値を集める仕組み、目標の値（SLO）は、本番の環境を決めるときに決めます。そのときは、`LOGIN_LOCKED` の件数を使えます。プログラムは 1 つなので、分散トレーシングも入れません。

## Sources

- `nfr-requirements/observability-requirements.md`、`nfr-requirements/security-requirements.md`
- `functional-design/functional-spec.md`、`functional-design/rules.md`（BR9.4、BR12.5）、`inception/contract-design/contract-summary.md`
- `construction/u1-walking-skeleton/nfr-design/observability-design.md`
