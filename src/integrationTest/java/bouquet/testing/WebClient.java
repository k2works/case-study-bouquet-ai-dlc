package bouquet.testing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 1 台のブラウザの代わり。Cookie と、最後に開いた画面の合言葉を覚える。
 *
 * <p>進む先（Location）には自動で進まず、答えをそのまま返す。
 */
public final class WebClient {
  private static final String BOUNDARY = "bouquet-test-boundary";
  private static final Pattern CSRF = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");

  private final HttpClient http =
      HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
  private final String origin;
  private final Map<String, String> cookies = new LinkedHashMap<>();
  private String csrf = "";

  public WebClient(int port) {
    origin = "http://127.0.0.1:" + port;
  }

  public HttpResponse<String> get(String path) {
    return send(HttpRequest.newBuilder(URI.create(origin + path)).GET());
  }

  /** 合言葉を付けて送る。fields は名前と値を交互に並べる。 */
  public HttpResponse<String> post(String path, String... fields) {
    var all = new ArrayList<>(List.of(fields));
    all.add("_csrf");
    all.add(csrf);
    return postWithoutCsrf(path, all.toArray(String[]::new));
  }

  public HttpResponse<String> postWithoutCsrf(String path, String... fields) {
    var body = new StringBuilder();
    for (var i = 0; i < fields.length; i += 2) {
      body.append(i == 0 ? "" : "&")
          .append(encode(fields[i]))
          .append('=')
          .append(encode(fields[i + 1]));
    }
    return postBody(path, HttpRequest.BodyPublishers.ofString(body.toString()));
  }

  /** フォームの中身を、そのまま送る。 */
  public HttpResponse<String> postBody(String path, HttpRequest.BodyPublisher body) {
    return send(
        HttpRequest.newBuilder(URI.create(origin + path))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(body));
  }

  /** 写真を付けて送る。合言葉も、フォームの欄として送る。fields は名前と値を交互に並べる。 */
  public HttpResponse<String> postWithPhotos(String path, List<byte[]> photos, String... fields) {
    var all = new ArrayList<>(List.of(fields));
    all.add("_csrf");
    all.add(csrf);
    return postMultipart(path, HttpRequest.BodyPublishers.ofByteArray(multipart(photos, all)));
  }

  /** ファイルを含む形の中身を、そのまま送る。 */
  public HttpResponse<String> postMultipart(String path, HttpRequest.BodyPublisher body) {
    return send(
        HttpRequest.newBuilder(URI.create(origin + path))
            .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
            .POST(body));
  }

  /** ファイルを含む形の中身。写真の欄の名前は photo とする。 */
  public static byte[] multipart(List<byte[]> photos, List<String> fields) {
    var body = new ByteArrayOutputStream();
    for (var i = 0; i < fields.size(); i += 2) {
      body.writeBytes(
          utf8(
              "--%s\r\nContent-Disposition: form-data; name=\"%s\"\r\n\r\n%s\r\n"
                  .formatted(BOUNDARY, fields.get(i), fields.get(i + 1))));
    }
    for (var photo : photos) {
      body.writeBytes(
          utf8(
              "--%s\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"himitsu.jpg\"\r\n"
                      .formatted(BOUNDARY)
                  + "Content-Type: image/jpeg\r\n\r\n"));
      body.writeBytes(photo);
      body.writeBytes(utf8("\r\n"));
    }
    body.writeBytes(utf8("--" + BOUNDARY + "--\r\n"));
    return body.toByteArray();
  }

  private static byte[] utf8(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /** 写真など、文字でないものを読む。 */
  public HttpResponse<byte[]> getBytes(String path) {
    return exchange(
        HttpRequest.newBuilder(URI.create(origin + path)).GET(),
        HttpResponse.BodyHandlers.ofByteArray());
  }

  public HttpResponse<String> send(String method, String path) {
    return send(
        HttpRequest.newBuilder(URI.create(origin + path))
            .method(method, HttpRequest.BodyPublishers.noBody()));
  }

  /** ログインの画面を開いてから、ログインする。 */
  public HttpResponse<String> logIn(String staffId, String password) {
    get("/login");
    return post("/login", "staffId", staffId, "password", password);
  }

  /** 覚えている Cookie の値。なければ null。 */
  public String cookie(String name) {
    return cookies.get(name);
  }

  /** 覚えている Cookie を差し替える。前の値を使い回す人の代わりに使う。 */
  public void setCookie(String name, String value) {
    cookies.put(name, value);
  }

  public static String locationOf(HttpResponse<?> response) {
    return response.headers().firstValue("Location").orElse("");
  }

  private HttpResponse<String> send(HttpRequest.Builder request) {
    var response = exchange(request, HttpResponse.BodyHandlers.ofString());
    var found = CSRF.matcher(response.body());
    if (found.find()) {
      csrf = found.group(1);
    }
    return response;
  }

  private <T> HttpResponse<T> exchange(
      HttpRequest.Builder request, HttpResponse.BodyHandler<T> handler) {
    if (!cookies.isEmpty()) {
      request.header(
          "Cookie",
          String.join(
              "; ",
              cookies.entrySet().stream()
                  .map(one -> one.getKey() + "=" + one.getValue())
                  .toList()));
    }
    try {
      var response = http.send(request.timeout(Duration.ofSeconds(60)).build(), handler);
      response.headers().allValues("Set-Cookie").forEach(this::remember);
      return response;
    } catch (IOException e) {
      throw new IllegalStateException("仕組みにつながりませんでした。", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  private void remember(String header) {
    var pair = header.split(";", 2)[0].split("=", 2);
    if (pair[1].isEmpty()) {
      cookies.remove(pair[0]);
    } else {
      cookies.put(pair[0], pair[1]);
    }
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
