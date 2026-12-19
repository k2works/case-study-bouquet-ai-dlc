# テストの動かし方 - U1 最初に通す版

テストの順番は TDD です。決まりの全文は `code-generation-plan.md` の Testing Contract にあります。

## 準備

- Java 25、Docker、Node 24 以上が要ります。Docker は動かしておきます。
- テストの道具は JUnit、AssertJ、Testcontainers、Playwright（Chromium）です。版は `code-generation-plan.md` のとおりです。
- `.env.local` は要りません。テストは、自分でデータベースとランダムなパスワードを用意します。
- 画面からのテストの前に、Chromium を 1 回入れます。

```bash
apps/bouquet/gradlew -p apps/bouquet installTestBrowser
```

## このユニットのテストを動かす

U1 のテストのクラスには、すべて `@Tag("u1")` を付けます。次のコマンドは、この目印が付いたテストだけを動かします。リポジトリのいちばん上のフォルダーで動かします。

部品のテストと、データベースを使うテスト：

```bash
apps/bouquet/gradlew -p apps/bouquet test -Punit=u1
```

画面からの通しのテスト：

```bash
apps/bouquet/gradlew -p apps/bouquet e2eTest -Punit=u1
```

1 つのクラスだけを動かすとき（Red と Green の確かめに使います）：

```bash
apps/bouquet/gradlew -p apps/bouquet test -Punit=u1 --tests 'com.bouquet.accounts.*'
```

最初のコマンドは、Step 2 の終わりに、起動するだけのテストで動くことを確かめます。

## テストの量

| まとまり | 部品のテスト | データベースを使うテスト |
| :--- | :--- | :--- |
| shared | 8 | なし |
| accounts | 18 | 14 |
| catalog | 14 | 10 |
| ordering | 14 | 13 |
| web（許可、CSRF、見出し、ログ、故障） | 6 | 18 |
| 画面からの通しのテスト（storefront、staffconsole） | 15 | |

数は目安です。1 つの部品に 5〜8 個（Standard）を下回らないようにします。どの部品も、うまくいく場合と、2 つ以上の誤りや境目の場合を含めます。

## カバレッジ

- 全体の行カバレッジ 80% 以上を、プロジェクト全体の下限として設定します。上のコマンドでは判定せず、Build and Test で、すべてのテストを動かして確かめます。
- 業務の決まりの部分（accounts、catalog、ordering の決まり）は 90% を目標とし、値を記録します。

## 代わりのもの（モック）の使い方

- データベースは本物の PostgreSQL 18 を使います。代わりのものは使いません。
- 業務の決まりのテストでは、ほかの部品の入口だけを、テスト用の小さな実装に替えます。自分の部品の中は替えません。
- 時計は、テスト用の決まった日時に替えます。待つだけの処理は書きません。

## テストのデータ

- 氏名、住所、電話番号、メールアドレスには、例用の値だけを使います。メールアドレスは `example.com` にします。
- 各テストは、自分のデータを自分で作ります。ほかのテストの順番に頼りません。
- スタッフのパスワードは、実行のたびにランダムに作ります。値は、テストの出力にも、失敗の文章にも出しません。
- 失敗したときに残すのは、テスト結果と画面の写真だけです。`apps/bouquet/build/` の下に出します。
