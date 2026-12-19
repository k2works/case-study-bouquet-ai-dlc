# 質問 - U1 最初に通す版：動かす環境

作り方の質問と一緒にオーナーへお見せした 5 つです（お見せしたときの番号は E1〜E5）。

## Q1. [オーナー] 動かす場所（E1）

A. 開発者のパソコンと GitHub の CI だけ。クラウドの費用はかからない
B. 見せるための環境を、クラウドに用意する
X. Other (please specify)

[Answer]: A

## Q2. [オーナー] データベースの動かし方（E2）

A. `apps/bouquet/` に専用の Docker の設定を置く。今ある `docker-compose.yml` は変えない。つなげるのは、そのパソコンの中からだけ
B. 今ある `docker-compose.yml` に足す
X. Other (please specify)

[Answer]: A

## Q3. [オーナー] パスワードの置き場（E3）

A. 手元だけの設定ファイルを、準備の操作でランダムな値から作る。Git には入れず、見本だけを入れる
B. 開発者が、見本を写して自分で値を書く
X. Other (please specify)

[Answer]: A

## Q4. [オーナー] CI（E4）

A. `main` への Pull Request と、`main` に入ったときに、ビルド、検査、すべてのテストを動かす。GitHub の設定ファイルを 1 つ足す
B. すべての push で動かす
X. Other (please specify)

[Answer]: A

## Q5. [オーナー] 手順書（E5）

A. 開発環境の準備と起動の手順を、`docs/operation/bouquet/` に書く
B. `apps/bouquet/` の README にだけ書く
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1 場所：開発者のパソコンと GitHub の CI だけ。クラウドの費用はかからない
- Q2 データベース：`apps/bouquet/` に専用の Docker の設定を置く。今ある `docker-compose.yml` は変えない。つなげるのは、そのパソコンの中からだけ
- Q3 パスワード：手元だけの設定ファイルを、準備の操作でランダムな値から作る。Git には入れず、見本だけを入れる
- Q4 CI：`main` への Pull Request と、`main` に入ったときに、ビルド、検査、すべてのテストを動かす。GitHub の設定ファイルを 1 つ足す
- Q5 手順書：開発環境の準備と起動の手順を、`docs/operation/bouquet/` に書く

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
