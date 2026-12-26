package com.bouquet.testing;

import com.bouquet.shared.SessionToken;
import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** 本物の HTTP で画面を開くテスト用のブラウザーです。Cookie と CSRF の印を覚え、移り先は自動では開きません。 */
public final class HttpBrowser {

  public static final String SESSION_COOKIE = "BOUQUET_SESSION";
  public static final String CSRF_FIELD = "_csrf";

  private static final Pattern CSRF_INPUT =
      Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");

  private final URI root;
  private final CookieManager cookies = new CookieManager();
  private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
  private String csrf = "";

  public HttpBrowser(int port) {
    this.root = URI.create("http://127.0.0.1:" + port);
  }

  /** ログインした状態にします。 */
  public HttpBrowser withSession(SessionToken token) {
    return token.isPresent() ? withCookie(SESSION_COOKIE, token.value()) : this;
  }

  public HttpBrowser withCookie(String name, String value) {
    HttpCookie cookie = new HttpCookie(name, value);
    cookie.setPath("/");
    cookie.setVersion(0);
    cookies.getCookieStore().add(root, cookie);
    return this;
  }

  public Page get(String path) {
    return send(HttpRequest.newBuilder(root.resolve(path)).GET());
  }

  /** CSRF の印を付けて送ります。印をまだ持っていなければ、先に得意先のログインの画面を開きます。 */
  public Page post(String path, String... namesAndValues) {
    if (csrf.isEmpty()) {
      get("/login");
    }
    return postRaw(path, form(namesAndValues) + "&" + form(CSRF_FIELD, csrf));
  }

  /** 中身をそのまま送ります。CSRF の印は付けません。 */
  public Page postRaw(String path, String body) {
    return send(
        HttpRequest.newBuilder(root.resolve(path))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(BodyPublishers.ofString(body)));
  }

  public Page send(HttpRequest.Builder request) {
    try {
      HttpResponse<String> response = client.send(request.build(), BodyHandlers.ofString());
      Page page = new Page(response.statusCode(), response.headers(), response.body());
      Matcher token = CSRF_INPUT.matcher(page.body());
      if (token.find()) {
        csrf = token.group(1);
      }
      return page;
    } catch (IOException e) {
      throw new IllegalStateException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  public Optional<String> cookie(String name) {
    return cookies.getCookieStore().getCookies().stream()
        .filter(cookie -> cookie.getName().equals(name))
        .map(HttpCookie::getValue)
        .findFirst();
  }

  /** 最後に開いた画面の CSRF の印です。 */
  public String csrf() {
    return csrf;
  }

  /** 名前と値の並びを、送信の形にします。 */
  public static String form(String... namesAndValues) {
    return IntStream.range(0, namesAndValues.length / 2)
        .mapToObj(i -> encode(namesAndValues[2 * i]) + "=" + encode(namesAndValues[2 * i + 1]))
        .collect(Collectors.joining("&"));
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  /** 返ってきた画面です。 */
  public record Page(int status, HttpHeaders headers, String body) {

    /** 移り先のアドレスです。サーバーの名前は除きます。移らないときは空の文字です。 */
    public String location() {
      return headers
          .firstValue("Location")
          .map(value -> value.replaceFirst("^https?://[^/]+", ""))
          .orElse("");
    }

    /** 入力欄（隠れた欄を含む）の値です。 */
    public String field(String name) {
      Matcher input =
          Pattern.compile("<input[^>]*name=\"" + Pattern.quote(name) + "\"[^>]*>").matcher(body);
      if (!input.find()) {
        throw new IllegalStateException("欄がありません：" + name);
      }
      Matcher value = Pattern.compile("value=\"([^\"]*)\"").matcher(input.group());
      return value.find() ? value.group(1) : "";
    }

    public List<String> setCookies() {
      return headers.allValues("Set-Cookie");
    }
  }
}
