# 様子を知るための作り方 - U6 在庫推移

U1 の、故障の記録、問い合わせ番号、呼び出しごとの記録、断った理由の記録（`EventLog`）の作りは、そのまま使います。ここでは U6 で足す点だけを決めます。

## 行の項目（NFR10.23〜NFR10.25、NFR6.18）

| 出来事 | 記録 |
| :--- | :--- |
| S-07 を開いた（成功） | 成功のための行は書かない（NFR10.23）。U1 の呼び出しごとの記録には残る |
| 断った（LOGIN、ROLE、NOT_FOUND） | U1 の断りの記録のとおり、理由の名前で見分けられる。故障の件数に入れない（NFR10.25） |
| 想定外のエラー（C3、C6、C5 の失敗、計算の失敗） | U1 の故障の記録のとおり、日時、操作の名前、起きた場所、問い合わせ番号を残す。個人情報と、受注の情報は残さない（NFR10.24） |

- `EventLog` に渡せる項目は、数、短い名前、日時だけ。文字の項目は、型の上で渡せない形のまま使う（NFR6.15）。
- 速さの測定は、手元の測定（`measureSpeed`）と Build and Test の負荷テストで行う。動かしている間の測定は、本番の環境を決めるときに決める。

## Sources

- `nfr-requirements/observability-requirements.md`、`nfr-requirements-questions.md`（Q2）
- `construction/u5-inventory/nfr-design/observability-design.md`
