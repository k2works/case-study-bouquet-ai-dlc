#!/bin/sh
# デモ環境（Heroku）の起動。置き場所が渡す DATABASE_URL（postgres://利用者:パスワード@ホスト:番号/名前）を、アプリが読む設定にする
set -eu

if [ -n "${DATABASE_URL:-}" ]; then
  rest="${DATABASE_URL#*://}"
  userinfo="${rest%%@*}"
  hostpart="${rest#*@}"
  SPRING_DATASOURCE_USERNAME="${userinfo%%:*}"
  SPRING_DATASOURCE_PASSWORD="${userinfo#*:}"
  SPRING_DATASOURCE_URL="jdbc:postgresql://${hostpart%%\?*}?sslmode=require"
  export SPRING_DATASOURCE_USERNAME SPRING_DATASOURCE_PASSWORD SPRING_DATASOURCE_URL
fi

exec java -jar /app/bouquet.jar
