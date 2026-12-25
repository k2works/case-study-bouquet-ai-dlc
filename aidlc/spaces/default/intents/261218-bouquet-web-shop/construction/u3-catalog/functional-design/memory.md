<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-23T03:31:44Z — 質問は依頼者の指示（d7787c0d）に従い、7 問すべておすすめの A を選んだ; Summary Confirmation は off なので、質問の文書に要約の確認を置かなかった。U1 から引き継いだ 3 点（100 KB、削除の重なり、消えた花材の文）は Q1、Q4、Q5 で決めた
- 2026-12-23T03:31:44Z — 「消せない花材は窓を開かず理由を示す」（interaction-spec）を、確かめるだけの操作を CatalogRemoval に足すことで満たした; CT3 には消す操作しかなく、窓の前に確かめる道がなかったため。受け渡しへの追加として contract-summary に書いた
- 2026-12-23T03:31:44Z — 直す操作の確かめる順を notFound、invalidInput、conflict とした; U2 の receiveArrival が入力の誤りを版より先に確かめる順と合わせた

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-23T03:31:44Z — 部品の一覧では StaffUI は データを持たないが、保存しない PendingPhoto（預かった写真）を StaffUI に置いた; 今の画面は誤りのときに受け取る側が画面を作り直すため、写真を預からないと AC1.2.3 の「ほかの入力は消えない」を満たせない。業務の決まりは ProductCatalog の checkPhoto に残した
- 2026-12-23T03:31:44Z — traceability.json の reverse に、U1、U2、U6 の決まりへの参照（BR1.1 など）を N/A で載せた; センサーが rules.md の中の他単位の番号を、この単位の決まりとして数えるため
- 2026-12-23T03:43:45Z — 見直し（review-01、NOT-READY）を受けて、使えない写真も預かり、そのまま保存すると花束を保存しないようにした（BR20.2）; 前の設計では使えない写真を預からず、写真なしで保存されて AC1.2.8 に合わなかった

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-23T03:31:44Z — 写真は選んだときに別のアドレスで預かる案を選び、花束の保存と一緒に送る案を退けた; 100 KB を広げるのを写真のアドレスだけにでき、誤りや先の変更でも写真が残る。代わりに、預かりの寿命と 2 つのタブの扱いが増える
- 2026-12-23T03:31:44Z — 受け取る側の WebP の確かめは、幅と高さを形式の決まりから読むところまでとした; JDK の標準は WebP を読めず、すべてを読むには道具を足す必要がある。画面の側はブラウザーで読めるかを確かめる。道具を足すかは NFR Requirements で依頼者に確かめる
- 2026-12-23T03:31:44Z — 写真は業務データと同じ保存先に入れた; 花束と一緒に 1 回で保存でき、作り直しの手順も変わらない。データのファイルは 1 枚 5 MB まで大きくなる
- 2026-12-23T03:43:45Z — 写真はファイルの中身をそのまま本文にして送り、CSRF の値は頭で渡すことにした（Q9）; multipart を有効にする案は U1 の入り口の決まりを 1 か所で戻すことになるため退けた。フォームの形や base64 は 5 MB が上限を超える
- 2026-12-23T03:43:45Z — JPEG と PNG は全体を読み解き、画素数の上限を 5,000 万画素とした（Q8）; 途中で切れた写真を断るには全体を読む必要があり、上限で小さいファイルの大きなメモリの使い方を防ぐ。WebP は組み立ての確かめまでとし、画素の中身の壊れは画面の確かめに任せた。道具は足していない
- 2026-12-23T03:43:45Z — 注文の確定は、花束と今の構成の花材も押さえることにした（BR21.4）; 花束の保存、注文の確定、花材の削除の 3 つが重なっても、消えた花材を指す受注を作らないため。押さえる順番は NFR Design に送った
- 2026-12-23T03:47:33Z — 画面だけが読めないと判断した写真は、印の頭で知らせ、PhotoInput の screenUnreadable で保存を止めることにした（review-02 の R-08）; 預からせない案は、保存のときの誤りとほかの欄の誤りを一緒に返せないため退けた。印は確かめを厳しくする向きにしか働かない
- 2026-12-23T03:47:33Z — 「やめる」などで預かりを捨てると伝える送り先は足さず、次の預け、ログアウト、ログインし直し、期限の掃除に任せた（R-11）; 預かる写真はログイン中の状態ごとに 1 枚までなので、残っても量は増えない

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-23T03:31:44Z — 写真を預けるアドレスの上限 5,102,400 バイトは、U1 の SD4 の 100 KB を広げる決定; 下げる変更ではなく U1 が「U3 で見直す」としていたため、依頼者の指示どおりおすすめで決めた。最終承認で確かめてもらう
- 2026-12-23T03:31:44Z — 削除と同時の操作を 1 つずつ順に行う押さえ方は NFR Design に送った; 注文の確定（U1 の番号の行）と在庫（U2 の LC8）の押さえる順番と、行き詰まりにならない順を決める必要がある
- 2026-12-23T03:43:45Z — 画素数の上限 5,000 万画素と、WebP の画素の中身の壊れを受け取る側で見つけないことは、最終承認で依頼者に確かめてもらう; 全体を読み解く道具を足すかは依頼者の判断になる
- 2026-12-23T03:47:33Z — 画面の確かめで読めなかった写真の保存は止めるが、画面を通さずに送られた画素の壊れた WebP は受け取る側で止められない点は変わらない; 最終承認で依頼者に確かめてもらう
