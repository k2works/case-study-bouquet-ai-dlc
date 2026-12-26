# 質問 - U5 在庫と入荷予定の入力：動かす環境

動かす形、データベース、CI は、U1 から U4 で決めたものを使い、ここでは聞き直しません。新しい外部ライブラリは使いません。答えは、オーナーの「おすすめで進める」という指示に従って、おすすめを選んであります。

## Q1. [オーナー] 動かす環境と CI

U1 から U4 は、アプリを Gradle から直接、データベースだけを Docker で動かし、CI の設定を変えませんでした。U5 も、新しいサーバーや部品が要りません。U5 が足す表は新しい 3 つだけで、今あるデータを変える手順はありません。

A. U1 から U4 の環境と CI の設定をそのまま使う。足すのは、表の変更の手順 1 つ（V7）と、速さを測る操作への U5 の画面と操作だけ。止まったときの探す操作と直す操作は、止まる条件がないので作らない
B. U5 のために、環境や CI の設定を変える。足りないものはないので、変える理由がない
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 動かす環境と CI：U1 から U4 のまま。表の変更の手順 V7 と、速さを測る操作への U5 の追加だけを足す。止まったときの操作は作らない

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
