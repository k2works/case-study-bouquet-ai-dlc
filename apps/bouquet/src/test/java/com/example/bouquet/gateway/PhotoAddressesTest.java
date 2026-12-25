package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.PhotoInput;
import com.example.bouquet.storefrontui.StorefrontAddresses;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.Socket;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("写真を預けるアドレスと、写真を示す 3 つのアドレス（SD16 から SD21）")
class PhotoAddressesTest extends EntryTestApp {

  private static final String UPLOAD = "/staff/bouquets/photos";
  private static final String ADD_BOUQUET = "/staff/bouquets?add";
  private static final int UPLOAD_LIMIT = 5_102_400;
  private static final Pattern PENDING_ID =
      Pattern.compile("name=\"pendingPhotoId\" value=\"([0-9a-f]{32})\"");

  private EntryClient client;
  private String csrf;

  @BeforeEach
  void logIn() {
    client = loggedIn();
    csrf = client.csrf(ADD_BOUQUET);
  }

  private EntryClient loggedIn() {
    String loginName = "photo-" + UUID.randomUUID();
    EntryClient staff = newClient();
    staff.login(loginName, registerStaff(loginName));
    return staff;
  }

  private HttpResponse<String> upload(byte[] photo, String... headers) {
    String[] all = new String[headers.length + 2];
    all[0] = "X-XSRF-TOKEN";
    all[1] = csrf;
    System.arraycopy(headers, 0, all, 2, headers.length);
    return client.postBytes(UPLOAD, photo, all);
  }

  private static String pendingId(HttpResponse<String> answer) {
    Matcher found = PENDING_ID.matcher(answer.body());
    assertThat(found.find()).as("預かりの番号").isTrue();
    return found.group(1);
  }

  private String bouquetWithPhoto(boolean listed) {
    String materialId = registerMaterial("写真の花材 " + UUID.randomUUID().toString().substring(0, 8));
    BouquetInput input =
        new BouquetInput(
            "写真の花束 " + UUID.randomUUID().toString().substring(0, 8),
            "5500",
            List.of(new BouquetInput.Line(materialId, "3")),
            listed,
            PhotoInput.replace(TestPhotos.jpeg(64, 48), "白い花の写真", false),
            "");
    CatalogSaveResult<BouquetView> saved = catalog.registerBouquet(input);
    assertThat(saved).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
  }

  @Test
  @DisplayName("使える写真を預けると、写真の欄の部分を返し、預かった写真のアドレスで小さく示す")
  void holdsUsablePhoto() {
    HttpResponse<String> answer = upload(TestPhotos.jpeg(64, 48), "X-Photo-Name", "hana.jpg");

    assertThat(answer.statusCode()).isEqualTo(200);
    String pendingId = pendingId(answer);
    assertThat(answer.body())
        .contains("data-photo-field", "src=\"/staff/bouquets/photos/" + pendingId + "\"")
        .contains("width=", "height=");
    HttpResponse<byte[]> photo = client.getBytes(UPLOAD + "/" + pendingId);
    assertThat(photo.statusCode()).isEqualTo(200);
    assertThat(photo.body()).isEqualTo(TestPhotos.jpeg(64, 48));
    assertThat(photo.headers().firstValue("Content-Type")).hasValue("image/jpeg");
    assertThat(photo.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
    assertThat(photo.headers().firstValue("Cache-Control")).hasValue("no-store");
    assertThat(photo.headers().firstValue("Content-Security-Policy").orElseThrow())
        .contains("img-src 'self'");
  }

  @Test
  @DisplayName("使えない写真も預かり、名前を UTF-8 として戻して理由と案内を示す。記録には名前を出さない（BR20.2、BR22.7、SD21）")
  void holdsUnusablePhotoWithReason() {
    HttpResponse<String> answer =
        upload("%PDF-1.7".getBytes(), "X-Photo-Name", "%E8%A6%8B%E6%9C%AC%E3%81%AE%E8%8A%B1.pdf");

    assertThat(answer.statusCode()).isEqualTo(200);
    String pendingId = pendingId(answer);
    assertThat(answer.body())
        .contains("「見本の花.pdf」は写真として使えません。JPEG、PNG、WebP のどれかを選んでください。5 MB までの写真を選べます")
        .doesNotContain("src=\"/staff/bouquets/photos/");
    // 使えない写真は、預かった写真のアドレスからは返さない
    assertThat(client.getBytes(UPLOAD + "/" + pendingId).statusCode()).isEqualTo(404);
    assertThat(log()).doesNotContain("見本の花", "%E8%A6%8B");
  }

  @Test
  @DisplayName("名前の頭がない、読めないときは「選んだファイル」とし、255 文字で切る（BR20.8）")
  void namesFileSafely() {
    assertThat(upload("%PDF".getBytes(), "X-Photo-Name", "%ZZ").body())
        .contains("「選んだファイル」は写真として使えません");
    assertThat(upload("%PDF".getBytes()).body()).contains("「選んだファイル」は写真として使えません");
    String body = upload("%PDF".getBytes(), "X-Photo-Name", "a".repeat(300)).body();
    assertThat(body).contains("「" + "a".repeat(255) + "」").doesNotContain("a".repeat(256));
  }

  @Test
  @DisplayName("画面で読めなかった印があれば、受け取る側で読めても、使えない写真として預かる（BR20.2）")
  void keepsScreenUnreadableMark() {
    HttpResponse<String> answer =
        upload(TestPhotos.jpeg(64, 48), "X-Photo-Name", "hana.jpg", "X-Photo-Unreadable", "true");

    assertThat(answer.body()).contains("この写真は読み込めません。別の写真を選んでください");
    assertThat(client.getBytes(UPLOAD + "/" + pendingId(answer)).statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("写真を預けるアドレスは、頭の確かめの値が合わなければ断る（SD18）")
  void refusesUploadWithoutCsrfHeader() {
    HttpResponse<String> answer =
        client.postBytes(UPLOAD, TestPhotos.jpeg(8, 8), "X-XSRF-TOKEN", "wrong");

    assertThat(answer.statusCode()).isEqualTo(403);
    assertThat(client.postBytes(UPLOAD, TestPhotos.jpeg(8, 8)).statusCode()).isEqualTo(403);
    assertThat(log()).contains("kind=refusedRequest reason=csrfMismatch");
  }

  @Test
  @DisplayName("写真を預けるアドレスだけ 5,102,400 バイトまで受け取り、超えると中身を読む前に断る（SD17、BR20.6）")
  void limitsUploadSize() {
    assertThat(upload(new byte[UPLOAD_LIMIT]).statusCode()).isEqualTo(200);
    // 中身を送る前に、長さだけで断られる
    assertThat(statusForDeclaredLength(UPLOAD_LIMIT + 1)).isEqualTo(413);
    // ほかのアドレスは 100 KB のまま
    assertThat(
            client
                .postBytes("/staff/bouquets", new byte[100 * 1024 + 1], "X-XSRF-TOKEN", csrf)
                .statusCode())
        .isEqualTo(413);
    // 長さを示さない送り方は、写真を預けるアドレスでも断る
    assertThat(
            client
                .postBytesWithoutLength(UPLOAD, TestPhotos.jpeg(8, 8), "X-XSRF-TOKEN", csrf)
                .statusCode())
        .isEqualTo(413);
  }

  /** 長さだけを示して中身を送らずに、答えの番号を読む。 */
  private int statusForDeclaredLength(int length) {
    String cookies =
        client.cookies.entrySet().stream()
            .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
            .collect(Collectors.joining("; "));
    String head =
        "POST "
            + UPLOAD
            + " HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/octet-stream\r\n"
            + "Content-Length: "
            + length
            + "\r\nX-XSRF-TOKEN: "
            + csrf
            + "\r\nCookie: "
            + cookies
            + "\r\nConnection: close\r\n\r\n";
    try (Socket socket = new Socket("127.0.0.1", port)) {
      socket.setSoTimeout(10_000);
      socket.getOutputStream().write(head.getBytes(StandardCharsets.US_ASCII));
      String statusLine =
          new BufferedReader(
                  new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
              .readLine();
      return Integer.parseInt(statusLine.split(" ")[1]);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  @DisplayName("ほかのログイン中の状態の預かり、捨てた預かり、形の正しくない番号は、空の 404 にする")
  void refusesOtherPendingPhotos() {
    String pendingId = pendingId(upload(TestPhotos.jpeg(64, 48)));
    EntryClient other = loggedIn();

    HttpResponse<byte[]> fromOther = other.getBytes(UPLOAD + "/" + pendingId);
    assertThat(fromOther.statusCode()).isEqualTo(404);
    assertThat(fromOther.body()).isEmpty();
    assertThat(client.getBytes(UPLOAD + "/not-an-id").statusCode()).isEqualTo(404);
    assertThat(client.getBytes(UPLOAD + "/" + "0".repeat(32)).statusCode()).isEqualTo(404);

    // 預け直すと、前の 1 枚は捨てる
    upload(TestPhotos.jpeg(32, 24));
    assertThat(client.getBytes(UPLOAD + "/" + pendingId).statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("同じスタッフがほかのブラウザーでログインすると、前のログイン中の状態の預かりを捨てる（SC9）")
  void dropsPendingPhotoWhenSameStaffLogsIn() {
    String loginName = "photo-" + UUID.randomUUID();
    String password = registerStaff(loginName);
    EntryClient first = newClient();
    first.login(loginName, password);
    String firstCsrf = first.csrf(ADD_BOUQUET);
    String pendingId =
        pendingId(first.postBytes(UPLOAD, TestPhotos.jpeg(64, 48), "X-XSRF-TOKEN", firstCsrf));
    assertThat(first.getBytes(UPLOAD + "/" + pendingId).statusCode()).isEqualTo(200);

    newClient().login(loginName, password);

    assertThat(first.getBytes(UPLOAD + "/" + pendingId).statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("登録済みの写真は、スタッフには「出さない」の花束の分も返し、得意先には商品一覧にある花束の分だけを返す（BR20.7、BR20.8）")
  void showsRegisteredPhotos() {
    String listed = bouquetWithPhoto(true);
    String hidden = bouquetWithPhoto(false);

    HttpResponse<byte[]> staffPhoto = client.getBytes("/staff/bouquets/" + hidden + "/photo");
    assertThat(staffPhoto.statusCode()).isEqualTo(200);
    assertThat(staffPhoto.headers().firstValue("Content-Type")).hasValue("image/jpeg");

    EntryClient customer = newClient();
    HttpResponse<byte[]> customerPhoto = customer.getBytes("/bouquets/" + listed + "/photo");
    assertThat(customerPhoto.statusCode()).isEqualTo(200);
    assertThat(customerPhoto.body()).isEqualTo(TestPhotos.jpeg(64, 48));
    assertThat(customerPhoto.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
    assertThat(customer.getBytes("/bouquets/" + hidden + "/photo").statusCode()).isEqualTo(404);
    assertThat(customer.getBytes("/bouquets/no-such-bouquet/photo").statusCode()).isEqualTo(404);
    // スタッフの写真のアドレスは、ログインなしでは開けない
    assertThat(customer.getBytes("/staff/bouquets/" + hidden + "/photo").statusCode())
        .isEqualTo(303);
  }

  @Test
  @DisplayName("得意先用の写真のアドレスの形が、ログインなしで開けるアドレスの一覧にある")
  void listsCustomerPhotoAddress() {
    assertThat(StorefrontAddresses.ALL).contains("/bouquets/{bouquetId}/photo");
  }
}
