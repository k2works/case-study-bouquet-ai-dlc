## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Iteration:** 1
**Date:** 2026-12-19T09:05:21Z
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > Infrastructure Services（Flyway の行）と「版、写し、戻し方」 | `app` は起動のとき「表の版が合うかだけを見る」とあるが、「合う」の意味が決まっていない。Flyway の既定の検証は、保存場所にあってコードにない変更（新しい版が足した変更）を見つけると起動を拒む。そのため、表を変えた版から前の版へ `./bouquet rollback` すると、前の版が起動しない恐れがある。これは NFR14.2（表は戻さず、前の版でも動く）と、「起動しなかったとき前の版で起動し直す」の両方を壊す。cicd-pipeline.md の「版を 2 つ作り、上げて戻す」確かめも、2 つの版で表の変更が違うと決めていないため、これを捕まえられない。 | 起動時の検査を明記する。例えば、コードにある変更がすべて適用済みであることだけを見て、保存場所のほうが新しいことは許す（Flyway の `ignoreMigrationPatterns` などで未来の変更を許す）。さらに、単位の終わりの上げ戻しの確かめは、表の変更を 1 つ足した版と足す前の版の組で行うと書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > 秘密の値と設定、Infrastructure Services（使い手 `bouquet_owner`、`bouquet_app`） | 権限の分け方の作り方が書かれていない。(1) PostgreSQL の入れ物は、管理者の `POSTGRES_PASSWORD` を必ず要求するが、`.env` の項目にない。`bouquet_owner` を管理者にするのか、別に作るのかも不明。(2) `bouquet_app` は誰がどの時点で作り、パスワードをどう渡すのか。SQL の変更ファイルは `.env` の値を知らない。(3) 後から足す表に `bouquet_app` の権限をどう付けるか（既定の権限、操作の記録と在庫の増減だけは足すことと見ることのみ）が不明。(4) 起動時に表の版を見るには、`bouquet_app` が Flyway の履歴表を読める必要がある。(5) 「ふだん動く仕組みに owner のパスワードを渡さない」と言うが、`.env` の 2 つの値を Compose で丸ごと渡すと破れる。`create-admin`、`reset-admin-password` が、どちらの使い手で動くかも決まっていない。実装する人が推測する部分が大きく、NFR3.1 と BR7.2 の守りが実際に効くかが決まらない。 | 次を書く。入れ物の管理者と `bouquet_owner` の関係、2 人の使い手の作り方と作る時点（空の保存場所だけ、または毎回）、後から足す表への権限の付け方、履歴表の読み取り権限、`app`、`migrate`、命令用の入れ物それぞれに渡す環境の値、命令ごとの使い手。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > 待ち合いでほかの操作を止めないための数 | 前の段階の指摘への答えとして足りるが、保証は一部しか仕様にない。「8 本以上」は引き算の結果で、見る操作と基本情報の変更には、数の上限も、取り置きもない。基本情報の変更は、在庫の処理と同じ単品の行を待つことがあるが、同時の数 8 の外にある。ログインの確かめの同時 4 を超えたときの待ち時間と、失敗の返し方も書かれていない。待つ時間の「最長 10 秒」にも、つなぎの空きを待つ 5 秒（performance-design.md）は含まれていない。 | 同時の数の上限をかける範囲（基本情報の変更を含むか）、ログインの待ち時間と失敗の返し方、つなぎの待ち時間の設定値を書く。NFR7.2 のテストで、同時 20 件の間にほかの単品の基本情報の変更も成功することを確かめる。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > 待ち受け（画面）、`./bouquet start` の説明 | 本人が決めたとおり 8080 番を使うが、今この PC では別の Java の仕組みが 8080 番を使っている（questions ファイルの記述）。空きの確かめの方法が書かれていない。macOS では、特定のアドレスでの公開が、別の仕組みの全アドレス待ちと並んで成功することがある。ブラウザは `localhost` を先に `[::1]` で開くため、IPv6 で待つ別の仕組みに届き、この仕組みに届かないことが起こりうる。 | 空きの確かめを、IPv4 と IPv6 の全アドレスで待っているものを見つける方法（例 `lsof -iTCP:<番号> -sTCP:LISTEN`）と決める。ほかのものがいたら起動しない。ほかの仕組みを止めるのは本人の手順として書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > Deployment（storage、仕組みの入れ物） | 動かす場所の細部が決まっていない。(1) PostgreSQL 18 の入れ物は、置き場所の約束が前の版と違う。置き場所を `/var/lib/postgresql/data` に付けると、名前の付いた置き場所に入らず、入れ物を作り直すとデータが消える（NFR9.1 の起動し直しのテストが、それを捕まえる）。(2) Compose は置き場所の名前に名前（`bouquet-pure`）を前置きするため、`bouquet-pure-db-data` の実際の名前が変わる。(3) `jre-noble` の入れ物に確かめの道具（curl など）が入っているとは限らず、Docker の確かめの作り方が不明。(4) `logs/` を付ける入れ物の使い手の番号が決まっておらず、Linux の GitHub の `container` の段で書き込めない恐れがある。(5) `.bouquet/` が Git に入らないことが書かれていない。 | 置き場所を付ける場所と名前の指定、確かめの命令、使い手の番号と `logs/` の権限、`.bouquet/` の除外を足す。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md > GitHub Actions の作り（同じブランチの新しい push、秘密の値） | GitHub の同時実行の制御（concurrency）は、実行中を 1 つ、待ちを 1 つしか持たず、それより古い待ちを取り消す。そのため、短い間に 3 回以上 push すると、途中の push の確認が飛び、「どの push で壊れたか分かる」という理由が満たされない。また Gitleaks の「全部の履歴」は、既定の浅い取得では履歴を調べられない。使う部品の「公式のものに限り」が、GitHub が出す部品だけか、各道具の公式か、決まっていない。 | 順に待たせず、push ごとに別々に動かす（制御を付けない）か、飛ぶことを受け入れると書く。Gitleaks の段で全履歴を取得すると書く（`fetch-depth: 0`）。「公式」の範囲と、使う部品の一覧を決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/monitoring-design.md > Metrics & KPIs、Alerts、SLIs / SLOs、末尾の段落 | 文書同士が食い違っている。見る数は 5 つあるのに、末尾は「4 つの数を数える例」と書き、observability-design.md は 3 つとしている。「記録の大きさ 1 GB」の目安は、片付けの上限と同じ値で、先に気づけない。失敗の割合 0.5% の目安は SLO の 99.5% と同じ値で、割ってから気づく余裕がなく、知らせ（Alerts）にも入っていない。 | 数を 5 つに合わせて、手順書の例の数と upstream の記述をそろえる。目安は SLO や上限より手前の値にする（例 記録は 800 MB、失敗は 0.3%）。または、人が週 1 回見る数であり、知らせは作らないと明記する。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261219-bouquet-web-shop/construction/u1-walking-skeleton/infrastructure-design/infrastructure-specification.md > 待ち合いでほかの操作を止めないための数（ログインの 2 秒）、この段階で補った設計 | 上流の文書との食い違いが残っている。置き換えると書いたのは、performance-design.md のつなぎ 10 本と `staff_session` だけ。scalability-design.md の「つなぎ 10 本が実際の上限」と、見直すきっかけの表、security-design.md と performance-design.md の「1 回 100 から 500 ミリ秒」（ここは 100 から 300 に変えている）が、そのまま残る。また、バックアップは版を上げるときだけで、次の単位 U8 までの失ってよい範囲（RPO）が書かれていない。 | 置き換える項目の一覧に、scalability-design.md のつなぎ、security-design.md と performance-design.md のパスワードの時間を加える。RPO は「U8 の毎日の控えができるまで、表を変える版を上げる前の写しだけ」と明記する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage infrastructure-design` | pass: true、gaps 0、orphans 0、invalid 0 | 上流の NFR は、すべて対応づけがある。内容の正しさまでは見ない。この見直しでは、表の数の計算と、上の 2 件の Major を確かめた |

### Summary

前の段階の指摘（つなぎが尽きること、待ち受けの設計）は、数の表と待ち受けの行でおおむね解決している（20 − 8 − 4 = 8 の計算も合う）。ただし、前の版への戻し方が表の検査と食い違う恐れと、権限と秘密の値の作り方が書かれていない点は、実装する人が推測する部分が大きく、この 2 件を先に直す必要がある。Major は 2 件で READY の範囲内（2 件以下）だが、直してから実装に入ることを勧める。
