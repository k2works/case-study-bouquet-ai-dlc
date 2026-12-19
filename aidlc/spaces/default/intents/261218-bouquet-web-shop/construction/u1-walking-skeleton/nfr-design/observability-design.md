# 見通しの設計：U1 細く通す

[見通しの要件](../nfr-requirements/observability-requirements.md)（observability-requirements）をどう満たすかを決めます。失敗したときの画面は [reliability-design.md](reliability-design.md) の RD5、答えの形は[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT1、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）、技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）にあります。

## OD1 失敗の番号（NFR11.1、NFR11.2）

- 操作が届くたびに、受け取る側で 8 文字の番号を乱数で作る。記録のすべての行に付ける
- 故障のとき、画面に「問い合わせの番号：」として示す。使う人への文が先で、番号は添えるだけにする
- 番号に、受注番号や個人情報をもとにした値は使わない

## OD2 記録に書くもの（NFR11.3、NFR11.4、NFR8.1、NFR5.2）

1 行に 1 つのできごとを、次の項目で書きます。

```text
2026-12-19T12:34:56.789+09:00 ERROR id=7k2m9x4p op=placeOrder kind=fault cause=JdbcSQLTimeoutException state=HYT00 at=OrderRepository.lockNumber:42
```

| 種類（`kind`） | 重さ | 書く項目 |
| :--- | :--- | :--- |
| `started`、`stopped` | INFO | アプリの版、ファイルの場所、待ち受ける番号 |
| `done` | INFO | 操作の名前、受注番号か花材の番号 |
| `rejectedLogin` | WARN | 操作の名前だけ |
| `malformed` | WARN | 操作の名前、欄の名前 |
| `refusedRequest` | WARN | 理由の種類（確かめの値が合わない、量が多い） |
| `fault` | ERROR | 操作の名前、例外の型、SQL の状態の番号、起きた場所 |

**例外の文は記録しません。** 保存先や枠組みが作る文には、保存しようとした値が入ることがあるためです。型、状態の番号、呼び出しの道筋（クラスとメソッドと行）だけを書きます。原因の例外が重なっているときは、それぞれを同じ形で書きます。

- この書き方は 1 つの部品にまとめ、ほかの場所から記録の道具を直接呼ばない。ArchUnit で確かめる
- Spring、Tomcat、H2 が自分で書く記録は WARN 以上だけにし、値を含む文を書く部分は止める。届いた値を含む例外は、OD2 の部品が先に受け止める
- アドレスの `?` から後ろは記録しない。クッキーと届いた中身も記録しない

試験では、目印になる架空の値で、成功、入力の誤り、保存先の故障を起こし、記録のファイルにその値が 1 つもないことを確かめます。

## OD3 記録の置き場所

- PC の中のファイルに書く。10 MB ごとに分け、合わせて 100 MB を超えたら古いものから消す
- 画面（コンソール）にも、同じ内容を出す
- 日時は、PC の設定にかかわらず日本時間で書く
- 場所は動かす環境の設計で決める。git には入れない

## 作らないもの

| 作らないもの | 代わり |
| :--- | :--- |
| 数字の収集、画面、通知、担当への連絡 | 使う人がその場で気づき、番号で記録を探す |
| SLI と SLO | 速さは PD5 と SC3 の試験で確かめる |
| 部品をまたぐ追跡の仕組み | 1 つのアプリなので、OD1 の番号で足りる |
