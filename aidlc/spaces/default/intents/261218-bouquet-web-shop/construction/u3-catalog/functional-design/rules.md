# 業務の決まり：U3 花材と花束

[作る単位](../../../inception/units-generation/unit-of-work.md)（unit-of-work）の U3 で守る決まりです。もとにしたのは、[要件](../../../inception/requirements-analysis/requirements.md)（requirements）の FR1、[ストーリー](../../../inception/user-stories/stories.md)（stories）の US1.1 から US1.3 と US2.1、[部品の一覧](../../../inception/domain-design/components.md)（components）、[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT2、CT3、CT5、CT7、[画面の設計](../../../inception/refined-mockups/mockups.md)（mockups）と[操作の決まり](../../../inception/refined-mockups/interaction-spec.md)（interaction-spec）、[質問の回答](functional-design-questions.md)です。データの形は [entities.md](entities.md)、手順は [functional-spec.md](functional-spec.md) にあります。

[U1](../../u1-walking-skeleton/functional-design/rules.md)、[U2](../../u2-inventory/functional-design/rules.md)、[U6](../../u6-projection/functional-design/rules.md) の決まりは続きます。ただし、U1 の BR1.4（形に合わない値を故障として知らせる）は、この文書の BR18.3、BR19.2、BR19.3 の欄ごとの誤りに置き換わります。U1 の BR1.1 と BR2.1（欠けている欄）、BR1.2（前後の空白を除く）、BR1.3（登録した順）、BR2.2（「出す」の花束だけを示す）は変わりません。番号が重ならないように、18 番台から始めます。

`source` の Q1 から Q9 は質問の回答です。見直し（[review-01](reviews/review-01.md)）の指摘を受けて、BR18.2、BR18.6、BR19.5、BR20.1、BR20.2、BR20.4 から BR20.6、BR21.4、BR22.2 を直し、BR20.8 と BR22.7 を足しました。

2026-12-23 依頼者の指示で変更：測った値 プログレッシブの JPEG 5,000 万画素 173.5 MB、1,200 万画素 61.4 MB、2,000 万画素 80.5 MB。プログレッシブの JPEG の画素数の上限を 12,000,000 にした（BR20.1、BR22.7）。

2026-12-25 Build and Test の戻し（NFR2.9）で変更：1 枚あたりのメモリーが全体の測りで 64.8 MB になり、64 MB の基準を超えた（同じ試験だけの再実行は 55.2 MB、余裕は 3 MB ほどしかなかった）ため、プログレッシブの JPEG の画素数の上限を 1,200 万画素から 1,000 万画素に下げた。基準の 64 MB、5 MB、ふつうの JPEG・PNG・WebP の 5,000 万画素は変えていない。2026-12-23 の記録（案 A、測った値）は、そのときの決定として残す。

## Rules

```yaml
rules:
  - id: BR18.1
    statement: 花材名は、前後の空白を除いて 1 文字以上 50 文字までとする
    category: validation
    applies: Material
    trigger: 花材を登録するとき、直すとき
    logic: >
      前後の空白を除く（U1 の BR1.2）。IF 残りが空 THEN name の required。
      ELSE IF 51 文字以上 THEN name の tooLong（limit 50）。文字は、見た目の 1 文字を 1 と数える
    violation: invalidInput。文は「花材名を入力してください」「花材名は 50 文字までです」
    source: [FR1.2, AC1.1.3, CT3, mockups の S5]
  - id: BR18.2
    statement: ほかの花材と同じ名前は登録できない
    category: validation
    applies: Material
    trigger: 花材を登録するとき、直すとき
    logic: >
      前後の空白を除いた名前を、ほかのすべての花材の名前と比べる。直すときは、その花材自身とは比べない。
      IF 文字がすべて同じ花材がある THEN name の duplicateName。全角と半角、大文字と小文字の違いは、違う名前とする。
      2 人が同じ名前を同時に登録するとき、または直して同じ名前にするときも、保存されるのは 1 件だけで、もう 1 件は duplicateName になる。
      確かめてから保存するまでの間に入った保存も見落とさないように、保存先が名前の重なりを最後に断る。守り方は NFR Design で決める（今の material 表の name には重なりを断る制約がない）
    violation: invalidInput。文は「「バラ（赤）」は、もう登録されています」
    source: [FR1.2, AC1.1.2, Q7, NFR4]
  - id: BR18.3
    statement: 品質維持日数は、1 以上の整数とする
    category: validation
    applies: Material
    trigger: 花材を登録するとき、直すとき
    logic: >
      前後の空白を除く。IF 空 THEN shelfLifeDays の required。
      ELSE IF 数字だけでできていない、0、扱える整数の上限より大きい THEN shelfLifeDays の notPositiveInteger。
      「1.5」「-3」「５」（全角）は数字だけとみなさない。U1 の BR1.4 の故障の知らせに置き換わる
    violation: invalidInput。文は「品質維持日数は 1 以上の整数で入力してください」
    source: [FR1.2, AC1.1.3, U2 の receiveArrival の上限の扱い]
  - id: BR18.4
    statement: 入力の誤りは、見つかった分をすべて返し、入力を消さない
    category: policy
    applies: [Material, Bouquet]
    trigger: 登録するとき、直すとき
    logic: 名前、日数、価格、構成、写真の誤りを、最初の 1 つで止めずにすべて返す。何も保存しない。画面は、送られた入力をそのまま欄に戻す
    violation: なし
    source: [CT1, AC1.1.3, AC1.2.3, AC1.2.8]
  - id: BR18.5
    statement: 品質維持日数を直すと、すでに入荷した分も新しい日数で在庫推移を計算する
    category: calculation
    applies: Material
    trigger: 品質維持日数を直して保存したとき
    logic: >
      在庫推移の結果は保存しないので（U1 の BR7.3）、次に在庫推移を開いたときから、すべての入荷分の使える最後の日が、
      入荷日に新しい日数を足した日になる。在庫と入荷予定のデータは変えない
    violation: なし
    source: [FR1.8, U6 の BR14.3]
  - id: BR18.6
    statement: 花材を直すときは、開いたあとに先の変更や削除がなかったかを確かめる
    category: constraint
    applies: Material
    trigger: 花材を直して保存するとき
    logic: >
      次の順に確かめる。(1) IF その花材がもうない THEN notFound。
      (2) IF 入力に誤りがある THEN invalidInput（BR18.1 から BR18.3）。
      (3) IF 開いたときの版の番号が今の版の番号と違う THEN conflict（今の内容と、先の変更の日時）。
      どれでもなければ保存し、版の番号を 1 増やし、最後に変えた日時を now にする。
      同じ版の番号から 2 人が同時に保存しても、通るのは 1 件だけで、もう 1 件は conflict になる。版の番号を確かめることと保存することは、
      間にほかの保存が入らないひとまとまりで行う。守り方は NFR Design で決める
    violation: notFound、invalidInput、conflict のどれか。何も変えない
    source: [NFR4, AC1.1.6, CT3, CT1]

  - id: BR19.1
    statement: 花束名は、前後の空白を除いて 1 文字以上 50 文字までとする
    category: validation
    applies: Bouquet
    trigger: 花束を登録するとき、直すとき
    logic: >
      前後の空白を除く。IF 空 THEN name の required。ELSE IF 51 文字以上 THEN name の tooLong（limit 50）。
      ほかの花束と同じ名前でもよい
    violation: invalidInput。文は「花束名を入力してください」「花束名は 50 文字までです」
    source: [FR1.4, AC1.2.3, CT3, mockups の S6]
  - id: BR19.2
    statement: 価格は、1 以上の整数の税込みの円とする
    category: validation
    applies: Bouquet
    trigger: 花束を登録するとき、直すとき
    logic: IF 空 THEN price の required。ELSE IF 数字だけでできていない、0、扱える整数の上限より大きい THEN price の notPositiveInteger
    violation: invalidInput。文は「価格は 1 以上の整数で入力してください」
    source: [FR1.4, AC1.2.3, NFR14]
  - id: BR19.3
    statement: 構成は、今ある花材を 1 回ずつ、1 本以上で 1 行以上入れる
    category: validation
    applies: [Bouquet, RecipeLine]
    trigger: 花束を登録するとき、直すとき
    logic: >
      IF 行が 1 つもない THEN recipe の emptyRecipe。行ごとに、IF 花材が空 THEN その行の materialId の required、
      IF 本数が空 THEN その行の quantity の required、ELSE IF 本数が 1 以上の整数でない THEN その行の quantity の notPositiveInteger。
      IF 同じ花材が前の行にもある THEN 2 回目以降の行の materialId の duplicateMaterial。
      IF 選んだ花材が今ない THEN その行の materialId の unknownMaterial。U1 の BR1.4 の故障の知らせに置き換わる
    violation: invalidInput。文は「花材を 1 つ以上入れてください」「本数は 1 以上の整数で入力してください」「「バラ（赤）」が 2 回入っています。1 つにまとめてください」。unknownMaterial は BR22.2
    source: [FR1.3, FR1.4, AC1.2.2, AC1.2.3, CT3]
  - id: BR19.4
    statement: 花束を直しても、すでに受けた受注は変わらず、次の注文から新しい内容になる
    category: constraint
    applies: Bouquet
    trigger: 花束の名前、価格、構成を直して保存したとき
    logic: >
      受注は、注文時の花束名、価格、花材の本数を写して持つ（U1 の BR4 のまとまり）ので、ProductCatalog は受注に何も頼まない。
      直したあとの注文の確定は、今の内容で確かめる。入力の途中だった得意先には、確定のときに違いを示す（CT4 の quoteChanged、U4）
    violation: なし
    source: [FR1.7, AC1.3.1, CT4]
  - id: BR19.5
    statement: 花束を直すときは、開いたあとに先の変更や削除がなかったかを確かめる
    category: constraint
    applies: Bouquet
    trigger: 花束を直して保存するとき
    logic: >
      BR18.6 と同じ順に、notFound、invalidInput（BR19.1 から BR19.3、BR20.1、BR20.3）、conflict を確かめる。
      どれでもなければ、写真を含めて保存し、版の番号を 1 増やし、最後に変えた日時を now にする。
      BR18.6 と同じく、同じ版の番号からの同時の保存は 1 件だけ通る
    violation: notFound、invalidInput、conflict のどれか。何も変えない
    source: [NFR4, AC1.3.5, CT3]
  - id: BR19.6
    statement: 「出さない」の花束は、得意先には示さず、スタッフと受注には残す
    category: authorization
    applies: Bouquet
    trigger: 商品一覧、写真、スタッフの花束の一覧、受注を示すとき
    logic: >
      IF listed が「いいえ」 THEN 商品一覧に入れず、得意先用の画面にその写真も返さない（BR20.7）。
      スタッフの花束の一覧には「出さない」の印を付けて残す。受注の花束名は注文時の値のまま示す
    violation: なし
    source: [FR1.3, FR2.1, AC1.3.2, U1 の BR2.2]

  - id: BR20.1
    statement: 写真は、JPEG、PNG、WebP の、5,000,000 バイトまでの、受け取る側で読めると確かめられたものだけを受け付ける
    category: validation
    applies: BouquetPhoto
    trigger: 写真を選んだときと、花束を保存するとき
    logic: >
      次の順に確かめ、見つかった誤りをすべて返す。
      (1) 形式は、ファイルの名前ではなく、中身の先頭の印で決める。IF 印が JPEG、PNG、WebP のどれでもない THEN photo の photoFormat。
      (2) IF 5,000,000 バイトより大きい THEN photo の photoTooLarge。5,000,000 バイトちょうどは受け付ける。(1) と (2) が両方なら両方を返す。
      (3) (1) と (2) が通ったときだけ、形式ごとに次の深さで読めるかを確かめる。通らなければ photo の photoUnreadable。
      JPEG と PNG は、先に頭の部分から幅と高さを読み、幅と高さがそれぞれ 1 以上で、幅と高さを掛けた画素数が上限以下であることを確かめる（Q8）。
      上限は、プログレッシブの JPEG（頭の部分の区切りが SOF2、SOF6、SOF10、SOF14 のもの）が 10,000,000、それ以外が 50,000,000 とする（2026-12-23 依頼者の指示）。
      画素数が上限を超えれば、読み解かずに photo の photoTooLarge（limit にその上限の値）を返す。上限までなら、JDK の標準の機能で画像の全体を読み解き、
      途中で切れている、壊れているなどで読み解けなければ photoUnreadable とする。読み解く途中で警告が出たもの（途中で切れた JPEG で、例外を出さずに一部の画像を返すときなど）も、読めないとして photoUnreadable にする。PNG は、区切りの確かめの値（CRC）も確かめ、合わなければ photoUnreadable にする（U3 の NFR Requirements の Q6）。
      WebP は、新しい道具を足さずに確かめられる範囲として、ファイルの組み立てを確かめる。先頭の RIFF の長さがファイルの大きさと合う、
      中の区切り（VP8、VP8L、VP8X とその後の区切り）の長さがファイルの終わりを超えない、幅と高さが 1 以上で読める、画素数が 50,000,000 以下である。
      合わなければ photoUnreadable（画素数だけが超えるときは photoTooLarge）とする。WebP の画素の中身が壊れていても組み立てが合っていれば、受け取る側では見つけられない。
      そのときは、画面の確かめ（BR20.2）で見つかる。直接送られたものは、商品一覧で写真が示されず、写真の代わりの文が示される
    violation: invalidInput。文は BR22.7
    source: [FR1.5, R-01, AC1.2.7, AC1.2.8, CT3, NFR7, Q8]
  - id: BR20.2
    statement: 使えない写真を選んだまま保存しても、花束は保存しない
    category: validation
    applies: [BouquetPhoto, PendingPhoto]
    trigger: 写真を選んだとき、花束を保存するとき
    logic: >
      写真を選ぶと、画面がその場で形式と大きさを確かめ、ブラウザーで画像として読めるかも確かめて、使えなければすぐに理由を示す。
      そのうえで、使えるかどうかに関わらず、選んだ写真を受け取る側に送る（BR20.8）。受け取る側は ProductCatalog の checkPhoto で BR20.1 を確かめ、
      結果と一緒に、選んだ写真として預かる（BR20.5）。5,000,000 バイトを超えるファイルは、先頭の 5,000,001 バイトだけを送る。超えたことを知るにはそれで足りるため。
      「保存する」を押したとき、選んだ写真が使えなくても、写真の扱いを「取り替える」として、その中身を ProductCatalog の registerBouquet か updateBouquet に渡す。
      ProductCatalog は BR20.1 をもう一度確かめ、写真の誤りを、ほかの欄の誤りと一緒に invalidInput で返し、何も保存しない（BR18.4）。
      写真なしで保存したいときは、「選んだ写真を取り消す」か「写真を除く」を押す（BR20.4）。
      保存されないので、すでに登録した写真は変わらない
    violation: invalidInput（BR20.1）。花束は保存しない
      画面の確かめだけが読めないと判断したとき（組み立ては合うが画素の中身が壊れた WebP など）も、保存を止める。
      画面は、その写真を送るときに「画面で読めなかった」の印を頭に付ける。スタッフ用の画面の側は、印のある写真を使えない写真として預かり（PendingPhoto の screenUnreadable）、
      受け取る側の確かめが ok でも、答えの写真の欄に photoUnreadable の理由を示す。そのため、答えで写真の欄が入れ替わっても理由は消えない。
      保存のときは、写真の扱いを「取り替える」とし、中身と一緒に screenUnreadable を ProductCatalog に渡す。ProductCatalog は、screenUnreadable があれば BR20.1 の結果に関わらず
      photo の photoUnreadable を、ほかの欄の誤りと一緒に返し、何も保存しない。印は確かめを厳しくする向きにしか働かないので、画面を通さずに送られたときの守りは BR20.1 のままとする
    source: [AC1.2.8, NFR7, interaction-spec の「写真を選ぶ」, Q1]
  - id: BR20.3
    statement: 写真を付けるときは、100 文字までの説明の文を必須にする
    category: validation
    applies: Bouquet
    trigger: 写真のある花束を保存するとき
    logic: >
      前後の空白を除く。IF 写真があり、説明が空 THEN photo.description の required。
      ELSE IF 101 文字以上 THEN photo.description の tooLong（limit 100）。
      写真がないときは、説明の欄を示さず、送られても保存しない
    violation: invalidInput。文は「写真の説明を入力してください」「写真の説明は 100 文字までです」
    source: [FR1.5, AC1.2.4, mockups の確認事項, Q6]
  - id: BR20.4
    statement: 写真は、そのまま残す、取り替える、除くのどれかで直し、写真の選択と「写真を除く」は後の操作が勝つ
    category: policy
    applies: BouquetPhoto
    trigger: 花束を保存するとき
    logic: >
      画面は、写真の欄の最後の操作だけを覚え、保存のときに写真の扱いを 1 つ送る。
      IF 何もしていない、または「選んだ写真を取り消す」を押した THEN そのまま（keep）。登録済みの写真と説明は変えない。説明だけは直せる。新しい花束では写真なしになる。
      IF 最後の操作が写真を選ぶ THEN 取り替える（replace）。預かった写真の中身を渡す。前に「写真を除く」を押していても、選んだ写真が勝つ。
      IF 最後の操作が「写真を除く」 THEN 除く（remove）。写真と説明を両方なくす。前に写真を選んでいても除くが勝ち、預かった写真は捨てる。
      写真を選んだ時点で、画面は前の預かりの番号を手放し、新しい写真の答えが届くまで番号を持たない。
      答えが届かなければ、写真の欄は「写真を受け取れませんでした。もう一度選んでください」を示し、番号を持たないまま「取り替える」のままにする。
      そのまま保存すると、BR20.5 の預かりがないときと同じく、花束は保存されない。前の写真で保存されることはない。
      写真の変更も、版の番号を 1 増やす
    violation: なし
    source: [FR1.5, CT3 の PhotoInput, mockups の S6]
  - id: BR20.5
    statement: 選んだ写真は、ログイン中の状態ごとに 1 枚だけ預かり、使わなくなったら捨てる
    category: policy
    applies: PendingPhoto
    trigger: 写真を受け取ったとき、花束を保存したとき、ログインとログアウトのとき
    logic: >
      受け取った写真を、確かめの結果と一緒に、ログイン中の状態に結び付けて預かり、推測できない番号を画面に返す。使えない写真も、保存のときの誤りのために預かる（BR20.2）。
      次のときに、受け取る側が捨てる。同じログイン中の状態で新しく預けたとき（前の 1 枚）。花束を保存できたとき。
      ログアウトしたとき。同じスタッフがログインし直したとき（PendingPhoto の staffId で、そのスタッフの前のログイン中の状態の分をすべて）。
      「やめる」「選んだ写真を取り消す」「写真を除く」「保存せずに移る」「今の内容を読み込む」では、画面が預かりの番号を手放すだけで、捨てることを伝える送り先は足さない。
      手放した写真は、使われないまま、次に預けたとき、ログアウト、ログインし直し、期限切れの掃除のどれかで捨てられる。だれかが写真を預けるたびに、30 分操作がなくログイン中でなくなった状態の分と、
      受け取ってから 30 分を過ぎた分を探して捨てる。アプリを起動し直したとき。
      こうして、預かる写真は、ログイン中の状態の数より多くならない。
      IF 花束の保存で送られた番号の写真がない、またはほかのログイン中の状態のもの THEN スタッフ用の画面の側は、写真の扱いを「取り替える」とし、中身なしで ProductCatalog に渡す。
      ProductCatalog は、ほかの欄の誤りと一緒に photo の required を返し、何も保存しない（CT3 の「bytes は replace のとき必須」）。画面は、写真の欄の誤りを BR22.2 の預かりの文で示す
    violation: invalidInput。花束を保存しない
    source: [Q1, AC1.2.3, BR18.4, NFR5]
  - id: BR20.6
    statement: 1 回に送れる量を広げるのは、写真を預けるアドレスだけとする
    category: constraint
    applies: スタッフ用の画面の入り口
    trigger: 画面から値が届いたとき
    logic: >
      写真を預けるアドレスは、5,102,400 バイト（写真の 5,000,000 バイトに、U1 の 100 KB を足した量）まで受け付ける。
      花束の保存を含むほかのアドレスは、U1 の SD4 のまま 100 KB まで。どちらも、超えるか長さが示されていなければ、中身を読む前に断る。
      画面は 5,000,001 バイトまでしか送らないので（BR20.2）、断るのは、画面を通さずに送られたときだけになる。
      写真を預けるアドレスも、スタッフ用の入り口を通り、ログインしていなければ使えない
    violation: 断る。画面は BR22.7 の大きさの文を示し、前の写真を変えない
    source: [Q1, U1 の SD4, NFR6, NFR7]
  - id: BR20.7
    statement: 商品一覧では、写真があれば説明の文と一緒に示し、なければ写真がないと分かるようにする
    category: policy
    applies: [Bouquet, BouquetPhoto]
    trigger: 得意先が商品一覧を開くとき
    logic: >
      IF 「出す」の花束に写真がある THEN 写真を示し、説明の文を写真の代わりの文として読み上げに渡す。
      ELSE 写真の場所に「写真はありません」と文字で示す。
      得意先用の画面は、商品一覧（listListedBouquets）にある花束の写真だけを読む。「出さない」の花束や、ない花束の写真を求められたら、写真がないときと同じに断る
    violation: なし
    source: [FR1.5, FR2.1, AC1.2.4, AC1.2.5, AC2.1.1, CT2, NFR8]
  - id: BR20.8
    statement: 写真の送り方と示し方は、今の入り口の決まりの上で、同じ場所のアドレスだけを使う
    category: constraint
    applies: [スタッフ用の画面の入り口, 得意先用の画面の入り口]
    trigger: 写真を預けるとき、写真を示すとき
    logic: >
      (1) 預ける：画面の動きのファイルが、選んだファイルの中身だけを本文にして、写真を預けるアドレスに POST で送る。形は、フォームの形でも、複数の部分に分ける形（multipart）でもない、ファイルのバイトそのまま。
      multipart は U1 のとおり無効のまま変えない。操作の確かめの値（CSRF）は、花束の入力の枠のフォームにある値を、決まった名前の頭（ヘッダー）に入れて送る。
      ファイルの名前は、UTF-8 を URL の形に変えて（パーセントの形）、決まった名前の別の頭に入れて送る。アドレス（URL）には載せない。
      名前には個人の情報が入りうるので、操作の記録や故障の記録にも出さず、誤りの文と預かった写真の表示だけに使う。名前は 255 文字までとし、長ければ後ろを切る。
      名前の頭がない、または読めないときは、名前を「選んだファイル」として扱い、確かめは中身で続ける。画面の確かめで読めなかったときは、BR20.2 の印の頭も付ける。
      届いた本文の種類の宣言は使わず、中身で形式を決める（BR20.1）。答えは写真の欄の部分の画面で、預かりの番号、確かめの結果、小さく示す写真のアドレスを含む。
      (2) スタッフに示す：預かった写真のアドレスは、預けたログイン中の状態にだけ返し、ほかの状態や番号のないものは、ないものとして断る。
      登録済みの写真のアドレスは、「出さない」の花束の写真も返す。どちらもスタッフ用の入り口を通る。
      (3) 得意先に示す：得意先用の写真のアドレスを、ログインなしで開けるアドレスの一覧（U1 の SD1）に足す。返すのは BR20.7 の写真だけ。
      (4) どれも同じ場所のアドレスなので、U1 の画面の決まり（img-src は同じ場所だけ）を変えない。ブラウザーの中だけの写真（blob: や data:）は使わない。
      返すときは、形式に合う種類を宣言し、U1 の返事の設定（中身の種類を推測させない、残さない）をそのまま付ける。
      画面の動きのファイルが動かないときは、写真の欄に「写真を付けるには、ブラウザーのスクリプトを有効にしてください」と示し、写真のほかの登録と変更はそのまま使える
    violation: 断る。預かりの番号がないときは BR20.5
    source: [Q1, Q9, U1 の SD1, U1 の SD3, U1 の SD4, U1 の SD5, NFR7, NFR10]

  - id: BR21.1
    statement: 花材は、花束、受注、在庫、入荷予定のどれにも使われていないときだけ消せる
    category: constraint
    applies: Material
    trigger: 花材を消せるかを確かめるとき、消すとき
    logic: >
      次をすべて確かめ、1 つでも当てはまれば inUse とし、4 つの値をすべて返す。
      (1) 花束の構成に入っている（「出さない」の花束を含む）。(2) 受注の注文時の構成に入っている（取り消した受注と過去の受注を含む）。
      (3) 在庫の本数の合計が 1 本以上。(4) 入荷予定の本数の合計が 1 本以上（日を過ぎた予定を含む）。
      どれにも当てはまらなければ removable。在庫が 0 本と入力されているだけなら消せる
    violation: inUse（使っている花束の名前、受注の件数、在庫と入荷予定の本数）
    source: [FR1.6, AC1.1.4, AC1.1.5, AC1.1.7, R-04, CT3]
  - id: BR21.2
    statement: 花束は、受注が 1 件もないときだけ消せる
    category: constraint
    applies: Bouquet
    trigger: 花束を消せるかを確かめるとき、消すとき
    logic: IF その花束の受注が 1 件以上（取り消した受注と過去の受注を含む） THEN inUse（受注の件数）。ELSE removable
    violation: inUse。画面は「出さない」にできることを示す（BR22.1）
    source: [FR1.6, AC1.3.3, AC1.3.4, CT3]
  - id: BR21.3
    statement: 消せるかは、確認の窓の前に確かめ、「はい、消す」のときにもう一度確かめる
    category: policy
    applies: [Material, Bouquet]
    trigger: 「消す」と「はい、消す」を押したとき
    logic: >
      「消す」を押すと、CatalogRemoval の確かめるだけの操作（CT3 の checkMaterialRemoval、checkBouquetRemoval）を呼ぶ。
      IF inUse THEN 窓を開かずに理由を示す。IF notFound THEN BR22.2。IF removable THEN 確認の窓を開く。
      「はい、消す」では、消す操作（removeMaterial、removeBouquet）が BR21.1 か BR21.2 をもう一度確かめてから消す。
      窓を開いている間に使われるようになっていれば、消さずに inUse を返す
    violation: inUse か notFound。何も消さない
    source: [interaction-spec の「確認の窓」, Q3, CT3]
  - id: BR21.4
    statement: 確かめと削除は、ひとまとまりで行い、同じ花材か花束を指す操作とは 1 つずつ順に行う
    category: constraint
    applies: [Material, Bouquet]
    trigger: 花材か花束を消すとき
    logic: >
      消す操作は、確かめ、在庫と入荷予定の片づけ、写真を含む削除を、すべて成功するか何も変わらないかのひとまとまりで行う。
      同じ花材か花束を指す次の操作とは、その花材か花束ごとに 1 つずつ順に行う。
      花材を指す操作は、花材の変更（updateMaterial）、花束の登録と変更（直す前と直したあとの構成のすべての花材）、
      在庫と入荷予定の保存、「入荷した」、注文の確定（花束と、その花束の今の構成のすべての花材）。花束を指す操作は、花束の変更と、注文の確定。
      注文の確定が構成の花材も押さえるのは、次の 3 つが重なっても、消えた花材を指す受注を作らないため。
      花束の構成から花材 X を外す保存、外す前の構成を読んだ注文の確定、花材 X の削除。花束の保存と注文の確定は同じ花束と花材 X を押さえるので、
      どちらかが先に終わる。注文が先なら、受注に花材 X が入り、削除は受注を見つけて inUse を返す。花束の保存が先なら、注文は今の構成で確かめ直し、違えば quoteChanged を返す（CT4）。
      IF 削除が先に終わった THEN 後の操作は、花材の変更と花束の変更なら notFound、花束の保存の構成なら unknownMaterial、在庫と入荷予定なら materialNotFound、注文なら notOrderable を返す。
      IF 後の操作が先に終わった THEN 削除は、その結果を見て BR21.1 か BR21.2 を確かめ、使われていれば inUse を返す。
      ほかの花材や花束の操作は待たせない。押さえる順番（花束、花材の番号の順、在庫、入荷予定、注文の番号の行）と待つ時間は NFR Design で決める
    violation: なし
    source: [CT3, CT1, Q4, U1 の LC4, U2 の LC8]
  - id: BR21.5
    statement: 花材を消すときは、0 本の在庫の記録と 0 本の入荷予定の行も一緒に消す
    category: policy
    applies: Material
    trigger: 花材を消すとき
    logic: >
      CatalogRemoval が Inventory の片づけ（CT7 の clearMaterial）を頼む。Inventory は、在庫、入荷予定の順に押さえる（U2 の LC8）。
      IF clearMaterial が stillRemaining を返した THEN 花材を消さず、inUse を返す。ELSE 花材を消す
    violation: inUse
    source: [CT3, CT7, R-04, AC1.1.7]
  - id: BR21.6
    statement: 削除は CatalogRemoval だけが行い、元に戻せない
    category: authorization
    applies: [Material, Bouquet]
    trigger: 花材か花束を消すとき
    logic: >
      ProductCatalog は、CatalogRemoval から頼まれたときだけ消す。画面が ProductCatalog に直接消させる道は作らない。
      消すと、花束の写真も一緒に消える。元に戻す操作は作らず、確認の窓で「消すと、元に戻せません」と示す
    violation: なし
    source: [components の CatalogRemoval, CT3, interaction-spec の「確認の窓」]

  - id: BR22.1
    statement: 誤りと断った理由は、欄のそばと入力の枠の先頭に、直し方と一緒に示す
    category: policy
    applies: [S5, S6]
    trigger: invalidInput か inUse が返ったとき
    logic: >
      invalidInput は、U1 の誤りの一覧と同じ形で、欄の下と枠の先頭に示す。構成の誤りは行と結び付ける。
      花材の inUse は「バラ（赤）は消せません」と、使っている花束の名前、受注の件数、在庫と入荷予定の本数を示す。0 のものは示さない。
      花束の inUse は「春のバラの花束は、受注があるため消せません。商品一覧に「出さない」にできます」と示す
    violation: なし
    source: [mockups の S5 と S6, AC1.1.5, AC1.3.3, NFR9, NFR11]
  - id: BR22.2
    statement: 消された花材や花束、切れた預かりを指したときは、何が起きたかと次にすることを示す
    category: policy
    applies: [S4, S5, S6]
    trigger: notFound、materialNotFound、unknownMaterial が返ったとき、預かった写真がないとき
    logic: >
      花材は「この花材は、ほかの人が消しました」に、S4 と S5 では「一覧から選び直してください」、S6 の構成の行では「別の花材を選んでください」を続ける。
      花束は「この花束は、ほかの人が消しました。一覧から選び直してください」。S4 と S5 と S6 の画面全体の notFound では、一覧に戻る。
      預かった写真がないときは、写真の欄の誤りとして「写真の預かりが切れました。写真をもう一度選んでください」を、ほかの欄の誤りと一緒に示す（BR20.5）。U1 の「花材が見つかりません。選び直してください」に置き換わる
    violation: なし
    source: [Q5, interaction-spec の「同時の変更の知らせ」, U2 の W11]
  - id: BR22.3
    statement: 先に変更があったときは、今の内容と自分の入力を並べて示し、どちらにするかを選ばせる
    category: policy
    applies: [S5, S6]
    trigger: conflict が返ったとき
    logic: >
      U2 の BR12.2 と同じく、「保存していません」、先に直された日時、今の内容、自分の入力を並べて示す。
      花束では、写真を、今の写真と自分が選んだ写真の両方を小さく示す。
      「今の内容を読み込む」は自分の入力を捨てて今の内容と版の番号を欄に入れる。「自分の入力で保存し直す」は今の版の番号で保存し直し、預かった写真もそのまま使う
    violation: なし
    source: [NFR4, AC1.1.6, AC1.3.5, interaction-spec の「同時の変更の知らせ」, U2 の BR12.2]
  - id: BR22.4
    statement: 保存していない入力があるときは、枠を閉じる前と画面を移る前に確かめる
    category: policy
    applies: [S5, S6]
    trigger: 別の花材か花束の「直す」、「足す」、画面の中のリンク、ログアウトを押したとき
    logic: >
      U2 の BR13.3 と同じ確かめを使う。IF 欄が開いたときと違う、または写真を選んだ THEN 確認の窓を出す。
      「この画面に残る」なら何も変えず、「保存せずに移る」なら入力と預かった写真を捨てて移る。欄を直してから元に戻したときは、違うと数えない
    violation: なし
    source: [interaction-spec の「共通の動き」, U2 の BR13.3, NFR12.6]
  - id: BR22.5
    statement: 花材がないときは、先に花材を登録するように示し、花材の画面に進める
    category: policy
    applies: [S5, S6]
    trigger: 花材が 1 つもないときに S5 か S6 を開いたとき
    logic: >
      S6 では「先に花材を登録してください」と、S5 へ進む操作を示し、花束を足す操作は示さない。
      S5 では「花材がまだありません。最初の花材を足してください」と示す
    violation: なし
    source: [AC1.2.6, mockups の S5 と S6]
  - id: BR22.6
    statement: 保存と削除の結果は、枠か一覧の先頭に文字で示し、操作の場所を移す
    category: policy
    applies: [S5, S6]
    trigger: saved か removed が返ったとき
    logic: >
      保存したら、一覧に戻して「保存しました」と示す。消したら「「バラ（赤）」を消しました」と示し、操作の場所を一覧の見出しに移す。
      品質維持日数の欄のそばには「入荷した日の翌日を 1 日目と数えます。直すと、すでに入荷した分も新しい日数で計算し直します」と示す
    violation: なし
    source: [interaction-spec の「共通の動き」と「確認の窓」, mockups の S5, FR1.8]
  - id: BR22.7
    statement: 写真を受け付けない理由には、いつも、使える形式と大きさを添える
    category: policy
    applies: S6
    trigger: 写真の欄を示すとき、写真の誤りを示すとき
    logic: >
      写真の欄のそばに、いつも「JPEG、PNG、WebP のどれかで、5 MB までの写真を選べます」と示す。
      写真の誤りは、mockups の S6 の文に、この案内を続けて 1 つの誤りとして示す。誤りの一覧の項目にも、同じ文を載せる。
      photoFormat は「「hanataba.pdf」は写真として使えません。JPEG、PNG、WebP のどれかを選んでください」に「5 MB までの写真を選べます」を続ける。
      photoTooLarge は「写真は 5 MB までです」に「JPEG、PNG、WebP のどれかを選べます」を続ける。画素数の上限を超えたとき（limit があるとき）は
      「写真の画素数が多すぎます。5,000 万画素までの写真を選んでください」に、同じ案内を続ける。limit が 10,000,000 のとき（プログレッシブの JPEG）は、
      「写真の画素数が多すぎます。プログレッシブの JPEG は、1,000 万画素までの写真を選んでください」に、同じ案内を続ける。
      photoUnreadable は「この写真は読み込めません。別の写真を選んでください」に「JPEG、PNG、WebP のどれかで、5 MB までの写真を選べます」を続ける。
      mockups の文は変えず、後ろに足すだけにする
    violation: なし
    source: [AC1.2.8, R-01, mockups の S6, Q8]
```

## まとめ

| まとまり | 決まり | 主な内容 |
| :--- | :--- | :--- |
| 花材 | BR18.1 から BR18.6 | 名前の 50 文字、重なり、品質維持日数、誤りをすべて返す、日数の変更の反映、先の変更 |
| 花束 | BR19.1 から BR19.6 | 名前、価格、構成、受注は変わらない、先の変更、「出さない」 |
| 写真 | BR20.1 から BR20.8 | 形式ごとの読める深さと画素数、使えない写真では保存しない、説明、後の操作が勝つ直し方、預かりと捨てるきっかけ、送れる量、商品一覧、送り方と示すアドレス |
| 削除 | BR21.1 から BR21.6 | 消せる条件、窓の前の確かめ、ひとまとまりと順番（注文は構成の花材も押さえる）、在庫の片づけ、CatalogRemoval だけ |
| 画面 | BR22.1 から BR22.7 | 誤りと理由、消されていたとき、先の変更、保存していない入力、花材がないとき、結果の示し方、写真の理由に形式と大きさを添える |
