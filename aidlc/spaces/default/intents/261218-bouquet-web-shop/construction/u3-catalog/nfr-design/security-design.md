# 安全の設計：U3 花材と花束

[安全の要件](../nfr-requirements/security-requirements.md)（security-requirements）をどう満たすかを決めます。

- 技術は [tech-stack-decisions.md](../nfr-requirements/tech-stack-decisions.md)（tech-stack-decisions）、手順は[機能の設計](../functional-design/functional-spec.md)（functional-spec）にあります。
- 答えの形は[受け渡し](../../../inception/contract-design/contract-summary.md)（contract-summary）の CT2 と CT3 にあります。
- 質問の答えは[質問のファイル](nfr-design-questions.md)にあります。
- 同時の保存の守り方（NFR4.6、NFR4.7）は、[reliability-design.md](reliability-design.md) の RD23 と RD26 にあります。
- [U1 の SD1 から SD7](../../u1-walking-skeleton/nfr-design/security-design.md) から [U6 の SD12 から SD15](../../u6-projection/nfr-design/security-design.md) までは、そのまま続きます。番号はその続きです。

2026-12-23 依頼者の指示で変更：測った値 プログレッシブの JPEG 5,000 万画素 173.5 MB、1,200 万画素 61.4 MB、2,000 万画素 80.5 MB。SD19 の JPEG の確かめに、プログレッシブの JPEG の画素数の上限 1,200 万画素を足した。

2026-12-25 Build and Test の戻し（NFR2.9）で変更：1 枚あたりのメモリーが全体の測りで 64.8 MB になり、64 MB の基準を超えた（同じ試験だけの再実行は 55.2 MB、余裕は 3 MB ほどしかなかった）ため、プログレッシブの JPEG の画素数の上限を 1,200 万画素から 1,000 万画素に下げた。基準の 64 MB、5 MB、ふつうの JPEG・PNG・WebP の 5,000 万画素は変えていない。2026-12-23 の記録（案 A、測った値）は、そのときの決定として残す。

## SD16 写真の 4 つのアドレス（NFR7.15）

| アドレス | 方法 | 入り口 | 返すもの |
| :--- | :--- | :--- | :--- |
| `/staff/bouquets/photo` | POST | スタッフ用（SD1）。操作の確かめの値が要る | 写真の欄の部分の画面 |
| `/staff/bouquets/photo/{預かりの番号}` | GET | スタッフ用 | 預けたログイン中の状態の、使える写真だけ |
| `/staff/bouquets/{花束の番号}/photo` | GET | スタッフ用 | 登録済みの写真。「出さない」の花束も返す |
| `/bouquets/{花束の番号}/photo` | GET | ログインなし | 商品一覧（`listListedBouquets`）にある花束の写真だけ |

- アドレスの名前は Code Generation で変えてもよいものとし、`StaffAddresses` と `StorefrontAddresses` の定数に置きます
- 得意先用のアドレスの形（`/bouquets/*/photo`）を、`StorefrontAddresses.ALL` に足します。ログインなしで開けるアドレスの一覧（`PublicAddresses`）は、これを読むだけなので、ほかの場所を変えずに済みます
- 預かりの番号が、ほかのログイン中の状態のものか、ないか、捨てたものなら、ないものとして断ります（404）。番号の正しくない形も、同じに断ります。どれも誤りの画面ではなく、空の返事にします。画面は写真の代わりの文を示します
- 得意先用のアドレスは、その花束が今の商品一覧にあることを確かめてから写真を読みます。なければ、写真がないときと同じに断ります

## SD17 送れる量を、写真を預けるアドレスだけ広げる（NFR7.14）

- `RequestSizeFilter` に、アドレスごとの上限を持たせます。写真を預けるアドレス（POST）だけが 5,102,400 バイト、ほかはすべて今の 100 KB です
- 長さが示されていない送り方は、どのアドレスでも、今のとおり中身を読む前に断ります
- 本文は、上限の 5,000,001 バイトまでしか読みません。それより長く届いても読み進めません

## SD18 写真を預けるときの送り方と、操作の確かめの値（NFR7.16）

```text
POST /staff/bouquets/photo
Content-Type: application/octet-stream
X-XSRF-TOKEN: <花束の入力の枠のフォームにある確かめの値>
X-Photo-Name: <ファイルの名前を encodeURIComponent した値>
X-Photo-Screen-Unreadable: 1        // 画面で読めなかったときだけ
<ファイルのバイトそのまま。最大 5,000,001 バイト>
```

- 操作の確かめの値は、U1 の仕組み（`CookieCsrfTokenRepository` と `XorCsrfTokenRequestAttributeHandler`）が、頭の `X-XSRF-TOKEN` から読みます。その仕組みが決めている頭の名前なので、入り口の設定は変えません。値はフォームの隠れた欄の値を使い、クッキーの値は使いません
- multipart は無効のままです（U1 の `spring.servlet.multipart.enabled=false`）。フォームの形の受け取りも使いません
- 届いた本文の種類の宣言は見ません。形式は中身で決めます（SD19）
- 花材と花束の保存と削除は、U1 と同じフォームの送り方で、確かめの値を欄で送ります

## SD19 写真の確かめ（NFR7.13、NFR7.18）

確かめは `productcatalog` の `domain` に、形式ごとに分けて置きます（NFR12.10）。順番は [PD14](performance-design.md) です。

| 形式 | 確かめ | 読めないとするとき |
| :--- | :--- | :--- |
| JPEG | 頭の部分の区切りでプログレッシブかを見分け、画素数を上限（プログレッシブは 1,000 万画素、それ以外は 5,000 万画素）と比べる。標準の部品で、間引いて全体を読み解く（[SC8](scalability-design.md)） | 例外が出た。読み解く途中で警告が出た（警告を受け取る仕組みで知る）。幅か高さが 0 |
| PNG | 区切りを先頭から順にたどり、`java.util.zip.CRC32` で各区切りの CRC を比べる。終わりの区切りまでたどれたら、標準の部品で間引いて全体を読み解く | CRC が合わない。区切りの長さがファイルの終わりを超える。終わりの区切りがない。読み解きで例外か警告が出た |
| WebP | RIFF の長さとファイルの大きさを比べ、中の区切り（VP8、VP8L、VP8X とその後）を順にたどって、長さと幅と高さを読む | 長さが合わない。区切りがファイルの終わりを超える。幅か高さが 0 |

- 画面で読めなかった印（`X-Photo-Screen-Unreadable`）があれば、預かった写真の `screenUnreadable` を真にします。保存のときは `PhotoInput` の `screenUnreadable` として渡し、ProductCatalog が `photoUnreadable` を返します（BR20.2）
- 価格、本数、日数、版の番号は、文字の並びとして受け取り、決まりのコードで数にします。形に合わなければ欄の誤りにし、故障にしません（U1 の BR1.4 を BR18.3、BR19.2、BR19.3 で置き換えたとおり）
- 試験の写真は、試験の中で、標準の部品で色と図形から作り、そのバイトを切ったり書き換えたりして、壊れた写真を作ります（NFR8.6）

## SD20 写真を返すときの設定（NFR7.17）

- 返すときの種類は、保存した形式から決めます（`image/jpeg`、`image/png`、`image/webp`）
- U1 の返事の設定（`X-Content-Type-Options: nosniff`、`Cache-Control: no-store`、画面の決まりの `img-src 'self'`）は、`EntryFilter` がすべての返事に付けるので、そのまま付きます。画面の決まりは変えません
- 写真をブラウザーで確かめるときは、ファイルから直接 `createImageBitmap` で読みます。アドレス（`blob:` や `data:`）を作らないので、画面の決まりに当たりません
- 花材名、花束名、写真の説明、ファイルの名前は、Thymeleaf の文字として書き出す書き方（`th:text`）だけで示します

## SD21 ファイルの名前（NFR8.5）

- 頭の `X-Photo-Name` を、UTF-8 として、パーセントの形から戻します。戻せないか、頭がなければ「選んだファイル」とします。長ければ 255 文字で切ります
- 名前は預かった写真と一緒にメモリーの中だけに持ち、誤りの文と小さな写真の説明にだけ使います。保存先にも、記録にも、アドレスにも出しません
- 記録の書き方（[OD6](observability-design.md)）は、名前を受け取る引数を持たない形にし、書けないようにします

## SD22 架空の写真（NFR8.6）

作り直しのデータと試験の写真は、コードで色と図形から作ります。実在の人や店の写真のファイルを、リポジトリに置きません。試験では、作り直しのデータの写真がコードで作られたものであることを確かめます。

## 危険と守りの対応

| 危険 | 守り |
| :--- | :--- |
| 大きなファイルや、画素数の多い小さなファイルで、メモリーを使い切らせる | SD17、PD14、SC7、SC8 |
| 写真の形をした HTML やスクリプト | SD19、SD20 |
| 別のサイトからの写真の預けと削除 | SD18 |
| ほかの人の預かりや、「出さない」の花束の写真を見る | SD16 |
| ファイルの名前から人の情報が残る | SD21 |
