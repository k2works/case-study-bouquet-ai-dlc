# U2 の見守りの設計

もと: `observability-requirements.md`（NFR10.7 から NFR10.9）、`security-design.md`、`functional-spec.md`（F14、F22）、`contract-summary.md`（K1）。U1 の見守りの設計（形、置き場所、片付け、操作の番号）をそのまま使う。

## 足す出来事

| 名前 | 重さ | 中身 | 満たす要件 |
|---|---|---|---|
| `photo.store-failed` | エラー | 写真の番号、原因の種類 | NFR10.7 |
| `photo.missing` | 警告 | 写真の番号。情報はあるのに中身がないとき | NFR10.7 |
| `photo.storage-unavailable` | 警告 | 起動のときに、置き場所へ書けなかった原因の種類 | NFR10.7 |
| `photo.cleanup-finished` | 情報。消せなかったものがあれば警告 | 消した枚数、消せなかった枚数、時間 | NFR10.8 |
| `request.completed`（断った理由 `admin-only`） | 警告 | 担当者 ID、入口の決まった名前 | NFR10.9 |

- 読めない写真や大きすぎる写真は、使う人の入力の誤りなので、`request.completed` の断った理由（`invalid-input`）だけを残す。
- 原因の種類は、Java の失敗の型の名前とする。ファイルの場所を含む文は残さない。
- 写真の片付けは人の操作ではないため、動かすたびに操作の番号を付ける。
- 担当者 ID を動作の記録に出すことは、U1 で本人が決めた（U1 の `security-design.md` の「記録に出さないもの」）。U1 の要件の古い文との食い違いは、この決定が優先する。

## 見る数

| 数 | 出し方 | 目安 |
|---|---|---|
| 写真の失敗 | `photo.store-failed` の数。1 日 | 3 件未満 |
| 消せなかった写真 | `photo.cleanup-finished` の枚数 | 0 枚 |
| 管理者でない人の試み | `admin-only` の数。1 日 | 3 件未満 |

U1 の手順書の数え方の例に、この 3 つを足す。
