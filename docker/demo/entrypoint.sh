#!/bin/sh
# デモ環境（Heroku）の起動。置き場所が渡す DATABASE_URL（postgres://利用者:パスワード@ホスト:番号/名前）を、
# 仕組みが読む設定に直し、表を用意してから画面を動かす。架空のデータだけの環境で使う。
# Heroku Postgres の使い手は 1 つで、使い手を作れない。そのため、表の変更は /app/migration の写し（使い手の作成と権限を除いたもの）を使う。
set -eu

if [ -z "${DATABASE_URL:-}" ]; then
  echo "DATABASE_URL がありません。デモ環境の保存場所（Heroku Postgres）をつないでください。" >&2
  exit 1
fi

rest="${DATABASE_URL#*://}"
userinfo="${rest%%@*}"
hostpart="${rest#*@}"
# 暗号化は必須（Heroku Postgres は暗号化を求める）。PC の中の確かめで暗号化のない保存場所を使うときだけ、DB_SSLMODE=disable を渡す。
sslmode="${DB_SSLMODE:-require}"
DB_LOGIN="${userinfo%%:*}"
DB_OWNER_PASSWORD="${userinfo#*:}"
DB_URL="jdbc:postgresql://${hostpart%%\?*}?sslmode=${sslmode}"
# 控えを読む使い手のパスワード（無作為の 24 バイトの 16 進数 48 文字）。表の変更が形を確かめるために要る。起動のたびに作り、どこにも残さない。
# デモの入れ物には、控えを読む使い手そのものがない（下の migrate は、使い手の作成を除いた変更を使う）。
DB_BACKUP_PASSWORD="$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')"
export DB_LOGIN DB_OWNER_PASSWORD DB_URL DB_BACKUP_PASSWORD

java -jar /app/bouquet.jar migrate
exec java -jar /app/bouquet.jar serve
