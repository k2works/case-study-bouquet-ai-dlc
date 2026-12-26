# Build and Test の要約：mvp（U1〜U9）

統合先 `claude/windows-aidlc-run`（`c9b8f7e`）の上で、組み立てと試験を PC で動かしました。上流は、各 Unit の [code-generation-plan](../u9-order-cancel/code-generation/code-generation-plan.md)、[unit-test-instructions](../u9-order-cancel/code-generation/unit-test-instructions.md)、[code-summary](../u9-order-cancel/code-generation/code-summary.md)（ほか U1〜U8 の同名の文書）です。手順は [build-instructions.md](build-instructions.md)、結合の試験は [integration-test-instructions.md](integration-test-instructions.md)、結果は [test-results.md](test-results.md)、要件の対応は [cross-unit-traceability.md](cross-unit-traceability.md) にあります。

## 結論

**この段階は、まだ成功ではありません。Unverified が 13 件残っています。** 戻し 1 回目（2026-12-25）で、前回の Not Met（NFR2.9）は直りました。

1. **戻し 1 の修正と再実行**：写真 1 枚を確かめるときのメモリー（NFR2.9、上限 64 MB）が全体の速さの測り（`bouquet:perf`）で 64.8 MB になり、基準を超えていました。プログレッシブの JPEG の画素数の上限を 1,200 万から 1,000 万画素に下げたあとの再実行では、`npx gulp bouquet:verify`（1,443 + 246 件、失敗 0、カバレッジの基準を達成）と `npx gulp bouquet:perf`（24 件通過）がどちらも通り、上限の写真は 56.8 MB（3 回とも同じ値）でした。64 MB の基準は下げていません。**余裕は 7.2 MB で、計画の見込み（10 MB 以上）には届いていません。** この余裕で受け入れることは、コード生成の承認ゲートで依頼者が承認しました
2. **Unverified が 13 件**：画面の使いやすさ（NFR9）の人による確かめ 12 件と、PC での最小の流れの人による確かめ 1 件です。AI の道具では確かめられないため、承認ゲートで人の判断を求めます

## 準備の状態

| 項目 | 状態 |
| :--- | :--- |
| ビルドの準備（build-ready） | 済み。`npx gulp bouquet:verify` が成功（終了コード 0、`BUILD SUCCESS`） |
| 試験の準備（test-ready） | 済み。Chrome と Edge の両方で画面の試験が動く |
| 配置の準備（deployment-ready） | 対象外。最初の版は PC の中だけで動かし、クラウドには配置しない（project.md の Forbidden） |

## 試験の種類

| 種類 | 手順書 | 動かしたか |
| :--- | :--- | :--- |
| 単体 | 各 Unit の `unit-test-instructions.md`（Unit ごとに動かすコマンドは、全体の検査の中に含まれるので、全体の検査を 1 回動かした） | 動かした |
| 結合 | [integration-test-instructions.md](integration-test-instructions.md) | 動かした（`*IT`、Chrome と Edge の本物のブラウザーのエンジン） |
| 速さ | `bouquet:perf`（`pom.xml` の `perf` プロファイル） | 動かした（戻し 1 のあと、24 件すべて通過。最初の実行は 23 件通過、1 件失敗） |
| 性能・安全の専用の手順書 | 戦略が Standard のため作らない | 作らない |

試験の戦略は Standard です。ブラウザーの動きは、どれも本物のブラウザーのエンジン（Chrome 159 と Edge 159）で確かめました。jsdom などは使っていません。

## カバレッジ

| 対象 | 実際 | 基準 | 判定 |
| :--- | ---: | ---: | :--- |
| 全体の行（`apps/bouquet`、`*Test` で測る） | 96.37%（5,068 行が通り、191 行が通らない） | 80% 以上 | Met |
| `inventory.domain` | 100.0% | 90% 以上 | Met |
| `inventoryprojection.domain` | 100.0% | 90% 以上 | Met |
| `ordering.domain` | 98.9% | 90% 以上 | Met |
| `productcatalog.domain` | 96.5% | 90% 以上 | Met |
| `staffaccess.domain` | 100.0% | 90% 以上 | Met |

## 品質目標の確認表（Target Verification Matrix）

全 287 件のうち、Met 274 件、Not Met 0 件、Unverified 13 件です（戻し 1 の前は Met 273 件、Not Met 1 件でした。NFR2.9 が Not Met から Met に変わりました）。

- 品質目標は、U1〜U9 の `nfr-requirements/` の表にある NFR の細目 286 件を正としました。`nfr-design/` の PD・SC・RD・OD・SD は、NFR の細目を満たす方法で、別の数字の目標を足していないため、行を分けていません
- 各細目を確かめる試験は、Unit ごとの `traceability.json` を使いました。ない 7 件（NFR11.1〜11.4、11.23、11.25、11.26）は、試験の中身と設計（OD13〜OD15）から私が探して当てました。人が見直してください
- 「人が確認の表で見る」を含む細目は、自動の部分が通っても、人の確かめが記録にないので Unverified です
- CI の義務（マージ前に CI でテストを動かす）は、CI Pipeline が後にあるため、この段階では CI Pipeline の担当で、`N/A` です

| 目標 ID | 出どころ | 求める値（要約） | 実際 | 証拠 | 担当する段階 | 判定 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| NFR1.1 | u1-walking-skeleton/performance-requirements | U1 のどの画面も、開く操作から、主な内容がすべて見えて操作できるまでを 2 秒以内にする。対象は C1 から C4、S1 から S6 | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.2 | u1-walking-skeleton/performance-requirements | 注文の確定、在庫の保存、ログインも、押してから結果が見えるまで 2 秒以内にする | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.3 | u1-walking-skeleton/performance-requirements | 在庫推移は、開くたびに計算しても NFR1.1 を満たす。ADR-005 の見直しの条件になる | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.4 | u2-inventory/performance-requirements | S4 を、在庫と入荷予定の両方が入った花材で開いたとき、主な内容がすべて見えて操作できるまでを 2 秒以内にする | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.5 | u2-inventory/performance-requirements | 入荷予定の保存と「入荷した」は、押してから結果が見えるまで 2 秒以内にする | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.6 | u6-projection/performance-requirements | S3 を 7 日間と 30 日間で開いたとき、一覧がすべて見えて操作できるまでを、どちらも 2 秒以内にする | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.7 | u6-projection/performance-requirements | 期間の切り替え、絞り込み、花材の内訳の表示は、選んでから結果が見えるまで 2 秒以内にする | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.8 | u6-projection/performance-requirements | 在庫の入力日が 1 年前でも、30 日間の表示を 2 秒以内に開ける | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.9 | u3-catalog/performance-requirements | S5 と S6 を開いてから、一覧がすべて見えて操作できるまでを、2 秒以内にする。花材と花束の保存（登録と変更）も、押してから結果が見える | 基準どおり | `CatalogSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.10 | u3-catalog/performance-requirements | 「消す」を押してから確認の窓か消せない理由が見えるまでと、「はい、消す」を押してから結果が見えるまでを、どちらも 2 秒以内にする | 基準どおり | `CatalogSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.11 | u3-catalog/performance-requirements | 写真を選んでから、確かめの結果（小さな写真か理由）が見えるまでを、ふつうの写真で 2 秒以内にする。上限の画素数の写真は 5 秒以内にする | 基準どおり | `CatalogSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.12 | u3-catalog/performance-requirements | 写真のある花束が 50 種類あっても、C1 商品一覧の主な内容（花束名、価格、注文の操作）を 2 秒以内に示す。写真の読み込みは含めない。写 | 基準どおり | `CatalogSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.13 | u4-web-order/performance-requirements | C1（花束が 0 件のときと、読み込めなかったときを含む）と C2（決まりの属性を書き出した状態）を、開く操作から、主な内容がすべて見えて操 | 基準どおり | `OrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.14 | u4-web-order/performance-requirements | 確定（「この内容で注文する」）を押してから結果が見えるまでを、6 つの結果のどれも 2 秒以内にする。結果は placed、quoteCha | 基準どおり | `OrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.15 | u4-web-order/performance-requirements | 「入力に戻って直す」と「届け日を選び直す」を押してから、C2 か「入力の画面を開けませんでした」の C3 が見えるまでを 2 秒以内にする | 基準どおり | `OrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.16 | u4-web-order/performance-requirements | 画面での確かめは、「内容を確認する」を押すか、誤りを示した欄を離れてから、誤りの一覧か欄の下の文が見える（または消える）までを 0.2 秒以 | 基準どおり | `OrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.17 | u5-order-desk/performance-requirements | S2 を開く操作から、主な内容（範囲の切り替え、選択欄、件数の文、一覧の表、ページの移動、開いていれば内容）がすべて見えて操作できるまでを  | 基準どおり | `OrderDeskSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.18 | u5-order-desk/performance-requirements | 一部を入れ替える操作は、選んでから、入れ替えた部分と、答えに合わせた選択欄と件数の文が見えるまでを 2 秒以内にする。操作は、範囲の切り替え | 基準どおり | `OrderDeskSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.19 | u5-order-desk/performance-requirements | JavaScript を止めたときの「表示する」と、ふつうのリンク（受注番号、ページの移動）でも、押してから S2 全体が見えて操作できるま | 基準どおり | `OrderDeskSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.20 | u5-order-desk/performance-requirements | 一覧を読めない（500）、内容を読めない（500）、受注が見つからない（404）ときも、開く操作か受注番号を押してから、文と番号が見えるまで | 基準どおり | `OrderDeskSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.21 | u7-staff-access/performance-requirements | ログインを送ってから、結果（S2、「ログイン名かパスワードが違います」、「続けて誤ったため、しばらくログインできません」）が見えるまでを 2 | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.22 | u7-staff-access/performance-requirements | 名前ごとの区切り（BR33.1）の中の時間を、1 回あたり 100 ミリ秒以内にする。区切りの中では、失敗の数の読み書きと、成功のときのログ | 基準どおり | `StaffLoginTransactionTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR1.23 | u7-staff-access/performance-requirements | 知らせの窓は、終わる時刻の 2 分前から 1 秒以内に開く。「続けて使う」を押してから、窓が閉じ、元の要素に操作の場所が戻るまでを 2 秒以 | 基準どおり | `SessionTimeoutSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.24 | u7-staff-access/performance-requirements | 終わる時刻に着いてから、延ばさない確かめを送り、S1 の 30 分の文が見えるまでを 2 秒以内にする。保存していない入力があるとき、ほかの | 基準どおり | `SessionTimeoutSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.25 | u8-phone-order/performance-requirements | S7 の入力の画面（花束が 0 件のとき、花束を読み込めなかったときを含む）を、S2 の「電話の注文を入力する」を押してから、主な内容がすべ | 基準どおり | `PhoneOrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.26 | u8-phone-order/performance-requirements | 「この内容で受け付ける」を押してから結果が見えるまでを、どの結果も 2 秒以内にする。placed は、S2 に移り、受け付けた受注の内容と | 基準どおり | `PhoneOrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.27 | u8-phone-order/performance-requirements | 「入力に戻って直す」と「届け日を選び直す」を押してから、入力の画面か「入力の画面を開けませんでした」が見えるまでを 2 秒以内にする | 基準どおり | `PhoneOrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.28 | u8-phone-order/performance-requirements | 受け付けたあとに S2 が一覧を読めないとき、内容だけを読めないときも、「この内容で受け付ける」を押してから「電話の注文 A-0014 は受 | 基準どおり | `PhoneOrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.29 | u8-phone-order/performance-requirements | S7 の画面での確かめは、「内容を確認する」を押すか、誤りを示した欄を離れてから、誤りの一覧か欄の下の文が見える（または消える）までを 0. | 基準どおり | `PhoneOrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.30 | u9-order-cancel/performance-requirements | 「この受注を取り消す」を押してから、結果が見えて、操作の場所が移るまでを 2 秒以内にする。結果は、確認の窓（「取り消さずに戻る」に移る）、 | 基準どおり | `OrderCancelSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.31 | u9-order-cancel/performance-requirements | 「はい、取り消す」を押してから、S2 に移り、取り消しの知らせと受注の内容が見えて、操作の場所が知らせに移るまでを 2 秒以内にする。結果は | 基準どおり | `OrderCancelSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.32 | u9-order-cancel/performance-requirements | 故障のときも、押してから文と問い合わせの番号が見えて、操作の場所が文に移るまでを 2 秒以内にする。場合は、確かめの POST で一覧を読め | 基準どおり | `OrderCancelSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR1.33 | u9-order-cancel/performance-requirements | S7 から送り直して取り消した受注が返ったときも、「この内容で受け付ける」を押してから、S2 に「受注 A-0012 は取り消されています。 | 基準どおり | `PhoneOrderSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.1 | u1-walking-skeleton/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、NFR1.1 と NFR1.2 を満たす | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.2 | u1-walking-skeleton/scalability-requirements | 同時に確定した別々の注文が、すべて受注になり、番号が重ならない | 基準どおり | `OrderPlacementTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.3 | u1-walking-skeleton/scalability-requirements | 花材 100 種類、受注 1,000 件を保存できる | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.4 | u2-inventory/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使い、スタッフが入荷予定の保存と「入荷した」も繰り返しても、NFR1.4 と NFR1.5 を満たす | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.5 | u2-inventory/scalability-requirements | 1 つの花材に、在庫 20 行と入荷予定 30 行があっても、開いて保存できる | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.6 | u6-projection/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使い、スタッフが 30 日間の在庫推移を繰り返し開いても、ほかの操作を含めて 2 秒以内を保つ | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.7 | u6-projection/scalability-requirements | 在庫推移を開いている間に、注文の確定、在庫と入荷予定の保存、「入荷した」が届いても、表示が原因で失敗しない | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.8 | u3-catalog/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、NFR1.9 から NFR1.12 を満たす。スタッフ 3 人は、写真を選ぶ、花束を保存す | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.9 | u3-catalog/scalability-requirements | 写真を読み解くときに使うメモリーは、1 回の確かめで 64 MB 以下にする。対象は、読み解いている間の一番多いときの増え方で、Java の | 56.8 MB（基準 64 MB 以下。余裕 7.2 MB） | `PhotoMemoryPerf`：戻し 1 のあとの `bouquet:perf` で、上限の写真（プログレッシブの JPEG 1,000 万画素）は 56.8 MB（単独で 3 回動かしても 56.8 MB）。戻し 1 の前は、上限が 1,200 万画素で 64.8 MB（Not Met）だった | — | Met |
| NFR2.10 | u3-catalog/scalability-requirements | 預かる写真は、ログイン中の状態ごとに 1 枚までとする。だれかが次に写真を預けたあとは、アプリの中の預かりは、合わせて 5,000,001  | 基準どおり | `PendingPhotosTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.11 | u3-catalog/scalability-requirements | 写真のある花束が 50 種類あっても、データのファイルは 300 MB 以下にする。写真を何度取り替えても、同じ量のデータなら 300 MB | 基準どおり | `DatabaseCompactionTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.12 | u4-web-order/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、NFR1.13 から NFR1.15 を満たす。得意先 5 人は、入力の誤り、確認、戻る操 | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.13 | u4-web-order/scalability-requirements | 上限いっぱいの文字の欄を持つ受注が 1,000 件あっても、受注を示すスタッフの画面（U1 の S2 と S3）と C4 は、U1 の NF | 基準どおり | `ScreenSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.14 | u4-web-order/scalability-requirements | 上限いっぱいの文字の欄を持つ受注が 1,000 件あっても、データのファイルは 350 MB 以下にする。写真だけの上限（U3 の NFR2 | 基準どおり | `DataFileSizePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.15 | u5-order-desk/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、S2 の操作の答えが 2 秒以内に届く。スタッフ 3 人は、U4 の NFR2.12 の操 | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.16 | u5-order-desk/scalability-requirements | 受注が何件あっても、S2 の 1 回の一覧で保存先から読む受注の行を 50 行までにする。50 行の上限は、保存先への問い合わせの中で付ける | 基準どおり | `OrderListQueriesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.17 | u5-order-desk/scalability-requirements | 選べる日の並びは、範囲の中の受注がある日だけにし、受注の件数が増えても日の数を超えない | 基準どおり | `OrderListQueriesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.18 | u5-order-desk/scalability-requirements | 過去の受注が 5,000 件あっても、S2 の過去の 1 ページ目と最後のページを、開く操作から 2 秒以内に示す。全件を読んでから 50  | 基準どおり | `PastOrdersSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.19 | u7-staff-access/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、NFR1 を満たす。スタッフ 3 人は、U5 の NFR2.15 の操作に、ログイン、ログ | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.20 | u7-staff-access/scalability-requirements | アプリの中に持つ失敗の数は、10,000 の名前までにする。鍵は、前後の空白を除いた名前から作った SHA-256 の値とし、名前そのものを | 基準どおり | `LoginFailuresTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.21 | u7-staff-access/scalability-requirements | ログイン中の状態の行は、24 時間のうちにログインした回数までにする。ログインのたびに、24 時間操作がない行を消す。起動のときに全員の行を | 基準どおり | `StaffRepositoriesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR2.22 | u8-phone-order/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、NFR1 を満たす。スタッフ 3 人は、U7 の NFR2.19 の操作に、S7 を開く、 | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.23 | u8-phone-order/scalability-requirements | 電話の受注が混ざっても、受注一覧と在庫推移の速さは変わらない。受注の上限は、WEB と電話を合わせて 1,000 件のまま（U1 の NFR | 基準どおり | `OrderDeskSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.24 | u9-order-cancel/scalability-requirements | 得意先 5 人とスタッフ 3 人が同時に使っても、NFR1 を満たす。スタッフ 3 人は、U8 の NFR2.22 の操作に、「この受注を取 | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR2.25 | u9-order-cancel/scalability-requirements | 取り消した受注が混ざっても、受注一覧と在庫推移の速さは変わらない。受注の上限は、受け付けた受注と取り消した受注を合わせて 1,000 件のま | 基準どおり | `PerfSeed.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.1 | u1-walking-skeleton/reliability-requirements | 注文の確定は、すべて成功するか、何も変わらないかのどちらかになる | 基準どおり | `OrderPlacementTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.2 | u1-walking-skeleton/reliability-requirements | 在庫の保存は、すべて入れ替わるか、前のまま変わらないかのどちらかになる | 基準どおり | `UnitOfSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.3 | u1-walking-skeleton/reliability-requirements | 成功したと示した内容は、アプリを正しく止めたときも、急に止めたときも残る | 基準どおり | `SavedDataSurvivesIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.4 | u1-walking-skeleton/reliability-requirements | 同じ `submissionKey` の確定がほぼ同時に 2 回届いても、受注は 1 件になる | 基準どおり | `OrderPlacementTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.5 | u2-inventory/reliability-requirements | 「入荷した」は、在庫に足すことと予定を消すことの両方が起きるか、どちらも起きないかになる | 基準どおり | `ReceiveArrivalSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.6 | u2-inventory/reliability-requirements | 入荷予定の保存は、すべて置き換わるか、前のまま変わらないかになる | 基準どおり | `ArrivalPlanRepositoryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.7 | u2-inventory/reliability-requirements | 同じ予定の「入荷した」がほぼ同時に 2 回届いても、在庫に足すのは 1 回だけになる | 基準どおり | `ReceiveArrivalSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.8 | u2-inventory/reliability-requirements | 成功したと示した入荷予定の保存と「入荷した」は、アプリを急に止めても残る | 基準どおり | `SavedDataSurvivesIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.9 | u6-projection/reliability-requirements | 要件の「計算の手順」の例 1 から例 3 と、機能の設計の例 4、例 5、廃棄の境目の 3 つが、表の数字とすべて一致する | 基準どおり | `MaterialForecastTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.10 | u6-projection/reliability-requirements | 在庫推移を計算している間に「入荷した」が反映されても、結果は、反映の前か後のどちらかと一致する。届いた本数が、消えたり二重に入ったりしない | 基準どおり | `ProjectionReadingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.11 | u6-projection/reliability-requirements | どのような在庫、入荷、受注でも、本数の出入りが合う | 基準どおり | `ForecastBalanceTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.12 | u3-catalog/reliability-requirements | 花束の保存は、名前、価格、構成、写真、説明、版の番号が、すべて保存されるか、何も変わらないかのどちらかになる。花材の削除は、0 本の在庫と入 | 基準どおり | `CatalogSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.13 | u3-catalog/reliability-requirements | 同じ花材か花束を指す操作が重なっても、決めた順番で 1 つずつ行い、行き詰まり（互いに待ち続けること）にならない。花束の構成から花材を外す保 | 基準どおり | `CatalogLockingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.14 | u3-catalog/reliability-requirements | 削除が先に終わったとき、後の操作は決まった答え（notFound、unknownMaterial、materialNotFound、notO | 基準どおり | `CatalogSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.15 | u3-catalog/reliability-requirements | 預かった写真は、アプリを起動し直すと消える。登録済みの写真は消えない | 基準どおり | `StartupIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.16 | u4-web-order/reliability-requirements | 確定を断ったとき（quoteChanged、notOrderable、deliveryDateOutOfRange、invalidInput | 基準どおり | `OrderingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.17 | u4-web-order/reliability-requirements | 得意先の確定と、スタッフの花束の変更が重なっても、決めた順番（受注番号の行、花束、花材）で 1 つずつ行い、行き詰まりにならない。どの確定も | 基準どおり | `PlacementWithBouquetChangeTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.18 | u4-web-order/reliability-requirements | 「入力に戻って直す」を何度繰り返しても、submissionKey は同じ値のままで、確定してできる受注は 1 件だけになる。受注ができたあ | 基準どおり | `OrderRoundTripTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.19 | u5-order-desk/reliability-requirements | 一覧の並び、範囲、絞り込み、件数、ページ、選べる日は、決まりのとおりになる。ページを順にたどると、範囲と絞り込みに当てはまる受注を、重なりも | 基準どおり | `OrderListQueriesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.20 | u5-order-desk/reliability-requirements | 内容の価格、花束名、本数は注文時の値、花材の名前は今の名前になる。花束の構成と価格、花材の名前を直したあとも、それぞれこのとおりになる | 基準どおり | `OrderingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.21 | u7-staff-access/reliability-requirements | パスワードの再設定と、利用の停止は、スタッフの書き換えと、その人のログイン中の状態の削除を、1 つのひとまとまりで行う。途中で失敗したら、ど | 基準どおり | `StaffChangeTransactionTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.22 | u7-staff-access/reliability-requirements | 成功したと示した登録、再設定、停止は、アプリを起動し直しても残る。ログインの失敗の数とログイン中の状態は、起動し直すと消える（機能の設計の  | 基準どおり | `StaffCommandsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.23 | u7-staff-access/reliability-requirements | ログインの成功のとき、失敗の数を捨てることと、ログイン中の状態を作ることを、名前ごとの区切りの中で行う。ログイン中の状態の保存に失敗したら、 | 基準どおり | `StaffLoginTransactionTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.24 | u7-staff-access/reliability-requirements | 入り口を通ったすべての答え（一部の入れ替え、画面の入れ替え、写真の受け取り、「続けて使う」）で、画面の時計が数え直し、受け取る側でも 30  | 基準どおり | `SessionTimeoutScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.25 | u8-phone-order/reliability-requirements | 電話の受注の確定は、WEB と同じく、受注、受注番号、必要な花材を、すべて保存するか、何も変えないかのどちらかにする。成功したと示した受注は | 基準どおり | `SavedDataSurvivesIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.26 | u8-phone-order/reliability-requirements | 同じ電話の注文を何度送っても、受注は 1 件だけにする。ブラウザーの「戻る」で確認の画面に戻って押し直したとき、結果が分からないときに押し直 | 基準どおり | `PhoneOrderSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.27 | u8-phone-order/reliability-requirements | 受け付けたあとに S2 が一覧か内容を読めなくても、受注番号と「入力し直さないでください」を示す。一覧も内容も読めたときは、「受け付けました | 基準どおり | `PhoneOrderScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.28 | u8-phone-order/reliability-requirements | 知らせを示したあとは、アドレスから `phoneOrder` と `differs` を除き、読み直しても知らせが出ない。`order` は | 基準どおり | `PhoneOrderHistoryIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.29 | u9-order-cancel/reliability-requirements | 取り消しは、状態と取り消した日時を、両方変えるか、どちらも変えないかのどちらかにする。取り消したと示した受注は、アプリを起動し直しても取り消 | 基準どおり | `OrderCancelSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.30 | u9-order-cancel/reliability-requirements | 同じ受注を何度取り消しても、取り消しは 1 回だけにする。2 つの処理から同時に取り消したとき、「はい、取り消す」を 2 回押したとき、ブラ | 基準どおり | `OrderCancelScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.31 | u9-order-cancel/reliability-requirements | 取り消したあとも、受注一覧、件数、選べる日、消せるかの確かめは、取り消した受注を数える。出庫予定だけが、取り消した受注の花材を除く | 基準どおり | `OrderCancelSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.32 | u9-order-cancel/reliability-requirements | S7 から同じ送り直しの印で送り直して、取り消した受注が返ったときは、受注を増やさず、S2 に BR45.8 の文を示す | 基準どおり | `PhoneOrderCancelledHistoryIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR3.33 | u9-order-cancel/reliability-requirements | 取り消したあとに移った S2 が一覧か内容を読めなくても、取り消しの結果を BR45.5 の文で示す。知らせを示したあとは、アドレスから ` | 基準どおり | `OrderCancelNoticeTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.1 | u1-walking-skeleton/security-requirements | 2 人が同じ花材の在庫を同時に保存したとき、成功するのは 1 人だけで、もう 1 人には先に変更があったことを示す | 基準どおり | `UnitOfSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.2 | u2-inventory/security-requirements | 2 人が同じ花材の入荷予定を同時に保存したとき、成功するのは 1 人だけで、もう 1 人には先に変更があったことを示す | 基準どおり | `ArrivalPlanRepositoryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.3 | u2-inventory/security-requirements | 「入荷した」と、同じ花材の在庫か入荷予定の保存が同時に届いたとき、成功するのは 1 つだけになる。届いた本数が、消えたり二重に入ったりしない | 基準どおり | `ReceiveArrivalSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.4 | u2-inventory/security-requirements | 在庫の保存と入荷予定の保存は、同じ花材で同時に行っても、両方が成功する | 基準どおり | `ReceiveArrivalSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.5 | u2-inventory/security-requirements | 先に変更があったことを示したあと、「自分の入力で保存し直す」で、もうない予定がよみがえらない | 基準どおり | `ArrivalPlanScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.6 | u3-catalog/security-requirements | 2 人が同時に同じ名前の花材を登録するか、直して同じ名前にしても、保存されるのは 1 件だけで、もう 1 件は「もう登録されています」になる | 基準どおり | `CatalogSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR4.7 | u3-catalog/security-requirements | 同じ版の番号から、花材か花束を 2 人が同時に保存しても、通るのは 1 件だけで、もう 1 件は先の変更として示される | 基準どおり | `CatalogLockingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR5.1 | u1-walking-skeleton/security-requirements | パスワードは、PBKDF2（HMAC-SHA256、600,000 回以上、人ごとに違う値を混ぜる）で変換した形だけを保存する。前の部分だけ | 基準どおり | `StaffSecretsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR5.2 | u1-walking-skeleton/security-requirements | パスワード、鍵、ログイン中の印を、コード、git、動作の記録、アドレス、コマンドの引数に出さない | 基準どおり | `RepositorySecretsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR5.3 | u1-walking-skeleton/security-requirements | ログイン中の印は、128 ビット以上の推測できない値とし、ログインのたびに新しく作る。ブラウザーのスクリプトから読めず、別のサイトからの操作 | 基準どおり | `StaffSecretsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR5.4 | u1-walking-skeleton/security-requirements | 登録のないログイン名でも、パスワードの照らし合わせと同じ計算をする | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR5.5 | u7-staff-access/security-requirements | パスワードの再設定は、新しいパスワードを NFR5.1 と同じ形（PBKDF2、600,000 回、人ごとに違う値）だけで保存し、前の変換し | 基準どおり | `StaffAccessTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR5.6 | u7-staff-access/security-requirements | 管理用のコマンド（`register-staff`、`reset-password`、`disable-staff`）は、パスワードを打った | 基準どおり | `StaffCommandsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR5.7 | u7-staff-access/security-requirements | 断る答えの時間で、名前の有無と利用を止めたことを見分けられない。`rejected` の組（登録のない名前、パスワードだけが違う名前、利用を | 基準どおり | `ConcurrentUsePerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR5.8 | u7-staff-access/security-requirements | ブラウザーの保存場所に書くのは、終わる時刻と、「終わった」の値（理由、時刻、乱数）だけにする。ログイン中の印、ログイン名、表示する名前、個人 | 基準どおり | `SessionTimeoutScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR6.1 | u1-walking-skeleton/security-requirements | アプリは 127.0.0.1 だけで受け付ける | 基準どおり | `StartupIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR6.2 | u1-walking-skeleton/security-requirements | H2 は、アプリの中からだけ開く。接続の口も、H2 の管理画面も開かない | 基準どおり | `StartupIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.1 | u1-walking-skeleton/security-requirements | 画面の検査を通さずに送られた値も、受け取る側で同じ決まりで断る | 基準どおり | `CatalogScreensTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.2 | u1-walking-skeleton/security-requirements | 入力された文字は、どの画面でも文字として示す | 基準どおり | `OrderListScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.3 | u1-walking-skeleton/security-requirements | SQL には、値を文字でつなげず、必ず別に渡す | 基準どおり | `CatalogRepositoriesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.4 | u1-walking-skeleton/security-requirements | 変更する操作は、別のサイトから送られたものを断る | 基準どおり | `EntryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.5 | u1-walking-skeleton/security-requirements | S1 を除くスタッフ用の画面と操作は、すべて入り口の確かめを通る。新しく足したものは、何もしなくても断られる側になる | 基準どおり | `EntryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.6 | u2-inventory/security-requirements | 入荷予定の保存と「入荷した」は、ログインなしと、確かめの値（CSRF トークン）なしでは断られ、何も変わらない | 基準どおり | `ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.7 | u2-inventory/security-requirements | 画面を通さずに送られた値も、同じ決まりで断る。ほかの花材の予定の番号、ない番号、過ぎた行の書き換え、今日より後の入荷日、足りない項目を含める | 基準どおり | `ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.8 | u2-inventory/security-requirements | 尋ねるべき「もう数えたか」を省いて送っても、在庫に足さない。知らない答えの値も断る | 基準どおり | `ReceiveArrivalTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.9 | u2-inventory/security-requirements | 花材の名前は、入荷の窓、知らせ、確認の窓でも、文字として示す | 基準どおり | `ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.10 | u6-projection/security-requirements | 在庫推移は、期間、絞り込み、花材のどの選び方のアドレスでも、ログインなしでは見られない | 基準どおり | `ProjectionScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.11 | u6-projection/security-requirements | アドレスに正しくない値を入れても、誤りの画面にせず、決まった表示にする | 基準どおり | `ProjectionScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.12 | u6-projection/security-requirements | アドレスの値と花材の名前は、一覧、内訳、知らせのどこでも、文字として示す。アドレスの値は、画面にそのまま写さない | 基準どおり | `ProjectionScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.13 | u3-catalog/security-requirements | 写真は、受け取る側で、形式、大きさ、画素数、読めることを確かめる。画面の確かめを通さずに送っても、同じ結果になる | 基準どおり | `PhotoCheckTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.14 | u3-catalog/security-requirements | 写真を預けるアドレスだけ、1 回に 5,102,400 バイトまで受け付ける。ほかのアドレスは 100 KB のまま。長さが示されていない送 | 基準どおり | `PhotoAddressesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.15 | u3-catalog/security-requirements | 写真のアドレスは、決められた人にだけ返す。預かった写真は、預けたログイン中の状態にだけ返す。登録済みの写真は、ログイン中のスタッフにだけ返す | 基準どおり | `PhotoAddressesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.16 | u3-catalog/security-requirements | 写真を預ける操作と、花材と花束の保存と削除は、操作の確かめの値（CSRF）が合わなければ断る。写真を預けるときは、値を頭（ヘッダー）で受け取 | 基準どおり | `PhotoAddressesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.17 | u3-catalog/security-requirements | 花材名、花束名、写真の説明、ファイルの名前は、どの画面でも文字として示す。写真は、宣言した種類のとおりにしか扱わせない | 基準どおり | `CatalogScreensTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.18 | u3-catalog/security-requirements | 花材と花束の保存、削除、写真の確かめは、受け取る側で入力を確かめる。数と長さの形に合わない値は、故障にせず、欄の誤りにする | 基準どおり | `CatalogSavingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.19 | u4-web-order/security-requirements | 入力の値の決まり（BR23.1 から BR23.6）は、checkOrder と placeOrder の両方で、受け取る側が確かめる。画面 | 基準どおり | `OrderInputExamplesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.20 | u4-web-order/security-requirements | 画面の確かめ（全画面用の動きのファイル）と、受け取る側の確かめ（Ordering と StorefrontUI）は、入力の例の表の行で、同じ | 基準どおり | `order-input-examples.json`：`bouquet:verify` 通過 | — | Met |
| NFR7.21 | u4-web-order/security-requirements | C3 の見えない欄を書き換えて確定しても、決まりに合わない受注はできない。価格、構成、花束、届け日、入力の値は、受け取る側が今の内容で確かめ | 基準どおり | `PlacementAnswersTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.22 | u4-web-order/security-requirements | 戻る操作（POST `/order/edit`）は、何も保存しない。書き換えた見えない欄の値を送っても、C2 の欄に文字として入れるだけで、 | 基準どおり | `OrderEditTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.23 | u4-web-order/security-requirements | 確定と戻る操作は、操作の確かめの値（CSRF）が合わなければ断る | 基準どおり | `OrderEditTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.24 | u4-web-order/security-requirements | 入力された文字と、誤りの文は、どの画面でも文字として示す。誤りの文と `data-message-*` 属性には、入力された値を入れない。属 | 基準どおり | `EntryRulesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.25 | u4-web-order/security-requirements | 1 回に送れる量は、`/order/edit` も U1 と同じ 100 KB までとする。長すぎる値は、欄の誤りにし、故障にしない。名前、 | 基準どおり | `OrderEditTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.26 | u5-order-desk/security-requirements | S2 のアドレスの値（scope、deliveryDate、shippingDate、page、order）は、受け取る側で確かめる。読めな | 基準どおり | `OrderDeskAddressTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.27 | u5-order-desk/security-requirements | 受注 1 件の内容に示す入力（名前、住所、メッセージ、メールアドレス）と、花束名と花材の名前は、文字として示し、命令として動かさない | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.28 | u5-order-desk/security-requirements | S2 は GET だけを受け付け、何も保存しない。一覧と内容を開いても、受注、花束、花材、在庫は変わらない | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.29 | u7-staff-access/security-requirements | 同じ名前で同時に何回送っても、15 分の間に結果（`loggedIn` か `rejected`）を出す試みは 5 回までにする。止める条件 | 基準どおり | `StaffAccessTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.30 | u7-staff-access/security-requirements | 15 分と 30 分の境目を、受け取る側の時計の値（秒まで）で、終わりを含まずに比べる。止めている間の試みは数えず、延ばさない。成功するか最 | 基準どおり | `LoginFailureTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.31 | u7-staff-access/security-requirements | 断る文は 2 つだけで、登録のない名前、利用を止めた人、パスワードの誤りで、同じ文、同じ HTTP の状態、同じ画面にする。残りの時間を示さ | 基準どおり | `SessionExpiryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.32 | u7-staff-access/security-requirements | 延ばさない確かめのアドレスは、入り口の確かめの外に置く例外として、アプリが受け付けるアドレスの一覧に明記する。GET だけを受け付け、答えに | 基準どおり | `EntryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.33 | u7-staff-access/security-requirements | ログアウトは、`fetch` で送るときも、操作の確かめの値（CSRF）を必ず確かめる。ログイン中の印のクッキーを消す答えは、印が届いた要求 | 基準どおり | `SessionGateTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.34 | u7-staff-access/security-requirements | 管理用のコマンドの同じ名前の登録、再設定、停止は、受け取る側の同じ決まりで断る。同時に同じ名前で 2 つ登録しても、1 人だけが登録される | 基準どおり | `StaffChangeTransactionTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.35 | u8-phone-order/security-requirements | S7 の入力を、受け取る側でも C2 と同じ決まりで確かめる。S7 の欄の `data-rule-*` と `data-message-*` | 基準どおり | `PhoneOrderRulesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.36 | u8-phone-order/security-requirements | StaffUI は、確認、入力に戻る操作、受け付けの前に、submissionKey が 16 進の小文字 32 桁かを確かめ、違えば Or | 基準どおり | `PhoneOrderKeyTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.37 | u8-phone-order/security-requirements | S2 は、`order`、`phoneOrder`、`differs` の値が決まった形のときだけ読み、ほかは無いものとする。書き換えたアド | 基準どおり | `PhoneOrderNoticeTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.38 | u8-phone-order/security-requirements | 受注の channel は、S7 から受け付けた受注では受け取る側が `phone` と決め、送られた本文の値を使わない。C2 と C3 か | 基準どおり | `PhoneOrderPlacementTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.39 | u8-phone-order/security-requirements | S7 の開く、確認、戻る、受け付けは、ログインしたスタッフだけが使える。POST は操作の確かめの値（CSRF）を確かめる | 基準どおり | `PackagedJarIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.40 | u9-order-cancel/security-requirements | 2 つの POST の受注番号は、決まった形（「A-」と 4 桁以上の数字）のときだけ保存先に渡し、違えば保存先を読まずに notFound | 基準どおり | `OrderCancelCheckTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.41 | u9-order-cancel/security-requirements | 2 つの POST は、ログインしたスタッフだけが使え、操作の確かめの値（CSRF）を確かめる。2 つのアドレスを GET で開いたときは、 | 基準どおり | `OrderCancelCheckTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR7.42 | u9-order-cancel/security-requirements | 得意先の画面には取り消しの操作を置かず、StorefrontUI は Ordering の `cancelOrder` を呼ばない | 基準どおり | `StorefrontCancelAbsenceTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.1 | u1-walking-skeleton/security-requirements | 得意先の個人情報を、アドレスと動作の記録に出さない。故障したときも同じにする | 基準どおり | `OrderScreensTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.2 | u1-walking-skeleton/security-requirements | 得意先の画面から、ほかの人の注文を見られない。完了の画面は、受注番号をアドレスに入れて開く形にしない | 基準どおり | `OrderScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.3 | u1-walking-skeleton/security-requirements | 個人情報を含む画面を、ブラウザーの控えに残させない | 基準どおり | `EntryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.4 | u6-projection/security-requirements | 在庫推移の計算と画面に、得意先の個人情報を渡さない。アドレスに入れるのは、期間、絞り込み、花材の番号だけにする | 基準どおり | `ComponentBoundaryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.5 | u3-catalog/security-requirements | 選んだファイルの名前は、アドレス（URL）、操作の記録、故障の記録に出さない。写真の中身と説明も、記録に出さない | 基準どおり | `CatalogLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.6 | u3-catalog/security-requirements | 試験と作り直しで使う写真は、架空のもの（色や図形だけで作った画像など）にする。実在の人や店の写真は使わない | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.7 | u4-web-order/security-requirements | U4 で足した操作（戻る操作、画面の確かめ、確定の断り、確定に時間がかかったときの記録）でも、得意先の入力をアドレス（URL）と記録に出さな | 基準どおり | `PlacementRecordsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.8 | u4-web-order/security-requirements | 戻る操作の答え（C2）と、断りの C3 も、ブラウザーの控えに残させない | 基準どおり | `OrderEditTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.9 | u4-web-order/security-requirements | 確定の断りの答えと、quoteChanged の前と今には、その注文の花束の内容のほかに、ほかの人の注文の内容を入れない | 基準どおり | `PlacementAnswersTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.10 | u5-order-desk/security-requirements | S2 のアドレスと記録に、届け先と注文者の名前、住所、電話番号、メールアドレス、お届けメッセージを出さない。アドレスに入るのは scope、 | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.11 | u5-order-desk/security-requirements | 内容を開いた S2 と、一部を入れ替える答えも、ブラウザーの控えに残させない | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.12 | u5-order-desk/security-requirements | ログインしていない人には、一覧も内容も示さない。S2 のアドレス（範囲、絞り込み、受注番号を付けたものを含む）を開くと、ログインの画面に移る | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.13 | u7-staff-access/security-requirements | 時間切れのあとに、得意先の連絡先を、だれもいない画面に残さない。保存していない入力があっても、ほかの窓が開いていても、終わる時刻の確かめで  | 基準どおり | `SessionTimeoutScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.14 | u7-staff-access/security-requirements | 「終わった」は、受け取る側が終わらせたと確かめたときだけ書く。ほかのサイトから開いた S1、前に開いたままの S1 での誤ったパスワード、偽 | 基準どおり | `SessionTimeoutScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.15 | u8-phone-order/security-requirements | S7 の入力は、アドレス、記録、ブラウザーの控えに出さない。S2 へ移るアドレスには受注番号と 2 つの印だけを入れる。S7 の答えは `C | 基準どおり | `PhoneOrderPlacementTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.16 | u8-phone-order/security-requirements | 記録の行に、受けたスタッフのログイン名と表示する名前、submissionKey を入れない。花材の番号は、決まった形のときだけそのまま書き | 基準どおり | `MaterialRecordsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR8.17 | u9-order-cancel/security-requirements | 取り消しのアドレスと記録に、個人情報と花束の名前を入れない。受注番号と一覧の選び方は送る本文で渡し、S2 に移るアドレスには U5 の値（s | 基準どおり | `OrderCancelCheckTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.1 | u1-walking-skeleton/reliability-requirements | U1 の全画面で、WCAG 2.1 の A と AA の自動の検査（axe）の違反が 0 件 | 基準どおり | `CatalogAndStockScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.2 | u1-walking-skeleton/reliability-requirements | 登録、注文、在庫の入力、一覧を、キーボードだけで終えられる | 自動の部分は通過。人の確かめは未記録 | OrderScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.3 | u2-inventory/reliability-requirements | S4 のすべての状態で、WCAG 2.1 の A と AA の自動の検査（axe）の違反が 0 件 | 基準どおり | `ReceiveArrivalScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.4 | u2-inventory/reliability-requirements | 行を足す、除く、保存、「入荷した」、先の変更での選択、移る前の確認を、キーボードだけで終えられる。窓を開くと窓の中に、閉じると決めた場所に、 | 自動の部分は通過。人の確かめは未記録 | ReceiveArrivalScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.5 | u2-inventory/reliability-requirements | 保存できたこと、誤り、知らせ、「入荷した」を押せない理由が、読み上げでも伝わる形になっている | 自動の部分は通過。人の確かめは未記録 | ReceiveArrivalScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.6 | u6-projection/reliability-requirements | S3 のすべての状態で、WCAG 2.1 の A と AA の自動の検査（axe）の違反が 0 件 | 基準どおり | `ProjectionScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.7 | u6-projection/reliability-requirements | 期間、絞り込み、内訳の開閉、S4 へ進むこと、30 日間の表を横に動かすことを、キーボードだけで終えられる。操作の場所が、内訳を開くと見出し | 自動の部分は通過。人の確かめは未記録 | ProjectionScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.8 | u6-projection/reliability-requirements | 不足、廃棄、期限切れ、確認待ちを、色を見なくても分かる。示している花材の数と、表の見出しとのつながりが、読み上げでも伝わる形になっている | 自動の部分は通過。人の確かめは未記録 | ProjectionScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.9 | u3-catalog/reliability-requirements | S5、S6、C1 の状態で、使いやすさの自動の検査の違反を 0 件にする。S5 と S6 の状態は、一覧、入力の誤り、先の変更、消せない理由 | 基準どおり | `CatalogEditScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.10 | u3-catalog/reliability-requirements | 花材と花束の登録、変更、削除、写真を選ぶ、写真を除くを、キーボードだけで終えられる。確認の窓の中では、Tab が窓の中だけを回り、Esc で | 基準どおり | `CatalogEditScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.11 | u3-catalog/reliability-requirements | 写真の誤り、使える形式と大きさの案内、預かりの文は、写真の欄と結び付けて読み上げられる。商品一覧の写真は、説明の文が写真の代わりの文になり、 | 自動の部分は通過。人の確かめは未記録 | CatalogEditScreensTest.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.12 | u3-catalog/reliability-requirements | S5、S6、C1 を、要件の NFR9 の確認の表で人が確かめ、不合格を 0 件にする。確かめるのは、キーボードだけの操作、操作中の場所の見 | 自動の部分は通過。人の確かめは未記録 | CatalogEditScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.13 | u4-web-order/reliability-requirements | C1 から C4 の U4 で足した状態で、使いやすさの自動の検査（axe）の違反を 0 件にする。状態は、花束が 0 件、読み込めない、8 | 基準どおり | `EntryFaultScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.14 | u4-web-order/reliability-requirements | 誤りの一覧から欄へ進む、欄を直して離れる、確定する、戻る操作、届け日を選び直す、を、キーボードだけで終えられる。操作の場所は、次の順で決める | 基準どおり | `EntryFlowScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.15 | u4-web-order/reliability-requirements | 欄の下の誤りの文は、欄と結び付けて読み上げられ、誤りのある欄は誤りとして伝わる。一覧の数の変化、送っている間の文、断りの理由は、操作の場所を | 基準どおり | `EntryValidationScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.16 | u4-web-order/reliability-requirements | C1 から C4 の U4 で足した状態を、要件の NFR9 の確認の表で人が確かめ、不合格を 0 件にする | 自動の部分は通過。人の確かめは未記録 | 人の確かめ、または対応する試験が見つからない | 人（承認ゲート） | Unverified |
| NFR9.17 | u5-order-desk/reliability-requirements | S2 の U5 で足した状態で、使いやすさの自動の検査（axe）の違反を 0 件にする。状態は、今日以降、過去、絞り込みで 0 件、受注がな | 基準どおり | `OrderDeskUsabilityIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.18 | u5-order-desk/reliability-requirements | 範囲の切り替え、絞り込み、ページの移動、内容を開く、「絞り込みを解く」を、キーボードだけで終えられる。範囲は左右の矢印で選べる。操作の場所は | 基準どおり | `OrderDeskScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.19 | u5-order-desk/reliability-requirements | 件数の文と、示している件の範囲は、知らせの場所（1 つだけ）から、操作の場所を動かさなくても読み上げられる。選んだ受注の行は、選んでいること | 基準どおり | `OrderDeskUsabilityIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.20 | u5-order-desk/reliability-requirements | S2 の U5 で足した状態を、要件の NFR9 の確認の表で人が確かめ、不合格を 0 件にする | 自動の部分は通過。人の確かめは未記録 | 人の確かめ、または対応する試験が見つからない | 人（承認ゲート） | Unverified |
| NFR9.21 | u7-staff-access/reliability-requirements | 知らせの窓は WCAG 2.1 の AA を満たし、2.2.1（時間の調整）を満たす。役割は `alertdialog`、名前は見出し、説明 | 自動の部分は通過。人の確かめは未記録 | SessionTimeoutScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.22 | u7-staff-access/reliability-requirements | S1 の 3 つの文（「ログイン名かパスワードが違います」、止めているときの文、30 分の文）は、開いたときに操作の場所を文に移し、読み上げ | 基準どおり | `SessionExpiryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.23 | u8-phone-order/reliability-requirements | S7 の入力の画面、確認の画面、断りの画面、花束がないときの画面と、S2 の受け付けの知らせ（4 つの文）と「電話」の目印は、WCAG 2. | 基準どおり | `PhoneOrderUsabilityIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.24 | u8-phone-order/reliability-requirements | S7 は、キーボードだけで、花束を選び、入力し、確かめ、受け付けられる。誤りの一覧、届け日を選び直すとき、S2 の知らせに、操作の場所が移る | 自動の部分は通過。人の確かめは未記録 | PhoneOrderScreenIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR9.25 | u9-order-cancel/reliability-requirements | 内容の 3 つの状態（取り消せる、期限を過ぎた、取り消してある）、確認の窓、取り消しの知らせ（done、already、tooLate）、故 | 基準どおり | `OrderCancelScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR9.26 | u9-order-cancel/reliability-requirements | キーボードだけで、「この受注を取り消す」を押し、窓で選び、閉じられる。窓を開いたら「取り消さずに戻る」に、閉じたら「この受注を取り消す」に、 | 自動の部分は通過。人の確かめは未記録 | OrderDeskUsabilityIT.java（自動の部分は通過。人の確かめが記録にない） | 人（承認ゲート） | Unverified |
| NFR10.1 | u1-walking-skeleton/reliability-requirements | PC にある Chrome と Edge で、U1 の流れが最後まで通る | 基準どおり | `OrderScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.2 | u1-walking-skeleton/reliability-requirements | 得意先の画面は幅 375、スタッフの画面は幅 1,280 ピクセルで、横に動かさずに使える | 基準どおり | `OrderToProjectionScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.3 | u2-inventory/reliability-requirements | PC にある Chrome と Edge で、U2 の流れが最後まで通る。幅 1,280 ピクセルでは 2 つの枠が左右に並び、幅 768  | 基準どおり | `ReceiveArrivalScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.4 | u6-projection/reliability-requirements | PC にある Chrome と Edge で、U6 の流れが最後まで通る。幅 1,280 ピクセルでは、7 日間の表を横に動かさずに見られる | 基準どおり | `ProjectionScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.5 | u3-catalog/reliability-requirements | スタッフの画面は、幅 1,280 ピクセルで、S5 と S6 の一覧と入力の枠を横に動かさずに使える。得意先の画面は、写真のある商品一覧を幅 | 基準どおり | `CatalogEditScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.6 | u4-web-order/reliability-requirements | C2 の誤りの一覧と、C3 の quoteChanged の前と今、上限いっぱいの区切りのない文字は、幅 375 ピクセルで横に動かさずに見 | 基準どおり | `EntryFlowScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.7 | u4-web-order/reliability-requirements | JavaScript が動かないブラウザーでも、C2 の誤りの表示、確定、戻る操作、届け日を選び直す、の流れを最後まで通せる。誤りの文は、J | 基準どおり | `EntryFlowScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.8 | u5-order-desk/reliability-requirements | 幅 1,280 ピクセルで、S2 の一覧、ページの移動、内容（上限いっぱいの区切りのない文字と、改行を含む住所とメッセージ）を、横に動かさず | 基準どおり | `OrderDeskUsabilityIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.9 | u5-order-desk/reliability-requirements | JavaScript が動かないブラウザーでも、範囲の切り替え、絞り込み（「表示する」）、ページの移動、内容を開く、「絞り込みを解く」の流れ | 基準どおり | `OrderDeskUsabilityIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.10 | u7-staff-access/reliability-requirements | 知らせの窓、延ばさない確かめ、タブどうしの分け合いは、Chrome と Edge の最新版で動く。スタッフの画面の幅 1,280 ピクセルで | 基準どおり | `SessionTimeoutScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.11 | u7-staff-access/reliability-requirements | JavaScript が動かなくても、ログイン、5 回の誤りで止めること、30 分の次の操作で S1 に理由が出ることは働く。知らせの窓は出 | 基準どおり | `SessionTimeoutScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.12 | u8-phone-order/reliability-requirements | S7 は Chrome と Edge の最新版で動く。幅 1,280 ピクセルと 768 ピクセルで、横に動かさずに使える。200% に拡大 | 基準どおり | `PhoneOrderUsabilityIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.13 | u8-phone-order/reliability-requirements | JavaScript が動かなくても、受け取る側の確かめで同じ文が出て、受け付けられ、S2 に知らせが出る。このとき、読み直すと知らせがもう | 基準どおり | `PhoneOrderScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.14 | u9-order-cancel/reliability-requirements | 取り消しのボタン、理由の文、確認の窓、知らせは、Chrome と Edge の最新版で動く。幅 1,280 ピクセルと 768 ピクセルで、 | 基準どおり | `OrderCancelScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR10.15 | u9-order-cancel/reliability-requirements | JavaScript が動かなくても、「この受注を取り消す」で窓を開いた S2 が返り、「はい、取り消す」で取り消せ、知らせが出る。このとき | 基準どおり | `OrderCancelScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.1 | u1-walking-skeleton/observability-requirements | 失敗したとき、使う人には、何が起きたかと次にすることを示す。内部の誤りの文や、原因の番号だけを示さない | 基準どおり | `PlacementLogTest.java, MaterialLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.2 | u1-walking-skeleton/observability-requirements | 失敗の記録に、日時（日本時間）、操作の名前、原因を残す。画面と記録を結び付ける番号も付け、画面に示す | 基準どおり | `PlacementLogTest.java, MaterialLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.3 | u1-walking-skeleton/observability-requirements | 形に合わない入力（BR1.4）は、保存先の故障と違う種類で記録する | 基準どおり | `PlacementLogTest.java, MaterialLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.4 | u1-walking-skeleton/observability-requirements | 故障の記録に、個人情報、パスワード、ログイン中の印を入れない。SQL に渡した値も入れない | 基準どおり | `PlacementLogTest.java, MaterialLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.5 | u2-inventory/reliability-requirements | 保存、誤り、先の変更、故障のどの結果でも、保存していないほかの入力が残る | 基準どおり | `ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.6 | u2-inventory/reliability-requirements | 保存していない入力がある画面から移る前に、必ず確かめる | 基準どおり | `ReceiveArrivalScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.7 | u2-inventory/observability-requirements | 入荷予定の保存と「入荷した」が故障したとき、何が起きたかと次にすることを示し、画面と記録を結び付ける番号を付ける | 基準どおり | `ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.8 | u2-inventory/observability-requirements | 入荷予定の保存と「入荷した」ができたことを、記録に残す。「入荷した」は、在庫に足したか、予定だけを消したかも分かるようにする | 基準どおり | `ArrivalScreenTest.java, ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.9 | u2-inventory/observability-requirements | 先に変更があったための断りは、故障と違う種類で記録する | 基準どおり | `ArrivalScreenTest.java, ReceiptScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.10 | u6-projection/observability-requirements | 在庫推移の読み取りか計算が故障したとき、途中の本数も古い本数も示さず、U1 と同じ故障の画面に、次にすることと、記録と結び付ける番号を示す | 基準どおり | `ProjectionScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.11 | u6-projection/observability-requirements | 在庫推移を見たことは、記録に残さない。アドレスの正しくない値も、故障として残さない | 基準どおり | `ProjectionScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.12 | u3-catalog/reliability-requirements | 保存、誤り、先の変更、故障、削除できなかったときのどの結果でも、保存していないほかの入力と、預かった写真が残る | 基準どおり | `CatalogEditScreensTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.13 | u3-catalog/observability-requirements | 花材と花束の保存、削除、写真の預かりが故障したとき、何が起きたかと次にすることを示し、画面と記録を結び付ける番号を示す。入力は残す | 基準どおり | `CatalogFaultsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.14 | u3-catalog/observability-requirements | 花材と花束の登録、変更、削除ができたことを、操作の名前と番号だけで記録に残す。写真の有無は残す。ファイルの名前、写真の中身、説明の文は残さな | 基準どおり | `CatalogLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.15 | u3-catalog/observability-requirements | 入力の誤り、写真の誤り、先の変更、消せない、預かりが切れたは、故障として残さない。先の変更による断りは、U2 と同じく、故障と違う種類で残す | 基準どおり | `CatalogFaultsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.16 | u3-catalog/observability-requirements | 写真を預けるアドレスで、量が多すぎる、操作の確かめの値が合わないとして断ったときは、U1 と同じ断りの理由で残す。同時に読み解く数を待ちきれ | 基準どおり | `PhotoAddressesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.17 | u4-web-order/reliability-requirements | 確定、確認、戻る操作のどの結果でも、入力を失わない。断られたとき、保存できなかったとき、結果が分からないとき、戻れなかったときは、C3 の内 | 基準どおり | `PlacementAnswersTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.18 | u4-web-order/observability-requirements | 商品一覧の読み込み、確認、確定、戻る操作が故障したとき、何が起きたかと次にすることを示し、画面と記録を結び付ける番号を示す。確定の故障だけは | 基準どおり | `BouquetListTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.19 | u4-web-order/observability-requirements | 確定の断りのうち、quoteChanged、notOrderable、deliveryDateOutOfRange は、情報の重さで、日時、 | 基準どおり | `PlacementRecordsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.20 | u4-web-order/observability-requirements | 確定の処理に 10 秒以上かかったときは、注意の重さで、日時、操作の名前、かかった時間、結果の種類（受注ができたときは受注番号）を 1 行残 | 基準どおり | `PlacementLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.21 | u4-web-order/observability-requirements | 受注ができたときの行（U1 の「受注ができた」）に、送り直しで同じ受注を返したことと、送られた内容が受け付けた内容と違ったこと（differ | 基準どおり | `PlacementLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.22 | u5-order-desk/observability-requirements | 一覧を読めないとき、内容を読めないときは、何が起きたかと次にすることを示し、画面と記録を結び付ける番号を示す。一覧の故障は 500 で、S2 | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.23 | u5-order-desk/observability-requirements | 一覧と内容を読んだこと、受注が見つからなかったこと（404）、アドレスに読めない値が入っていたことは、記録に残さない。故障の行にも、受注番号 | 基準どおり | `OrderDeskScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.24 | u5-order-desk/reliability-requirements | 一部の入れ替えに失敗したとき（答えが届かない、待ちきれない）は、前の一覧を残し、「表示を変えられませんでした。もう一度お試しください」を示す | 基準どおり | `OrderDeskScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.25 | u7-staff-access/observability-requirements | U7 で増える場面を、決まった操作の名前と種類で記録する。注意：`op=login kind=suspended`、`kind=suspen | 基準どおり | `StaffAccessLogTest.java`（記録の場面）、`StaffCommandsTest.java`（操作ごとの記録と目印の文字が出ないこと）：`bouquet:verify` 通過 | — | Met |
| NFR11.26 | u7-staff-access/observability-requirements | 記録のどの行にも、ログイン名、表示する名前、パスワード、ログイン中の印、名前から作った値を入れない。利用を止めた人の状態を消したときは、ふつ | 基準どおり | `StaffAccessLogTest.java`（記録の場面）、`StaffCommandsTest.java`（操作ごとの記録と目印の文字が出ないこと）：`bouquet:verify` 通過 | — | Met |
| NFR11.27 | u7-staff-access/observability-requirements | 管理用のコマンドの故障は、何が起きたかと次にすることを示し、記録の番号を示す。`alreadyExists` と `notFound` は故 | 基準どおり | `StaffCommandsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.28 | u8-phone-order/observability-requirements | 確定（`op=placeOrder`）の記録の行のすべての種類に、`channel=web` か `channel=phone` を入れる。 | 基準どおり | `PlacementRecordsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.29 | u8-phone-order/observability-requirements | 形の違う submissionKey を断ったときは、注意の行に、操作の名前と欄の名前（`submissionKey`）だけを書く。確定の操 | 基準どおり | `PhoneOrderKeyTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.30 | u8-phone-order/observability-requirements | S7 と S2 の故障（花束を読めない、確認の故障、保存できなかった、入力の画面を開けなかった、受け付けたあとに一覧か内容を読めない）は、使 | 基準どおり | `PhoneOrderPlacementTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.31 | u8-phone-order/observability-requirements | 花材の番号を書く記録の行（`done`、`received`、`conflict`）は、決まった形の番号ではそのまま、形の違う値では `un | 基準どおり | `MaterialRecordsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.32 | u9-order-cancel/observability-requirements | 「はい、取り消す」の結果ごとに、StaffUI の受け取る側が記録の行を 1 つ書く。cancelled は `op=cancelOrder | 基準どおり | `CancelLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.33 | u9-order-cancel/observability-requirements | 取り消しの故障（確かめの POST で一覧を読めない、内容を読めない、取り消しの書き込みができない）は、使う人に何が起きたかと次にすることを | 基準どおり | `OrderCancelTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR11.34 | u9-order-cancel/observability-requirements | 「はい、取り消す」の受け取りから答えまでが 10 秒以上かかったときだけ、注意の行 `op=cancelOrder kind=slow el | 基準どおり | `CancelLogTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.1 | u1-walking-skeleton/reliability-requirements | 行カバレッジは全体で 80% 以上、業務の規則（Ordering、Inventory、InventoryProjection、Product | 基準どおり | `pom.xml`：`bouquet:verify` 通過 | — | Met |
| NFR12.2 | u1-walking-skeleton/reliability-requirements | 書き方の検査の警告は 0 件、分岐の複雑さは関数ごとに 10 以下 | 基準どおり | `checkstyle.xml`：`bouquet:verify` 通過 | — | Met |
| NFR12.3 | u1-walking-skeleton/reliability-requirements | 部品の一覧にない向きの呼び出しは 0 件 | 基準どおり | `ComponentBoundaryTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.4 | u1-walking-skeleton/reliability-requirements | 書き方の検査、試験、カバレッジ、ビルドを、1 つのコマンドで動かせる | 基準どおり | `bouquet.js`：`bouquet:verify` 通過 | — | Met |
| NFR12.5 | u2-inventory/reliability-requirements | U1 の NFR12.1 から NFR12.4 を、U2 のコードを足したあとも満たす | 基準どおり | `pom.xml`：`bouquet:verify` 通過 | — | Met |
| NFR12.6 | u2-inventory/reliability-requirements | 保存していない入力の確かめ、確認の窓、先の変更の知らせは、U3 と U8 が使い回せる形にする | 基準どおり | `ScreenScriptsTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.7 | u6-projection/reliability-requirements | U1 の NFR12.1 から NFR12.4 を、U6 のコードを足したあとも満たす。在庫推移の計算のコードは、その部分だけで行カバレッジ | 基準どおり | `pom.xml`：`bouquet:verify` 通過 | — | Met |
| NFR12.8 | u6-projection/reliability-requirements | 計算のコードは、画面も保存先もなしで試験できる | 基準どおり | `ForecastBalanceTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.9 | u3-catalog/reliability-requirements | 花材と花束の決まり（名前、価格、構成、写真の形式、大きさ、画素数、読めること）と、消せるかの確かめのコードは、行カバレッジを 90% 以上に | 基準どおり | `CatalogRulesTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.10 | u3-catalog/reliability-requirements | 写真の形式ごとの確かめは、形式ごとに分け、関数ごとの分岐の複雑さを 10 以下にする | 基準どおり | `checkstyle.xml`：`bouquet:verify` 通過 | — | Met |
| NFR12.11 | u4-web-order/reliability-requirements | 入力の値の決まり（BR23.1 から BR23.6）、決まりを渡す操作（getInputRules）、確定の確かめ直しと断りの答えを作るコー | 基準どおり | `pom.xml`：`bouquet:verify` 通過 | — | Met |
| NFR12.12 | u4-web-order/reliability-requirements | 入力の値の決まりは、欄の形（電話番号、メールアドレス、文字の欄）ごとに分け、関数ごとの分岐の複雑さを 10 以下にする | 基準どおり | `OrderInputRules.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.13 | u4-web-order/reliability-requirements | 画面の確かめの JavaScript は、カバレッジの対象に入らない代わりに、入力の例の表の `both` の行をすべて画面の試験で通す。次 | 基準どおり | `EntryValidationScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.14 | u5-order-desk/reliability-requirements | 範囲、並びの向き、届け日の読み替え、ページの丸め方、選べる日、受注番号の形の決まりは `ordering.domain` に置き、今の `p | 基準どおり | `OrderSearchTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.15 | u5-order-desk/reliability-requirements | `app.js` に選択欄を答えに合わせる動きと、失敗したときに戻す動きを足しても、今の U6 の S3 の画面の試験とアクセシビリティの試 | 基準どおり | `OrderListScreenTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.16 | u7-staff-access/reliability-requirements | 失敗の数え方、止める判断、30 分と延ばさない確かめの判断は、業務の規則として StaffAccess の `domain` に置き、行カバ | 基準どおり | `LoginFailureTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR12.17 | u8-phone-order/reliability-requirements | 基準は変えない。行カバレッジは全体で 80% 以上、業務の規則は 90% 以上のまま。U8 は Ordering の業務の規則を足さないので | 基準どおり | `code-summary.md`：`bouquet:verify` 通過 | — | Met |
| NFR12.18 | u9-order-cancel/reliability-requirements | 基準は変えない。行カバレッジは全体で 80% 以上、業務の規則は 90% 以上のまま。取り消せるかの決め方（BR43.1）は、Orderin | 基準どおり | `pom.xml`：`bouquet:verify` 通過 | — | Met |
| NFR13.1 | u1-walking-skeleton/reliability-requirements | 1 つのコマンドで、架空のデータが入った最初の状態に作り直せる。消す前に、消す対象を示して確かめる | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.2 | u1-walking-skeleton/reliability-requirements | アプリの起動中は作り直さず、止めるように示して終わる | 基準どおり | `StartupIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.3 | u2-inventory/reliability-requirements | 作り直した最初の状態に、架空の入荷予定が入っている。これからの予定、同じ日の 2 行、確認待ちの予定を含む | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.4 | u2-inventory/reliability-requirements | U1 の形のデータのファイルで起動したときは、作り直すように示して止まる。ファイルは変えない | 基準どおり | `DatabaseSchemaTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.5 | u6-projection/reliability-requirements | 作り直した最初の状態で S3 を開くと、不足、廃棄、期限切れ、入荷の確認待ち、在庫が未入力がそれぞれ見える。作り直した日がいつでも同じになる | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.6 | u6-projection/reliability-requirements | U2 の形で作ったデータのファイルは、作り直さなくても、そのまま使える | 基準どおり | `StartupIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.7 | u3-catalog/reliability-requirements | 作り直した最初の状態に、写真のある花束、写真のない花束、「出さない」の花束、受注のある花束、使われていない花材が入っている。写真は架空のもの | 基準どおり | `StartupIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.8 | u3-catalog/reliability-requirements | U3 で表の形が変わる。形の番号 5 のデータのファイルは、起動のときに 6 へ移し替え、今のデータを残す。同じ名前の花材が重なっていれば、 | 基準どおり | `ResetSpeedPerf.java`：`bouquet:perf` 通過 | — | Met |
| NFR13.9 | u4-web-order/reliability-requirements | U4 は表の形を変えない。形の番号は 6 のままで、移し替えは起きない。作り直した最初の状態には、注文できる花束（構成が 1 行のものと複数 | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.10 | u5-order-desk/reliability-requirements | U5 は表の形を変えない。形の番号は 6 のままで、移し替えは起きない。作り直した最初の状態で、今日以降と過去の受注、メッセージとメールアド | 基準どおり | `BreakableOrders.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.11 | u7-staff-access/reliability-requirements | データを作り直したあとも、`register-staff` でスタッフを登録し、ログインできる。作り直しで、ログインの失敗の数とログイン中の | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.12 | u8-phone-order/reliability-requirements | データを作り直したあとも、S7 で電話の注文を受け付けられ、S2 に「電話」の目印付きで載る。架空のデータには、電話の受注を含めない（作り直 | 基準どおり | `OrderDeskScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR13.13 | u9-order-cancel/reliability-requirements | データを作り直したあとも、受注を取り消せ、S2 に「取り消し」の目印付きで残り、S3 の出庫予定から外れる。架空のデータには、取り消した受注 | 基準どおり | `ResetCommandTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.1 | u1-walking-skeleton/reliability-requirements | PC の時刻の設定にかかわらず、日本時間の 0 時で日付を区切る | 基準どおり | `JapanClockTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.2 | u1-walking-skeleton/reliability-requirements | 0 時の前後、月末、年末、うるう日をまたぐ届け日と出荷日が正しい | 基準どおり | `OrderingTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.3 | u1-walking-skeleton/reliability-requirements | 金額は円の整数だけで扱い、小数で計算しない | 基準どおり | `DatabaseSchemaTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.4 | u2-inventory/reliability-requirements | 入荷予定の「今日から」、確認待ちの「今日より前」、入荷日の「今日まで」、「もう数えたか」を尋ねる境目が、日本時間の 0 時で切り替わる | 基準どおり | `ReceiveArrivalTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.5 | u2-inventory/reliability-requirements | 画面を開いたまま日付が変わっても、誤った内容を保存しない | 基準どおり | `ArrivalPlanTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.6 | u6-projection/reliability-requirements | 「今日」の列、期限切れと今日の廃棄の境目、確認待ちと今日の入荷の境目、「入力が古い」が、日本時間の 0 時で切り替わる | 基準どおり | `InventoryProjectionTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.7 | u6-projection/reliability-requirements | 月末、年末、うるう日をまたいでも、日を飛ばさず、使える最後の日が正しい | 基準どおり | `MaterialForecastTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.8 | u3-catalog/reliability-requirements | 花材と花束の最後に変えた日時と、先の変更の知らせに示す日時は、日本時間で示す。預かりの 30 分の期限も、同じ時計で数える | 基準どおり | `CatalogEditScreenIT.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.9 | u4-web-order/reliability-requirements | 届け日の範囲は、確認、確定、戻る操作、確定のときの入力の誤りのどれでも、その操作で 1 回読んだ日本時間の時刻で決める。0 時をまたいだとき | 基準どおり | `OrderRoundTripTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.10 | u5-order-desk/reliability-requirements | 「今日以降」と「過去」の境目と、届け日の絞り込みが範囲に入るか（前日の出荷日で決める）は、その操作で 1 回読んだ日本時間の時刻で決める。0 | 基準どおり | `OrderSearchTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.11 | u7-staff-access/reliability-requirements | 15 分と 30 分は、日本時間の 0 時、月末、年末をまたいでも同じに数える | 基準どおり | `SessionTimeoutTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.12 | u8-phone-order/reliability-requirements | 届け日の選べる範囲は、S7 でも日本時間の 0 時で区切る。確認の画面を開いている間に 0 時をまたぐと、受け付けは deliveryDat | 基準どおり | `PhoneOrderMidnightTest.java`：`bouquet:verify` 通過 | — | Met |
| NFR14.13 | u9-order-cancel/reliability-requirements | 取り消せるかは、日本時間の 0 時で区切る。出荷日 12/21 の受注は 12/20 23:59:59 に取り消せ、12/21 0:00:0 | 基準どおり | `OrderCancelMidnightTest.java`：`bouquet:verify` 通過 | — | Met |
| DEPLOY-1 | team.md の Deployment | 統合先に入れるたびに、PC でアプリを起動して最小の流れ（登録、注文、受注の確認、在庫推移）を確かめる | 自動の画面試験（Chrome、Edge）は通過。手順書の `bouquet:reset` と `bouquet:staff` は本物の端末でしか答えられず、AI は動かせなかった | `OrderToProjectionScreenIT` ほか。人の確かめは未記録 | 人（承認ゲート） | Unverified |

## 持ち越し・制約

- NFR2.9 の余裕は 7.2 MB で、見込み（10 MB 以上）に届いていません。上限を 1,000 万画素に下げたあとの値です（下げる前は 1,200 万画素で 64.8 MB）。見積もり（画素数に比例）は外れました（実測 56.8 MB）。理由は未検証で、メモリーに画素数に比例しない固定の分が含まれるためと考えられます。JDK（今回は OpenJDK 25.0.5.1）を上げたときは測り直してください
- `apps/bouquet/target/surefire-reports/` には、以前の中断した実行の古いファイルが残っています（今回の実行分は失敗 0、エラー 0）
