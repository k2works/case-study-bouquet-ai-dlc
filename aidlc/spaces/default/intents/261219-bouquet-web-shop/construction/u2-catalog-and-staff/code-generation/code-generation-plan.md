# U2 のコードの計画

## Summary

- Builds: 仕入先・単品・商品の停止と削除、商品の写真、店の連絡先、担当者の登録・変更・停止・仮のパスワード、操作の記録を探して見る画面
- Touches: `src/` の catalog、accounts、operationlog、staffweb と画面、表の変更 1 つ（番号 2）、`compose.yaml`、`Dockerfile`、`bouquet`、`docker/test/`、`docs/operations.md`、`.gitignore` に 1 行、`contract-summary.md` に 3 つの追加
- Tests: 約 140 件を足す（小さなテスト約 45、本物の PostgreSQL とつないだテスト約 70、ブラウザを動かすテスト約 25）。失敗するテストを先に書く

もと: 同じ単位の `functional-design/`、`nfr-requirements/`、`nfr-design/`、`infrastructure-design/`、`contract-summary.md`（K1 から K5、K9、K11）、`unit-of-work-story-map.md`。

## 承認すると、この PC に入るもの

新しく取り込む部品はない。写真は Java に付いている画像の機能で扱う。テスト用の入れ物とブラウザも、Unit ① で入れたものを使う。

## 前の段階の指摘を、ここで解決する

| 指摘 | 決めたこと | 手順 |
|---|---|---|
| 取り決めに足した 3 つが `contract-summary.md` にない | K3 の `searchEntries` に `actorKind`、K9 の `issueTemporaryPassword` に `version` と断り 2 つ、K11 に `registerOperationKind` を書き足す。今ある名前と意味は変えない | 1 |
| `staffId` と `actorKind` を両方渡したときの意味、氏名を付ける人 | 両方に当てはまるものを返す。氏名は、画面の側が `getDisplayNames` でまとめて付ける | 1、13 |
| BR8.1 の「すでにその状態」の枝は、ほとんど起きない | 停止すると版が進むため、2 回目は「先に変わった」になる。版が同じで同じ状態のときは何も変えない、というテストを 1 件だけ書く | 9 |
| 担当者の版が、Unit ① の道筋でも進むこと | 仮のパスワード、本人の決め直しで進み、ログインの成功と失敗では進まないことをテストにする | 11 |
| PNG の付いた情報を、画像の読み手が先に読む | 画素に要る 5 種類のかたまりだけを渡す。圧縮した大きな説明を付けた PNG で確かめる | 7 |
| 写真の処理のメモリ | `app` だけを 1.5 GB にし、Java の中の割合を 40% に下げる。表を変える役目は 1 GB のままとする。この PC の Docker が使えるメモリは約 16 GB で、足りる。JPEG は、色を間引かない、少しずつ鮮明になる形の 5,000 万画素で確かめる | 24、25 |
| ログインしていない人の 6 MB | ファイルを含む要求は、ログインの値の Cookie がなければ、本体を読む前に断る | 16、17 |
| 受け取り中の場所の上限 | `compose.yaml` の `app` の `/tmp` を 64 MB に限る | 24 |
| `photos/` の大きさを見る人と場所 | 本人が、月に 1 回、手順書の命令で見る。5 GB を超えたら、手順書の調べ方に進む。自動の知らせは作らない | 26 |
| ① の版に戻したとき、停止した担当者が入れるか | 入れない。① の版も担当者の停止を見ている。見分けないのは、仕入先、単品、商品の停止だけである。手順書にはこちらを書く | 25、26 |
| BR12.2 の「変えない」と、U8 の個人情報を消す処理 | U2 では変える入口を作らない。U8 の入口は、K3 にすでにある取り決めで作る | 13 |

## 作り方の決まり

- Unit ① の決まり（パッケージ、`data-testid`、1 つの振る舞いごとに、失敗するテスト、通すコード、整える）を守る。
- Unit ① のテストは、通したままにする。業務の決まりが変わったために直すテストは、どれをなぜ直したかを `tdd-evidence.md` に書く。期待を緩めるためには直さない。
- 失敗を見た結果と、通った結果を、手順ごとに `tdd-evidence.md`（この計画と同じ場所）に残す。
- 写真のテストは、テストの中で作った画像だけを使う。本物の写真を Git に置かない。

## 手順

### 土台

- [x] Step 1: `contract-summary.md` の K3、K9、K11 に、上の 3 つの追加を書く。写真の形の型など、後の手順で使う骨組みを置く。（BR12.3、BR11.7、BR12.4）
- [x] Step 2: `u2` の印を付けたテストが 1 件動くことを確かめ、`unit-test-instructions.md` の命令を使えるようにする。（NFR13.4）

### 表と保存（データの形）

- [x] Step 3: Red。Unit ① の表とデータに番号 2 の変更を当てられること、2 回続けても変わらないこと、店の連絡先が 1 行だけであること、写真の情報がない写真を商品に付けられないこと、`bouquet_app` が仕入先、単品、商品を消せて操作の記録は変えも消しもできないことのテストを書く。（NFR9.8、NFR3.12、BR10.2、BR12.2）
- [x] Step 4: Green。`V2` の変更を書く。今ある列は変えない。
  - `product_photo`（photo_id、format、stored_at、detached_at）: US1.3、ProductPhoto、BR9.5
  - `shop_contact`（contact_key、phone_number、reception_hours、version、updated_by、updated_at）: US1.6、ShopContact。`contact_key` は、1 行だけにするための決まった値（BR10.2）
  - `staff_member` に updated_by、updated_at（どちらも空を許す）: US2.3、StaffMember、NFR8
  - `product` の photo が `product_photo` を指す決まりと、1 枚が 1 つの商品だけに付く決まり: US1.3、ProductPhoto
  - `operation_entry` に索引 3 つ（日時、担当者と日時、種類と日時）: US9.1、NFR1.8
  - `bouquet_app` に、新しい表の読み書きと、仕入先、単品、商品、写真の情報を消す権限: US1.4、BR8.7、BR9.5
- [x] Step 5: Refactor。名前と権限の書き方をそろえる。

### 読み書きと写真のファイル

- [x] Step 6: Red、Green、Refactor。基本情報の読み書き。仕入先、単品、商品の順に押さえること、停止中を含める一覧、注文できる商品、使っている商品の一覧、操作の記録を 3 つの条件で引くことを含める。Unit ① の単品の変更も、仕入先を先に押さえる順に直す。（BR8.5、BR8.10、BR8.11、BR12.3、BR12.4、NFR1.8、NFR7.5）
- [x] Step 7: Red、Green、Refactor。写真の確かめと縮小。形式は中身で決めること、5 MB と 5,000 万画素の境目、広げる前の断り、向き 8 通り、1,600 と 320、付いた情報が残らないこと、壊れたもの、同時に 1 枚だけ、10 秒の待ちを含める。（BR9.1、BR9.2、NFR1.7、NFR3.11、NFR4.5）
- [x] Step 8: Red、Green、Refactor。写真のファイルを置く、読む、片付ける。途中で切れたものが見えないこと、31 日の境目、情報を読めないときに何も消さないこと、1 枚の失敗で止まらないこと、書けなくても起動することを含める。（BR9.3、BR9.5、NFR9.4 から NFR9.7）

### 業務の処理

- [x] Step 9: Red と Green。仕入先、単品、商品の停止、解除、削除。断りの文、同時の操作（停止と登録、削除と登録、削除と使われた印）、同じコードの登録し直しを含める。（US1.4、BR8、NFR7.5）
- [x] Step 10: Red と Green。商品の保存に写真を通すこと、写真の説明、店の連絡先。商品が保存できなければ写真が付かないこと、同時の登録を含める。（US1.3、US1.6、BR9.3、BR9.4、BR9.6、BR10）
- [x] Step 11: Red と Green。担当者の一覧、登録、変更、停止、解除、仮のパスワード。管理者だけ、最後の管理者、お互いの停止を 50 回、同じ送信が 2 回、次の操作から効くことを含める。（US2.3、US2.4、BR11、NFR7.3、NFR7.4、NFR8.3）
- [x] Step 12: Red と Green。確認用のデータで、在庫の本数、出荷前の受注、入荷前の発注の数え方を確かめる。（AC1.4.2、BR8.4、K5）
- [x] Step 13: Red と Green。操作の記録を探す処理。日本時間の日の境目、条件の組み合わせ、50 件ずつ、U2 のすべての操作が記録され、電話番号、氏名、パスワードの値が残らないことを含める。（US9.1、BR12、NFR4.6、NFR15.3）
- [x] Step 14: Refactor。3 つの基本情報に共通の処理と、担当者の処理を整える。

### 入口

- [x] Step 15: Red。`/staff-members` の下のすべての入口を管理者でない人が使えないこと、写真の入口がログインを求め、外れた写真とない写真で同じ答えを返すことのテストを書く。（NFR3.7 から NFR3.9、BR11.1、BR9.6）
- [x] Step 16: Red。大きさの上限が写真を受け取る入口だけ 6 MB であること、Cookie のない大きな要求を読む前に断ること、上限を超えても決まった文が出ること、仮のパスワードの画面が覚えられないことのテストを書く。（NFR3.10、NFR4.7、BR11.8）
- [x] Step 17: Green と Refactor。関門、入口、写真の答え、操作の種類の名前の登録を作り、整える。
- [x] Step 18: Red と Green。動作の記録の 4 つの出来事と、`admin-only` の警告。写真の番号のほかに、秘密の値や個人の情報が出ないこと。（NFR10.7 から NFR10.9）

### 画面

- [x] Step 19: Red。S8 の停止、解除、削除、写真、店の連絡先のテストを、Chromium と WebKit で書く。（US1.3、US1.4、US1.6）
- [x] Step 20: Red。S10、S11 のテストを書く。仮のパスワードを伏せて示し、離れると見えないこと、次の操作から使えないことを含める。（US2.3、US2.4、US9.1）
- [x] Step 21: Red。小窓のキーボードの操作、JavaScript なしの確かめの画面、axe、幅 360 と 1,280、写真 50 枚の一覧で 2 MB 以下のテストを書く。（NFR1.9、NFR11.3 から NFR11.5、NFR12.3）
- [x] Step 22: Green。Thymeleaf の画面、CSS、短い JavaScript（小窓、写真を小さく見せる、伏せた値の表示）を作る。
- [x] Step 23: Refactor。画面の共通の部品を整える。作った画面を自分で開いて見て、直す。

### 動かす場所、測定、文書

- [x] Step 24: `photos/` の場所、`app` のメモリ 1.5 GB、Java の中の割合 40%、`/tmp` の 64 MB を、`compose.yaml`、`Dockerfile`、`bouquet` に入れる。`.gitignore` に `photos/` を 1 行足す。（NFR9.4、NFR14.5、NFR3.11）
- [x] Step 25: `docker/test/bouquet-test.sh` に、5,000 万画素の JPEG と PNG の保存とその間の動き、作り直しても写真が残ること、`photos/` の権限、Unit ① の版（コミット `507e37f`）から上げる、戻す、もう一度上げることを足す。GitHub の入れ物の段も、全部の履歴を読むようにする。（NFR14.4、NFR9.8、NFR3.11）
- [x] Step 26: `docs/operations.md` に、写真の置き場所と手での写し、`photos/` の大きさの見方、足した出来事の数え方、戻したときに変わることを書く。（NFR14）
- [x] Step 27: U2 の操作、写真の保存（3 人が同時）、操作の記録の条件を、規模のデータで測り、結果をファイルに残す。超えたら直し、目標は変えない。（NFR1.6 から NFR1.8、NFR2.4 から NFR2.6）
- [ ] Step 28: `./gradlew verify` と `docker/test/bouquet-test.sh` を通し、対応表、まとめ、作ったファイルの一覧を作る。（NFR13.4）

## 物語との対応

| 物語 | 手順 |
|---|---|
| US1.3（写真） | 3、4、7、8、10、15 から 17、19、22 |
| US1.4 | 3、4、6、9、12、19、21、22 |
| US1.6 | 3、4、10、19、22 |
| US2.3（AC2.3.1 から AC2.3.4） | 4、11、15、17、20、22 |
| US2.4（担当者の分） | 11、16、17、20、22 |
| US9.1（探して見る） | 4、6、13、20、22 |

## この計画でしないこと

- 得意先の画面、発注、注文、在庫の手入力。後の単位が作る。
- 毎日の控えに写真を入れること。U8 が作る。
- 今この PC で動いている ① の仕組みと、そのデータを変えること。②を使い始めるときは、本人が `./bouquet upgrade` を動かす。
- コミットと push は、作ったものの見直しと確認が終わってから、`pure-aidlc` だけに行う。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "tdd",
  "source": "team",
  "ordering": "振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: tdd\n- **Ordering**: 振る舞いごとに、失敗するテストを先に書き、それを通すコードを書いて、最後に整える。\n- **Methodology evidence**: 進め方の聞き取りで、本人が TDD を選んだ。\n- コードの行の 80% 以上をテストで通す。\n- push の前に、手元で全部のテストを通す。push の後に、GitHub でも同じ確認（CI）を動かす。失敗したら、次の作業より先に直す。\n- 直接 push するため、`org.md` の既定である「取り込む前に CI を通す」は、上の進め方に置き換える。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "tdd",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Data model / database behavior - Red: write the failing tests and record the failing command output.",
      "Data model / database behavior - Green: implement only enough behavior to pass.",
      "Data model / database behavior - Refactor: improve the implementation while tests stay green.",
      "Repository / data access - Red: write the failing tests and record the failing command output.",
      "Repository / data access - Green: implement only enough behavior to pass.",
      "Repository / data access - Refactor: improve the implementation while tests stay green.",
      "Business logic - Red: write the failing tests and record the failing command output.",
      "Business logic - Green: implement only enough behavior to pass.",
      "Business logic - Refactor: improve the implementation while tests stay green.",
      "API / endpoint - Red: write the failing tests and record the failing command output.",
      "API / endpoint - Green: implement only enough behavior to pass.",
      "API / endpoint - Refactor: improve the implementation while tests stay green.",
      "Frontend behavior - Red: write the failing tests and record the failing command output.",
      "Frontend behavior - Green: implement only enough behavior to pass.",
      "Frontend behavior - Refactor: improve the implementation while tests stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:f7adf48ce95a9dd8780bf8f73f058509a4d3ccc61c6f294adfad5bc35b29d295",
  "contract_sha256": "sha256:ca3a36b042f1f7e400b0ce467cb0af203a0cd34e28deb804d42849147247c0b0"
}
```
