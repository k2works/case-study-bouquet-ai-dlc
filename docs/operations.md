# 動かす手順

業務の仕組みを、手元の PC で動かす人のための手順である。命令はすべて、このフォルダで動かす。命令に失敗すると、理由と直し方を画面に示し、0 でない番号で終わる。

## 初めに知っておくこと

- **毎日の控えは自動では取らない。** PC が壊れると、データは戻せない。控えが要る日は、下の「写しを手で取る」を行う。
- 画面は、動かしている PC の中からだけ開ける。ほかの機器からは開けない。
- `.env`（パスワード）、`backups/`（得意先などの情報を含む写し）、`logs/` は、Git に入れず、人に渡さない。

## 準備

要るもの: Docker Desktop、Java 25（JDK）、Git。初めの準備だけ、部品を取り込むためにネットにつながっている必要がある。

```sh
./bouquet setup
./bouquet create-admin sato 佐藤
./bouquet start
```

1. `setup` は、`.env` と入れ物を作り、表を用意する。パスワードは無作為に作る。`.env` があれば変えない。
2. `create-admin` は、最初の管理者を作り、仮のパスワードを画面に 1 回だけ示す。使えるのは 24 時間で、入った後に自分で決め直す。
3. `start` は、開く場所を示す。ふだんは `http://localhost:8080` である。

## ふだんの操作

| したいこと | 命令 |
|---|---|
| 起動する | `./bouquet start` |
| 止める（データは残る） | `./bouquet stop` |
| 版と、動いているかを見る | `./bouquet status` |
| 管理者の仮のパスワードを出し直す | `./bouquet reset-admin-password <担当者ID>` |

`status` は、動いていて確かめに成功していれば 0、そうでなければ 0 でない番号で終わる。

### 番号が使われていると言われたとき

`start` は、同じ番号を使っているものの名前を示し、起動しない。別の番号を使うには、`.env` の `APP_PORT` を書き換える（例: `APP_PORT=18080`）。使っているものを止める必要はない。

### 起動できないとき

60 秒以内に使えるようにならなければ、失敗を示す。理由は、画面に出た行と `logs/` で見る。保存場所の記録は `docker logs bouquet-pure-db-1` で見る。

## 確認用のデータと日付

注文と入荷の画面ができるまで、在庫予定を見るために使う。本物のデータがある単品には入れられない。

```sh
./bouquet check-data add BA001                     # 今日を初めの日として入れる
./bouquet check-data add BA001 --from 2026-04-01   # 初めの日を決めて入れる
./bouquet check-data remove BA001                  # 確認用のデータだけを消す
```

今日の日付を決めて確かめるときは、止めてから `./bouquet start --date 2026-04-01` で起動する。画面の上に、確認用の日付を使っていることが出る。次に `--date` なしで起動すると、本当の日付に戻る。

## 版を上げる

1. `./gradlew verify` と、GitHub の自動の確認が通っていることを見る。
2. 使っている人に、数十秒止まることを伝える。
3. `./bouquet upgrade` を動かす。

`upgrade` は次の順に進む。途中で失敗したら、前の版で起動し直し、0 でない番号で終わる。

1. 今のコードから、新しい版の入れ物を作る。版の名前は Git の番号の初めの 12 文字である。確定していない変更があれば、後ろに日時が付く。
2. 止める。
3. 表の変更があるときだけ、`backups/` に写しを取り、読めることを確かめる。写しを取れなければ、上げない。
4. 表を変え、新しい版で起動し、60 秒以内に使えるようになることを確かめる。

版は新しいものから 3 個、`upgrade` が取った写しは 5 個を残し、その前を消す。

## 前の版に戻す

`./bouquet status` で残っている版を見て、戻す。

```sh
./bouquet rollback <版>
```

表とデータはそのまま残る。1 つ前の版は、新しい表のままで動くように作ってある。

### 表まで戻す

新しい版が表の中身を壊したときだけ行う。**写しを取った後に入れたデータは失われる。** 先に、今の状態の写しを手で取っておく。

1. 仕組みだけを止める。保存場所は動かしたままにする。

   ```sh
   docker stop bouquet-pure-app-1
   ```

2. 写しを入れる。今の表をすべて消し、写しの内容で作り直す。

   ```sh
   docker exec -i bouquet-pure-db-1 pg_restore --username=bouquet_owner --dbname=postgres \
     --clean --create --exit-on-error < backups/bouquet-<日時>.dump
   ```

3. 写しを取ったときの版で起動する。新しい版で起動すると、表がもう一度変わる。

   ```sh
   ./bouquet rollback <版>
   ```

## 写しを手で取る

動かしたまま取れる。名前を `manual-` で始めると、`upgrade` は消さない。

```sh
mkdir -p backups
(umask 077; docker exec bouquet-pure-db-1 pg_dump --username=bouquet_owner --format=custom bouquet \
  > "backups/manual-$(date +%Y%m%d-%H%M%S).dump")
```

読めることを、次の命令で確かめる。表の名前が並べばよい。

```sh
docker exec -i bouquet-pure-db-1 pg_restore --list < backups/manual-<日時>.dump
```

PC の故障に備えるなら、できたファイルを別の場所にも置く。得意先の情報を含むため、置き場所に注意する。

## 失敗を調べる

失敗の画面に出る問い合わせ番号（10 文字）で、`logs/` を探す。

```sh
grep -h '<問い合わせ番号>' logs/bouquet.*.json
```

`event` が `request.failed` の行に、失敗した画面（`route`）と、失敗の種類、起きた場所（`error`）がある。入力された値とパスワードは、記録に残さない。記録は 30 日、全体で 1 GB まで残る。

## 週に 1 回、見る数

続く 7 日の記録から数える。「気づく数」を超えたら、目標を破る前に調べる。

| 見る数 | 気づく数 | 目標や上限 | 初めに見ること |
|---|---|---|---|
| 仕組みの失敗の割合 | 0.3% | 0.5% 未満 | `request.failed` の行の `error` |
| 2 秒を超えた操作の割合 | 5% | 5% 未満 | 遅い行の `route` |
| 締め出しの数 | 1 日 3 件 | なし | 本人に、覚え違いかを聞く |
| 1 秒を超えた問い合わせ | 1 日 10 件 | なし | `query.slow` の行 |
| 記録の大きさ | 800 MB | 1 GB | 同じ行が繰り返していないか |

```sh
week() { find logs -name 'bouquet.*.json' -mtime -7 -exec cat {} +; }
count() { week | grep -c "$1"; }

count '"event":"request.failed"'                                   # 失敗した操作
count '"event":"request.completed"'                                # 終わった操作
week | grep '"event":"request\.' | grep -cE '"durationMillis":([2-9][0-9]{3}|[0-9]{5,})'   # 2 秒以上の操作
week | grep '"event":"login.locked"' | cut -c10-19 | uniq -c       # 日ごとの締め出し
week | grep '"event":"query.slow"' | cut -c10-19 | uniq -c         # 日ごとの遅い問い合わせ
du -sh logs                                                        # 記録の大きさ
```

失敗の割合は、失敗した操作 ÷（失敗した操作 + 終わった操作）である。

## 速さを測る

```sh
./gradlew perfTest
```

ふだんの保存場所は使わず、測るための入れ物を作って捨てる。結果は `build/reports/performance/` に書かれる。目標を超えると失敗になる。

2026年12月19日に測った値（Intel Core i7-1068NG7、ほかの入れ物も動いている状態。単品 100 種、受注 1 年分のデータ）は次のとおりである。

| 操作 | 95% の値 | 目標 |
|---|---|---|
| ログイン（10 人が始まりをそろえて） | 0.69 秒 | 2 秒以内 |
| 一覧とフォームの表示（10 人が同時に） | 0.27 秒 | 2 秒以内 |
| 仕入先、単品、商品の保存（10 人が同時に） | 0.15 秒 | 2 秒以内 |
| 日別の表 90 日（10 人が同時に） | 0.17 秒 | 2 秒以内 |
| 在庫予定 100 種 90 日の計算 | 0.07 秒 | 1 秒以内 |

パスワードの確かめは、1 回が中央の値で 160 ミリ秒である（範囲は 100 から 300 ミリ秒）。

## すべて消してやり直す

**データはすべて失われ、戻せない。** 写しが要るなら、先に取る。

```sh
./bouquet stop
docker volume rm bouquet-pure-db-data
rm -r .env .bouquet
./bouquet setup
```
