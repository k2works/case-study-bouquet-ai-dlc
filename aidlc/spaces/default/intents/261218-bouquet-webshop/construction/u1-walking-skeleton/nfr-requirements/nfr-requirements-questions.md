# 質問 - U1 最初に通す版：性能・安全などの条件と、技術選び

要件の NFR1〜NFR11 で決まっていることは、ここでは聞き直しません。技術の選択（Q1〜Q3）は、U1 だけでなく、最初のバージョン全体に使います。版の番号と対応状況は、2026-12-19 に配布元で確かめました。

## Q1. [オーナー] 言語と全体の作り

1 つのプログラムの中を部品に分けること（Units Generation の Q3）、開発者が 1〜2 名であること、スマートフォンとパソコンの画面があることから選びます。

A. TypeScript で、画面もサーバーも作る。画面は React、サーバーは Fastify、実行環境は Node.js 26。よい点は、言語が 1 つで済み、少人数でも全体を見られること。このリポジトリの CI とコンテナも、すでに Node.js 26 を使っている。悪い点は、ライブラリを自分で組み合わせるので、部品の境目を守る検査を自分で入れる必要があること
B. サーバーは Java 25 と Spring Boot 4、画面は TypeScript と React。よい点は、部品の境目の検査や保存のまとまり（トランザクション）の仕組みがそろい、このリポジトリの設計ガイドの例にも近いこと。悪い点は、言語とビルドの仕組みが 2 つになり、作る量が増えること
C. TypeScript と Next.js で、画面とサーバーを一体で作る。よい点は、書く量が最も少ないこと。悪い点は、業務の部品が枠組みの作法に引きずられやすく、画面から呼べない入口を分けにくいこと
X. Other (please specify)

[Answer]: B

## Q2. [オーナー] データベース

A. PostgreSQL 18。開発と CI では Docker で動かす。同時の注文でも番号が重ならず、保存のまとまりと制約を任せられる。開発には Docker が要る（このパソコンでは動いている）。最新の 19 は出たばかりなので使わない
B. SQLite。準備は要らないが、同時に書き込むのが苦手で、本番で別のものに替えるときに確かめ直しが要る
C. MySQL。できることは A に近いが、SchemaSpy などのガイドの例は PostgreSQL で書かれている
X. Other (please specify)

[Answer]: A

## Q3. [オーナー] 使う道具（外部ライブラリの導入）

外部ライブラリの導入には承認が要ります。ここで種類を決め、正確な版は、コードを書く前のステップ計画でもう一度お見せします。Q1 が Java、Q7 が Thymeleaf になったので、選択肢を作り直しました。

A. 広く使われているものに絞る
   - 本体：Java 25（長期サポート版）、Spring Boot 4.2、Gradle 9、画面に Thymeleaf、データベースの読み書きに Spring Data JDBC、表の変更の管理に Flyway、安全の仕組みに Spring Security、パスワードの保存に Argon2id（Bouncy Castle）、部品の境目の検査に Spring Modulith
   - テスト：JUnit、AssertJ、Testcontainers（本物の PostgreSQL で確かめる）、JaCoCo（カバレッジ）、Playwright（画面からの通し。Java 版）、axe（使いやすさの自動検査。Java 版）
   - 検査：Checkstyle（循環的複雑度も見る）、Spotless と google-java-format。画面の小さな JavaScript には ESLint と Prettier
B. 上のうち、データベースの読み書きを JPA（Hibernate）に替える。例は多いが、いつ保存されるかが見えにくくなる
X. Other (please specify)

[Answer]: A

## Q4. [オーナー] ログインの状態の持ち方

A. 推測できない番号をブラウザーの Cookie に入れ、中身はサーバーに保存する。Cookie は画面のプログラムから読めないようにし、ほかのサイトからの送信を断る。サーバーに保存する番号は、元に戻せない形にする。ログアウトや停止が、すぐに効く
B. 署名付きの情報（JWT）をブラウザーに持たせる。サーバーに保存しなくてよいが、ログアウトや停止がすぐに効かない
X. Other (please specify)

[Answer]: A

## Q5. [オーナー] 入力できる長さと大きさの上限

機能の設計の点検で、上限の値が決まっていないと指摘されました。値がないと、境目のテストを書けません。

A. 次の値にする。超えたら、ほかの誤りと同じように断る
   - 氏名、単品名、花束の名前、仕入先：100 文字
   - 住所：200 文字、メールアドレス：254 文字、電話番号：20 文字、パスワード：128 文字
   - お届けメッセージ：1,000 文字（U1 での保存の上限。U4 で、要件の 200 文字にする）
   - 品質維持日数とリードタイム：365 日、購入単位と数量：9,999、価格：9,999,999 円
   - 花束 1 つに使う単品：50 行
B. お届けメッセージも、U1 から 200 文字にする
X. Other (please specify)

[Answer]: A

## Q6. [オーナー] U1 で確かめる速さと、止まったときの動き

NFR1 の負荷テスト（20 人、90 日分）は、在庫推移まで動いてから Build and Test で行うことになっています。止まらない割合（稼働率）の目標は、要件にありません。

A. U1 では、1 人で使ったときに、画面の表示と保存の 95% が 1 秒以内に終わることを自動で測る。NFR1 の 2 秒に対して余裕を見るため。稼働率とバックアップの目標は、本番の環境を決めるときに決める。U1 では、プログラムを入れ直しても、保存したデータとログインが残ることと、データベースが止まっても、戻れば手を加えずに使えることを確かめる
B. 稼働率の目標（例：1 か月で 99.5%）とバックアップの条件も、ここで決める
X. Other (please specify)

[Answer]: A

## Q7. [オーナー] 画面の作り（Q1 で Java を選んだため追加）

A. 画面は TypeScript と React で作り、Java のプログラムに含めて 1 つとして動かす。よい点は、読み込み中や保存中の見せ方と、花束の行の増減を作りやすく、このリポジトリの画面の開発ガイドの例にも近いこと。悪い点は、言語が 2 つになり、画面とのやり取りの部分も作ること
B. 画面も Java 側で作る（Thymeleaf）。よい点は、言語がほぼ Java だけになり、作る量が減ること。悪い点は、画面の動きに少しの JavaScript が要り、後から動きの多い画面にしにくいこと
X. Other (please specify)

[Answer]: B

## Consolidated Summary Confirmation

- Q1 言語と全体の作り：サーバーは Java 25 と Spring Boot 4.2。画面も含めて 1 つのプログラムとして動かす
- Q2 データベース：PostgreSQL 18。開発と CI では Docker で動かす
- Q3 使う道具：Gradle、Thymeleaf、Spring Data JDBC、Flyway、Spring Security、Bouncy Castle、Spring Modulith。テストは JUnit、AssertJ、Testcontainers、JaCoCo、Playwright（Java 版）、axe（Java 版）。検査は Checkstyle、Spotless（google-java-format）、JavaScript には ESLint と Prettier。正確な版はステップ計画で示す
- Q4 ログインの状態：Cookie の番号と、サーバーでの保存。ほかのサイトからの送信を断る
- Q5 上限：氏名や名前 100 文字、住所 200、メール 254、電話 20、パスワード 128、メッセージ 1,000（U4 で 200）、日数 365、購入単位と数量 9,999、価格 9,999,999 円、花束の単品 50 行
- Q6 速さと停止：U1 は 1 人で使って 95% が 1 秒以内。入れ直しとデータベースの停止から戻ることを確かめる。稼働率とバックアップの目標は、本番の環境を決めるときに決める
- Q7 画面の作り：Java 側で Thymeleaf を使って作る。保存中のボタンと花束の行の増減だけ、小さな JavaScript を使う。読み込み中はブラウザーの表示に任せ、「読み込んでいます…」の文章は出さない

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct

## Requested Changes Feedback

What should change?

[Answer]: 2 言語はJava

## Requested Changes Feedback

What should change?

[Answer]: 2

（「2. 画面も Java 側（Thymeleaf）で作る。ほかは 1 と同じ」を選んだ返事）
