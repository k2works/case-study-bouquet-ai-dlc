# 見通しの要件：U7 スタッフの入り口

[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の NFR11 を、U7 で確かめられる形にします。

- もとにしたのは、[機能の設計](../functional-design/functional-spec.md)（functional-spec）の W38 から W45、[業務の決まり](../functional-design/rules.md)（rules）の BR37.1、[質問のファイル](nfr-requirements-questions.md)の Q2 と Q10 です。
- 番号は [U5](../../u5-order-desk/nfr-requirements/observability-requirements.md) の続きです。
- [U1 の見通しの要件](../../u1-walking-skeleton/nfr-requirements/observability-requirements.md)（NFR11.1 から NFR11.4）は、そのまま続きます。

## 要件

| ID | 要件 | 確かめ方 | もとの決まり |
| :--- | :--- | :--- | :--- |
| NFR11.25 | U7 で増える場面を、決まった操作の名前と種類で記録する。注意：`op=login kind=suspended`、`kind=suspendedStarted`、`kind=failuresFull`。情報：`op=checkSession kind=expired`、`op=checkExpiry kind=ended`（30 分の時間切れで終わらせたときだけ。利用を止めた人と見つからないスタッフの状態を消したときは残さない）、コマンドの `registerStaff`、`resetPassword`、`disableStaff` の `done`、`alreadyExists`、`notFound`、断った入力。誤り：故障（U1 のまま） | 場面ごとに 1 回起こし、記録の行が 1 つ増え、操作の名前、種類、重さが表のとおり（Q10、Q17） | BR37.1、U1 の NFR11.2 |
| NFR11.26 | 記録のどの行にも、ログイン名、表示する名前、パスワード、ログイン中の印、名前から作った値を入れない。利用を止めた人の状態を消したときは、ふつうの `notLoggedIn` と見分けられる行を残さない | 目印になる架空の名前とパスワードで、登録、誤り、止める、時間切れ、再設定、停止を行い、記録のファイルにその文字と印がない。利用を止めた人の要求（ふつうの画面の要求と、延ばさない確かめの両方）のあとに、記録の行が増えていない。延ばさない確かめの答えは、どちらも `ended` で同じ（Q17） | BR37.1、U1 の NFR11.4 |
| NFR11.27 | 管理用のコマンドの故障は、何が起きたかと次にすることを示し、記録の番号を示す。`alreadyExists` と `notFound` は故障として示さない | 保存先の失敗を起こして、コマンドの出力と記録の行を結び付けられる。同じ名前の登録で、故障の文が出ない（AC5.2.2） | BR36.1、U1 の NFR11.1 |

## 記録するもの

| 種類 | 重さ | 残すもの |
| :--- | :--- | :--- |
| 止めている名前への試み、止め始めたとき、失敗の数の上限 | 注意 | 日時と操作の名前と種類だけ |
| 時間切れ、延ばさない確かめで時間切れを終わらせたとき | 情報 | 日時と操作の名前と種類だけ |
| コマンドの結果 | 情報 | 日時と操作の名前と結果だけ |
| 故障 | 誤り | U1 のまま |

残さないもの：ログイン名、表示する名前、パスワード、ログイン中の印、名前から作った値、利用を止めた人の状態を消したこと、知らせの窓を開いたことと「続けて使う」（ブラウザーの中のことで、確かめの GET は延びた操作と同じ）。

監視、通知、SLI と SLO は、U1 と同じ理由（PC の中で使うときだけ起動する）で置きません。止めている名前への試みがあったかは、記録のファイルの注意の行で、あとから調べます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | `checkExpiry kind=ended` を、30 分の時間切れのときだけ残す形にし、NFR11.26 の確かめ方を合わせた | 見直しの R-06（Q17） |
