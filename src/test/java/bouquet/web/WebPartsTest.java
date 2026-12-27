package bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("共通の入口の部品（NFR3.22、NFR3.28、NFR3.29）")
class WebPartsTest {

  /** 決まった値だけを返す要求。ほかの呼び出しは null を返す。 */
  private static HttpServletRequest request(String method, String contentType) {
    var values = new java.util.HashMap<String, Object>();
    values.put("getMethod", method);
    values.put("getContentType", contentType);
    return (HttpServletRequest)
        Proxy.newProxyInstance(
            WebPartsTest.class.getClassLoader(),
            new Class<?>[] {HttpServletRequest.class},
            (proxy, called, arguments) -> values.get(called.getName()));
  }

  @Test
  @DisplayName("S6、S9、得意先の画面には no-referrer、ほかは same-origin")
  void choosesReferrerPolicyByPath() {
    assertThat(SecurityHeaders.referrerPolicyOf("/shop/login")).isEqualTo("no-referrer");
    assertThat(SecurityHeaders.referrerPolicyOf("/shop")).isEqualTo("no-referrer");
    assertThat(SecurityHeaders.referrerPolicyOf("/orders")).isEqualTo("no-referrer");
    assertThat(SecurityHeaders.referrerPolicyOf("/orders/O000001")).isEqualTo("no-referrer");
    assertThat(SecurityHeaders.referrerPolicyOf("/customers")).isEqualTo("no-referrer");
    assertThat(SecurityHeaders.referrerPolicyOf("/basic-info/products")).isEqualTo("same-origin");
    assertThat(SecurityHeaders.referrerPolicyOf("/shopping")).isEqualTo("same-origin");
    assertThat(SecurityHeaders.referrerPolicyOf("/ordersx")).isEqualTo("same-origin");
  }

  @Test
  @DisplayName("共通の失敗の画面は、状態の番号と文言だけを持つ")
  void commonFailuresCarryStatusAndMessage() {
    assertThat(CommonFailure.NOT_FOUND.status()).isEqualTo(404);
    assertThat(CommonFailure.TOO_LARGE.status()).isEqualTo(413);
    assertThat(CommonFailure.WRONG_HOST.message()).contains("localhost");
    assertThat(CommonFailure.values())
        .allSatisfy(failure -> assertThat(failure.message()).isNotBlank());
  }

  @Test
  @DisplayName("見ることの失敗と、変えることの失敗を分ける")
  void splitsLoadAndSaveFailures() {
    assertThat(CommonFailure.ofSystem(request("GET", null))).isEqualTo(CommonFailure.LOAD_FAILED);
    assertThat(CommonFailure.ofSystem(request("POST", null))).isEqualTo(CommonFailure.SAVE_FAILED);
  }

  @Test
  @DisplayName("状態の番号は、保存場所が使えないときだけ 503")
  void mapsSystemFailureStatus() {
    assertThat(SystemFailure.statusOf(new bouquet.shared.database.BusyException("混雑")))
        .isEqualTo(503);
    assertThat(SystemFailure.statusOf(new IllegalStateException("想定外"))).isEqualTo(500);
    assertThat(
            SystemFailure.statusOf(
                new RuntimeException("包む", new java.sql.SQLException("切れた", "08006"))))
        .isEqualTo(503);
  }

  @Test
  @DisplayName("名札は、記録の項目名と番号を持つ")
  void actorLabelCarriesKeyAndId() {
    var label = new ActorLabel("customerId", "abc");

    assertThat(label.key()).isEqualTo("customerId");
    assertThat(label.id()).isEqualTo("abc");
  }

  @Test
  @DisplayName("ファイルを含む形の本体だけを multipart と見る")
  void detectsMultipart() {
    assertThat(EntryFilter.isMultipart(request("POST", "Multipart/form-data; boundary=x")))
        .isTrue();
    assertThat(EntryFilter.isMultipart(request("POST", "application/x-www-form-urlencoded")))
        .isFalse();
    assertThat(EntryFilter.isMultipart(request("POST", null))).isFalse();
  }

  @Test
  @DisplayName("画面をやめる合図は、失敗の種類を運ぶ")
  void failureSignalCarriesKind() {
    var signal = new FailureSignal(CommonFailure.NOT_FOUND);

    assertThat(signal.kind()).isEqualTo(CommonFailure.NOT_FOUND);
    assertThat(signal.getMessage()).isEqualTo("NOT_FOUND");
  }

  @Test
  @DisplayName("localhost のほかは、デモ環境が足した末尾のときだけ受ける")
  void acceptsOnlyLocalHostsUnlessSuffixesAreGiven() {
    var plain = new EntryFilter(null, List.of());
    var demo = new EntryFilter(null, List.of(), List.of(".herokuapp.com"));
    assertThat(plain.isKnownHost("localhost")).isTrue();
    assertThat(plain.isKnownHost("x.herokuapp.com")).isFalse();
    assertThat(demo.isKnownHost("x.herokuapp.com")).isTrue();
    assertThat(demo.isKnownHost("evil.example.com")).isFalse();
  }
}
