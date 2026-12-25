# 見通しの要件：U9 キャンセル

[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の NFR11 を、U9 で確かめられる形にします。

- もとにしたのは、[機能の設計](../functional-design/functional-spec.md)（functional-spec）の W50 と W51、[業務の決まり](../functional-design/rules.md)（rules）の BR45.4、BR45.5、BR47.1、[質問のファイル](nfr-requirements-questions.md)の Q2 と Q5 です。
- 番号は [U8](../../u8-phone-order/nfr-requirements/observability-requirements.md) の続きです。
- [U1 の見通しの要件](../../u1-walking-skeleton/nfr-requirements/observability-requirements.md)（NFR11.1 から NFR11.4）と、U4 と U8 の受注の記録の要件は、そのまま続きます。

## 要件

| ID | 要件 | 確かめ方 | もとの決まり |
| :--- | :--- | :--- | :--- |
| NFR11.32 | 「はい、取り消す」の結果ごとに、StaffUI の受け取る側が記録の行を 1 つ書く。cancelled は `op=cancelOrder kind=done order=A-0012`、alreadyCancelled、tooLate、notFound は `op=cancelOrder kind=refused reason=<結果> order=<受注番号>`。受注番号は決まった形のときだけそのまま書き、違えば `unreadable`。受注番号がないか読めない「はい、取り消す」も `reason=notFound order=unreadable` で書く（Q15）。確かめの POST が読めたときと、GET で開いたときは書かない | 4 つの結果を起こし、行がそれぞれ 1 つ増え、形のとおり。確かめの POST と GET では行が増えない | BR47.1 |
| NFR11.33 | 取り消しの故障（確かめの POST で一覧を読めない、内容を読めない、取り消しの書き込みができない）は、使う人に何が起きたかと次にすることを示し、記録と結び付ける番号を示す。記録には日時、操作の名前（`listOrders`、`getOrder`、`cancelOrder`）、原因、番号を残す（`kind=fault`）。読むだけの確かめでも、故障の行は残す | 故障の起こし方（速さの要件）でそれぞれ起こし、画面の番号と記録の行の番号が同じ（Q2） | BR45.4、BR45.5、U1 の NFR11.1 |
| NFR11.34 | 「はい、取り消す」の受け取りから答えまでが 10 秒以上かかったときだけ、注意の行 `op=cancelOrder kind=slow elapsedMillis=… result=<結果> order=<受注番号>` を書く。`result` は cancelled、alreadyCancelled、tooLate、notFound、fault のどれか。故障したときも、今の確定と同じく、故障の行に加えて `result=fault` で書く（Q16）。時間は、時計を戻されても負にならない測り方で測る（今の確定と同じ） | 時計を差し替えた試験で、10 秒ちょうどと 9.999 秒の場合を起こし、10 秒のときだけ行が 1 つ増える（Q5）。取り消しの書き込みを壊し、10 秒ちょうどかかる場合を起こし、故障の行と `kind=slow … result=fault` の行が 1 つずつ増える（Q16） | BR47.1 |

## 記録するもの

| 種類 | 重さ | 残すもの |
| :--- | :--- | :--- |
| 取り消した | 情報 | 日時、操作の名前、受注番号 |
| 取り消せなかった（すでに取り消されていた、期限を過ぎていた、見つからない） | 情報 | 日時、操作の名前、理由、受注番号（決まった形でなければ `unreadable`） |
| 時間がかかった | 注意 | 日時、操作の名前、かかった時間、結果、受注番号 |
| 故障 | 誤り | U1 のまま（日時、操作の名前、原因、番号） |

残さないもの：届け先と注文者の名前、住所、電話番号、メールアドレス、お届けメッセージ、花束の名前、取り消したスタッフの名前（機能の設計の Q1）、確かめの POST で読めたこと、知らせを示したこと、知らせの値をアドレスから除いたこと（ブラウザーの中のこと）。

監視、通知、SLI と SLO は、U1 と同じ理由（PC の中で使うときだけ起動する）で置きません。取り消した受注の数は、記録のファイルの `op=cancelOrder kind=done` の行で、あとから数えられます。

## 変更の記録

| 日付 | 変えたこと | 理由 |
| :--- | :--- | :--- |
| 2026-12-24 | 初めて書いた | U9 の非機能の要件 |
| 2026-12-24 | NFR11.32 に受注番号を読めないときの行を、NFR11.34 に故障のときの slow の行を足した | 見直し（review-01）の R-02、R-05。Q15、Q16 |
