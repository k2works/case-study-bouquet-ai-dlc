# まとまりと境目 - U2 アカウントと役割

U1 のまとまり（パッケージ）を使い、新しいまとまりは作りません。

## まとまりごとに足すもの

| まとまり | 足すもの | 呼べる相手の変更 |
| :--- | :--- | :--- |
| shared | 断る理由 2 つ（SESSION_EXPIRED、LOGIN_STOPPED）、入口の 2 つの形、注意のログ | なし |
| accounts | 失敗の記録、ログインの段、期限の判断と更新、C2 の 3 つの入口、ログアウト、掃除、鍵の確かめ、表の手順 V4 | なし |
| catalog、ordering | 入口の呼び方を新しい形に替える。決まりは変えない | なし |
| web | `/session` と `/session/extend`、期限の知らせの部品と JavaScript、欄の誤りの部品、戻り先の型と作り直し | **accounts の画面用の入口を足す（Q2）** |
| storefront | S-08、S-09、見出しのログアウト、得意先の戻り先の一覧 | なし |
| staffconsole | S-10、S-13、メニューの出し分け、見出しのログアウト、スタッフの戻り先の一覧 | なし |

- web が使えるのは、accounts の画面用の入口（`screen`）だけです。accounts は web を使わないので、依存の輪はできません。Spring Modulith の検査の決まりを、この 1 行だけ広げます。
- 2 時間、5 分、5 回、15 分、24 時間の値は、accounts の 1 つの場所に置きます（NFR11.7）。画面へは、画面用の入口が残りの秒の数として渡します。
- U1 の条件（カバレッジ、警告、複雑度、境目の検査）は、U1 と同じ「すべて確かめる」操作で確かめます（NFR11.6）。

## 画面の枠の受け持ち

| 受け持ち | 置く所 |
| :--- | :--- |
| ログインしている人の名前、ログアウト | それぞれの画面のまとまりの枠 |
| 期限の知らせの領域、残り時間の属性 | web の共通の部品。2 つの枠が読み込む |
| 業務の入口を呼ばない画面で「画面を開いたことを伝える」 | それぞれの画面のまとまりの、画面を開く共通の処理 |
| 戻り先の一覧 | それぞれの画面のまとまり。U3 以降は、自分の画面の行を足す |

## 設定

| 設定 | 使う所 | ないとき |
| :--- | :--- | :--- |
| `BOUQUET_LOGIN_FAILURE_KEY` | accounts | 起動せずに止まり、`setupDev` をもう一度動かすように案内する。U1 から使っている人は、U2 の版を初めて動かす前に 1 回必要 |

`.env.example` に項目の名前と説明を足します。`setupDev` は、今ある `.env.local` の行を変えずに、足りない項目だけを末尾に足します。今の `createLocalSettings` は、名前が `_PASSWORD` で終わる項目にだけ値を作ります。`BOUQUET_LOGIN_FAILURE_KEY` には、別の決まりで、32 バイトの乱数を標準の Base64 にした値を作ります。`.env.example` に例の値がある項目（お店の電話番号など）は、足りなければその値のまま足します。書き込みの途中で止まっても元のファイルが壊れないように、同じ場所の別のファイルに全部書いてから入れ替えます。本人だけが読める権限は保ちます。画面には、足した項目の名前だけを出し、値は出しません。

## 故障の広がり

| 故障する所 | 影響 |
| :--- | :--- |
| accounts の失敗の記録 | 新しいログインができない。ログインしている人は使える |
| `/session`、`/session/extend` | 期限の知らせと延長。業務の操作は使える |
| 画面の JavaScript | 期限の知らせと自動の移動。ほかの操作は使える |
| データベース | U1 と同じく、すべての画面 |

## Sources

- `nfr-requirements/` の `security-requirements.md`、`scalability-requirements.md`、`tech-stack-decisions.md`
- `functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`、`inception/domain-design/components.md`
- `construction/u1-walking-skeleton/nfr-design/logical-components.md`、`nfr-design-questions.md`（Q2）
