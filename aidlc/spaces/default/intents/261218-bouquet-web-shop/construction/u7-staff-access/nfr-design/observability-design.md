# 見通しの設計：U7 スタッフの入り口

[見通しの要件](../nfr-requirements/observability-requirements.md)（NFR11.25 から NFR11.27）をどう満たすかを決めます。

- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- [U1 の OD1](../../u1-walking-skeleton/nfr-design/observability-design.md) から [U5 の OD12、OD13](../../u5-order-desk/nfr-design/observability-design.md) までは、そのまま続きます。番号はその続きです。

## OD14 記録の行（NFR11.25）

`OperationLog` に、U7 の場面を書く方法を足します。書く形は U1 のまま（日時、記録の番号、重さ、`op=`、`kind=`）です。

| 場面 | 重さ | 行 | 書く部品 |
| :--- | :--- | :--- | :--- |
| 止めている名前への試み | 注意 | `op=login kind=suspended` | StaffAccess |
| 止め始めたとき（5 回目の失敗） | 注意 | `op=login kind=suspendedStarted` | StaffAccess |
| 失敗の数の上限に届いた | 注意 | `op=login kind=failuresFull` | StaffAccess |
| 30 分の時間切れ（入り口） | 情報 | `op=checkSession kind=expired` | StaffAccess |
| 延ばさない確かめで 30 分の時間切れを終わらせた | 情報 | `op=checkExpiry kind=ended` | StaffAccess |
| コマンドの結果 | 情報 | `op=registerStaff`、`op=resetPassword`、`op=disableStaff` の `kind=done`、`alreadyExists`、`notFound`、`invalidInput` | コマンド |
| 故障 | 誤り | U1 のまま | 今のいちばん外側の入り口 |

- 利用を止めた人の状態と、見つからないスタッフの状態を消したときは、行を残しません。そのため、StaffAccess の中で、30 分の時間切れか、それ以外かを分けて扱います
- 知らせの窓を開いたことと「続けて使う」は、ブラウザーの中のことなので残しません

## OD15 記録に入れないもの（NFR11.26、NFR5.2）

- `OperationLog` の U7 の方法は、引数に名前、印、名前の鍵の値を受け取らない形にします。入れる場所がないので、入りません
- 試験では、目印になる架空の名前とパスワードで、登録、誤り、止める、時間切れ、再設定、停止を行い、記録のファイルにその文字と印がないことを確かめます

## OD16 コマンドの故障（NFR11.27）

- コマンドの故障は、今の `register-staff` と同じく、何が起きたか、次にすること、記録の番号を示します
- `alreadyExists` と `notFound` は故障として示さず、決まった文で終わります

## 監視と通知

U1 と同じ理由（PC の中で使うときだけ起動する）で、監視、通知、SLI と SLO は置きません。止めている名前への試みがあったかは、記録のファイルの注意の行で、あとから調べます。
