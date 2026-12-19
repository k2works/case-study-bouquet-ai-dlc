# 質問 - U2 アカウントと役割：動かす環境

オーナーの「おすすめで進めて」という指示により、おすすめの答えを入れています。まとめの確認でお見せします。

## Q1. [オーナー] 動かす環境

A. U1 のまま使う。サーバー、クラウド、CI の設定は足さない。費用は増えない
B. U2 に合わせて、環境を足す
X. Other (please specify)

[Answer]: A

## Q2. [オーナー] ログインの失敗の記録に使う鍵の置き場

A. 手元の設定ファイル `apps/bouquet/.env.local` に置く。準備の操作（`setupDev`）が、足りない項目だけを足す。今ある値は変えない。手順書に、U1 から使っている人は 1 回動かし直すことを書く
B. 開発者が自分で値を作って書く
X. Other (please specify)

[Answer]: A

## Q3. [オーナー] 作り方の設計の点検で残った、小さい指摘 2 件

A. 2 件とも直す。1 つ目は、ログイン全体で 10 秒を超えないように、段ごとの待つ時間の上限を決める。2 つ目は、期限の延長を、待たずに 1 つの命令で行う形に決める
B. 直さずに、コードを書くときに決める
X. Other (please specify)

[Answer]: A

## Q4. [オーナー] JavaScript を止めたブラウザーで、ログアウトの後に「戻る」で前の画面が見えることがある弱点

A. 受け入れる。そこからの操作はすべて断る。条件の NFR6.7 に、JavaScript が動く場合に限ると書き足す
B. 受け入れない。JavaScript が動かないときは、ログインが要る画面を使えないようにする
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 環境：U1 のまま使う。サーバー、クラウド、CI の設定は足さない
- Q2 鍵：手元の設定ファイルに、準備の操作が足す。今ある値は変えない。手順書に 1 回動かし直すことを書く
- Q3 小さい指摘：2 件とも、作り方の設計を直す
- Q4 弱点：受け入れる。条件の NFR6.7 に、JavaScript が動く場合に限ると書き足す

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
