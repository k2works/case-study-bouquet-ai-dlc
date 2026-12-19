# 動かす環境の設計（U1 細く通す）：質問

アプリは、この PC の中だけで動かします（project.md）。配置先、規模、監視、控えは、これまでに決まっているため尋ねません。残っているのは、動かし方と置き場所です。

## Q1. [AWS プラットフォーム] コマンドの形

起動、スタッフの登録、作り直し、検査を、どのように動かしますか？

A. Maven のコマンドと、`apps/bouquet/` に置く短い起動用の PowerShell スクリプトで動かす。例：`.\bouquet.ps1 start`、`.\bouquet.ps1 verify`。アプリだけで完結し、Node.js が要らない。リポジトリのほかのタスク（Gulp）とは別の入り口になる
B. リポジトリの Gulp のタスクとして足す。例：`npx gulp bouquet:start`。今の運用スクリプトとそろう。アプリを動かすのに Node.js も要る
C. Maven と Java のコマンドを、README を見ながら直接打つ。足すファイルはないが、打つ文が長く、間違えやすい
X. Other (please specify)

[Answer]: B

## Q2. [AWS プラットフォーム] データと記録のファイルの置き場所

H2 のファイルと、動作の記録を、どこに置きますか？どちらも git には入れません。

A. アプリのフォルダーの中（`apps/bouquet/var/`）。すぐに見つかり、消すのも簡単。リポジトリを取り直すとなくなるが、作り直せる
B. 利用者のフォルダーの中（`%USERPROFILE%\.bouquet\`）。リポジトリを消しても残る。リポジトリを 2 つ取り出すと、同じデータを使い合う
X. Other (please specify)

[Answer]: A

## Q3. [AWS プラットフォーム] 待ち受ける番号（ポート）

ブラウザーで開くアドレスの番号をどうしますか？この PC では 9000 が使われています。8000 は文書サイトが使います。

A. 8080。よく使われる番号で覚えやすい。ほかのソフトとぶつかったら、設定で変えられる
B. 8090。ほかの開発用のソフトとぶつかりにくい
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

回答で決まったこと：

- 起動、スタッフの登録、作り直し、検査は、リポジトリの Gulp のタスクとして足す（Q1）
- データと記録は `apps/bouquet/var/` に置き、git には入れない（Q2）
- ブラウザーで開くアドレスは `http://127.0.0.1:8080` とする（Q3）

質問せずに、次のように決める案：

1. タスクは `bouquet:start`（起動）、`bouquet:staff`（スタッフの登録）、`bouquet:reset`（作り直し）、`bouquet:verify`（検査をまとめて動かす）、`bouquet:perf`（速さと同時利用を測る）の 5 つ。中では Maven と Java を呼ぶだけにする
2. 足すファイルは `ops/scripts/bouquet.js`。`gulpfile.js` に登録し、使い方を `docs/operation/` に 1 つの手順書として足す
3. `bouquet:verify` の中身は 1 つの Maven のコマンドで、Node.js がなくても直接動かせる
4. 番号やファイルの場所を変えたいときは、環境変数で渡す。秘密の値は 1 つもない
5. `.gitignore` に `apps/bouquet/var/` と、Maven が作る `target/` を足す
6. コンテナとクラウドは使わない。今ある Docker の設定も変えない
7. 統合先に入れる前に `bouquet:verify` を通し、入れたあとにアプリを起動して、できているところまでの流れを確かめる。問題があれば `git revert` で戻し、`bouquet:reset` で作り直す
8. GitHub で同じ検査を動かす仕組みは、最後の CI Pipeline（20 番目）で作る。それまでは PC の検査だけとする
9. 非機能の設計の指摘 3 件を、決めごととして書く。在庫推移の読み取りは、InventoryProjection が始める読み取り専用のひとまとまりで、始めた時点の内容だけを読む。確定と在庫の保存は、待ったあとに最新を読む

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
