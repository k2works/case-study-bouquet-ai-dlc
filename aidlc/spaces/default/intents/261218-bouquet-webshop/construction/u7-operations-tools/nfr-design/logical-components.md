# まとまりと境目 - U7 手順書の道具

U1 のまとまり（パッケージ）を使います。新しいまとまりは、`tool` の 1 つです。新しい外部ライブラリも、新しい設定の秘密の値も、表の変更（V8）もありません。

## まとまりごとに足すもの

| まとまり | 足すもの |
| :--- | :--- |
| tool（新規） | 道具の入口（起動のクラス）、操作の名前で分ける処理、標準入力の読み方、結果の行と終了の状態、ログの 1 行。画面の部品（`screen`、Thymeleaf）に依存しない。Modulith の `allowedDependencies` は `shared`、`accounts::parts`、`ordering::parts`。取引は張らない |
| accounts | `parts` に道具だけの入口を足す（スタッフの追加、停止、パスワードの再設定、会員の本人の照合、会員の消去、ログインの状態を切る）。ログインの状態を作る処理に、行の共有ロックと、有効・存在・保存用の値の確かめを足す。「@erased.invalid」を断る検査を、登録とスタッフの追加に足す。Argon2id の形でない保存用の値を「一致しない」にする |
| ordering | `parts` に道具だけの入口を足す（受注の消去、会員の受注の消去、残っていないことの確かめ）。受注の受け付けに、会員の連絡先の共有ロックと、消去済みの会員の断りを足す |
| shared | 変えない（`EventLog` の項目は足さない） |
| 画面（storefront、staffconsole、web） | 変えない |

## 受け持ちと依存の向き

| 受け持ち | すること |
| :--- | :--- |
| tool | 引数と標準入力を確かめ、`parts` の道具だけの入口を呼び、結果を出力に変える。業務ルールを持たない |
| accounts、ordering の `parts` | 業務ルール（停止、消去、確かめ）と、1 つの取引とロック。画面の部品から呼べない |
| 境目の検査 | `tool` は、`accounts`、`ordering` の `parts` だけに依存する。`screen` 系は `tool` に依存しない（NFR5.39、NFR11.19）。`tool` の入口が、Web の部品（Controller、Spring MVC）を読み込まない |

## 道具の入口の組み立て（NFR5.39）

| 決め | 内容 |
| :--- | :--- |
| 起動のクラス | `com.bouquet.tool.ToolMain`（`main` を持つ）。`@SpringBootApplication` は付けない。`ToolConfiguration`（`@Configuration`、`@EnableAutoConfiguration`）を `SpringApplicationBuilder` で起動し、`web(NONE)`、`bannerMode(OFF)`、プロファイル `tool` を、動いているプロファイルに足す形（`spring.profiles.include`）で、`bouquet.tool.enabled=true` を指定する。接続先は `application-dev.yml`（開発者のパソコン）にあるので、手順書の Gradle のタスクは、画面のアプリを動かすタスク（`bootRun`）と同じプロファイル（`dev`）を指定する。起動の中で例外が出たとき（接続に失敗など）は、`ToolMain` の 1 か所で受け、`結果: 故障` を標準出力に出して、終了の状態 2 にする（Spring の起動の失敗の表示は標準エラーに出す） |
| 走査の範囲 | `ToolConfiguration` の `@ComponentScan` は、`com.bouquet.accounts`、`com.bouquet.ordering`、`com.bouquet.catalog`（ordering の依存先）、`com.bouquet.shared`、`com.bouquet.tool` に限り、`@Controller`、`@ControllerAdvice`、`@Configuration` の画面側の設定（`web` と `staffconsole`、`storefront` の設定）は走査しない。`web`、`staffconsole`、`storefront` は走査の範囲に入れない |
| 自動設定 | Web、セキュリティ、Thymeleaf の自動設定を除外する。データソース、JDBC、取引は残す。Flyway は動かさない（`spring.flyway.enabled=false`） |
| 画面のアプリ側 | `BouquetApplication` は変えない。`com.bouquet.tool` のクラスには `@ConditionalOnProperty(name = "bouquet.tool.enabled", havingValue = "true")` を付け、画面のアプリの走査に入っても動かない |
| 部品の入手元 | `PasswordHasher` と `HashingSlots` は `accounts/internal` にあり、走査の範囲に入る。接続の設定は、アプリと同じ `application.yml`（待ちの上限）と `application-dev.yml`（接続先）を使い、道具のプロファイルで足すのは、ログの出力先（標準エラー）と `lock_timeout` だけ |
| ログの出力先 | `logback-spring.xml` の `springProfile name="tool"` で、標準エラーに出す（道具専用の設定の置き場） |
| 構造のテスト | (1) 画面のアプリを Web つきで起動したとき、`tool` の Bean が 1 つもない。(2) 道具の入口を起動したとき、Web のサーバーとコントローラーの Bean がない。(3) Modulith の依存の検査に `tool` の行を足す |

## 確かめと計測（NFR11.19、NFR11.20、NFR11.21）

| 決め | 内容 |
| :--- | :--- |
| 試験の印 | U7 のテストに `@Tag("u7")` を付け、`-Punit=u7` で動かせる。「すべて確かめる」操作に u7 の行を足す |
| 行カバレッジ | 全体 80% 以上を U1 のとおり守る。`tool` と、停止・消去・確かめの業務ルールの部分（accounts と ordering の道具だけの入口）は、JaCoCo のパッケージごとの報告で 90% を目標にする（目標に届かなくても止めない） |
| 警告と複雑度 | Checkstyle と Spotless の違反 0 件、循環的複雑度 10 以下を、U1 の操作で守る |
| 手順書の実機の確かめ | Code Generation の最後のステップで、書いた人とは別の人（オーナー）が、手順書のとおりに、Gradle のタスクで各操作を動かし、結果の行を読み取れることを確かめる（AC5.3.1）。結果は、手順書の確かめの記録に残す |

## 動かし方

- Gradle のタスク（`./gradlew -p apps/bouquet` の下に 1 つ）が、`tool` の起動のクラスを動かし、標準入力をつなぎ、ログを標準エラーに出す。jar からも同じクラスを動かせる（手順書には載せない）。
- 道具は、起動で Flyway を動かさない。表の形が最新であることを、手順書の前提にする。

## 今あるテストの直し

- 受注の受け付けの保存に共有ロックと消去済みの断りが入るので、U4 の受け付けのテストに、消去済みの会員の行を足す（期待値は変わらない）。
- ログインの状態を作る処理に確かめが入るので、U2 のログインのテストに、停止、消去、前の保存用の値の行を足す。
- 構造のテスト（境目の検査）に、`tool` の行を足す。

## コミットの分け方

- 構造の変更（`tool` のまとまりの追加、`parts` の入口の追加）と、動作の変更（ロック、断りの追加）は、別のコミットにする。

## 故障の広がり

| 故障する所 | 影響 |
| :--- | :--- |
| 道具の入口 | その 1 回の操作だけ。画面のアプリは動き続ける |
| 道具の操作（取引） | 何も変わらない。もう一度実行できる |
| ロックの待ち | 受注の受け付けを、待ちの上限（道具の側は 4 秒、受け付けの側は命令の打ち切りの 5 秒）まで待たせる。超えると、道具は故障で終わる |
| データベース | U1 と同じく、すべて |

## Sources

- `nfr-requirements/tech-stack-decisions.md`、`nfr-requirements/security-requirements.md`
- `functional-design/functional-spec.md`、`functional-design/entities.md`、`inception/domain-design/components.md`
- `inception/contract-design/contract-summary.md`、`construction/u6-stock-projection/nfr-design/logical-components.md`
