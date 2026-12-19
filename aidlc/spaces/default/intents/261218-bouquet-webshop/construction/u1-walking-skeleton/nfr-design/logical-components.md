# まとまりと境目 - U1 最初に通す版

1 つの Java のプログラムの中を、部品ごとのまとまり（パッケージ）に分けます（Q1）。言葉は `components.md` と同じです。

## まとまり

| まとまり | 中身 | 呼べる相手 | データの置き場 |
| :--- | :--- | :--- | :--- |
| shared | 契約 C0 の値と結果の形、断る理由、日本時間の時計、上限の値 | なし | なし |
| accounts | 会員登録、ログイン、操作者の確認（C1）、初期データ | shared | スキーマ `accounts` |
| catalog | 単品と花束、日数の計算（C3） | shared、accounts の部品用の入口 | スキーマ `catalog` |
| ordering | 確定用の番号、受注（C4）、受注一覧 | shared、accounts と catalog の部品用の入口 | スキーマ `ordering` |
| storefront | S-01、S-02a〜S-02c、S-08、S-09 | shared、web、3 つの業務の部品の画面用の入口 | なし |
| staffconsole | S-03、S-04、S-04b、S-05b、S-10 | 同上 | なし |
| web | Cookie、CSRF、応答の見出し、故障の画面、ログ、共通の見た目、`/health` | shared | なし |

## 入口の 2 つの種類

| 種類 | 呼べる人 | 許可の確認 |
| :--- | :--- | :--- |
| 画面用の入口（`screen`） | storefront、staffconsole | 入口の最初で、ログインの番号を accounts に渡して確かめる |
| 部品用の入口（`parts`） | ほかの業務の部品 | 呼び出した部品の確認を信用する（ADR-006） |

- それぞれの部品の中身（保存の処理や表の形）は、ほかの部品から使えないようにします。
- この表に反する依存と、依存の輪は、Spring Modulith の検査で失敗にします。画面のまとまりが部品用の入口を使うことも、同じ検査で失敗にします。
- ほかの部品のスキーマを読む SQL がないことは、自動テストで確かめます。SQL と表の対応の文字列を調べます。
- スキーマをまたぐ外部キーは作りません。指した相手があることは、業務の部品の入口で確かめます。単品、花束、得意先を物理的に消す操作は、最初のバージョンにありません。

## 自動検査の作り方

新しいライブラリは足しません。承認済みの道具だけで作ります。

| 検査 | 道具 |
| :--- | :--- |
| まとまりの依存と輪 | Spring Modulith の検査 |
| ほかの部品のスキーマを読む SQL の禁止 | JUnit のテスト。各まとまりのソースの文字列に、ほかのスキーマの名前がないことを調べる |
| `th:utext` など、命令として出す書き方の禁止 | JUnit のテスト。画面のひな形のファイルをすべて調べる |
| shared の時計のほかで今の日時を求めることの禁止 | Checkstyle の、決まった文字の並びを禁じる検査 |

Spring Modulith では、次のように表します。

- shared は、中身をすべて公開するまとまり（`OPEN`）にします。
- web は、画面のまとまりだけが使えるようにします。
- `screen` と `parts` は、名前付きの入口（`@NamedInterface`）にします。
- どのまとまりも、使ってよい相手を `allowedDependencies` に書きます。画面のまとまりには `screen` だけ、業務の部品には `parts` だけを書きます。

## 故障の広がり

| 故障する所 | 影響 | 見せ方 |
| :--- | :--- | :--- |
| データベース | すべての画面 | 失敗の画面。この画面は、データベースを読まずに作る |
| accounts | ログインが要るすべての操作。S-01 は、ログインの Cookie がなければ見られる | 同上 |
| catalog | 商品一覧、単品と花束の登録、注文 | 同上 |
| ordering | 注文と受注一覧。単品と花束の登録は使える | 同上 |
| プログラム全体 | すべて | ブラウザーのつながらない表示。動かし直せば戻る |

共有しているのは、データベースの接続（最大 10 本）と、プログラムのメモリーです。部品ごとに分けて動かすことは、今の規模（20 人）では行いません。

## Sources

- `nfr-requirements/` の `security-requirements.md`、`scalability-requirements.md`、`reliability-requirements.md`、`tech-stack-decisions.md`
- `functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`
- `nfr-design-questions.md`（Q1）、`reviews/review-01.md`（R-07）
