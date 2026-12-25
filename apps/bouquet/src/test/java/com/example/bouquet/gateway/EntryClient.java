package com.example.bouquet.gateway;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.web.util.HtmlUtils;

/** 入り口の試験で使う、簡単なブラウザーの代わり。クッキーを覚えるが、移り先には自分では進まない。 */
final class EntryClient {

  private static final Pattern CSRF_FIELD =
      Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");
  private static final Pattern HIDDEN_FIELD =
      Pattern.compile("<input type=\"hidden\" name=\"([^\"]+)\" value=\"([^\"]*)\"");

  final Map<String, String> cookies = new LinkedHashMap<>();

  private final HttpClient http = HttpClient.newHttpClient();
  private final int port;

  EntryClient(int port) {
    this.port = port;
  }

  HttpResponse<String> get(String address) {
    return send(request(address).GET());
  }

  HttpResponse<String> post(String address, Map<String, String> fields) {
    return send(form(address, BodyPublishers.ofString(encode(fields))));
  }

  /** 画面を開いて操作の確かめの値を付け、名前と値を交互に並べたものを送る。同じ名前を何度でも使える。 */
  HttpResponse<String> submit(String screen, String address, String... namesAndValues) {
    return postInOrder(address, csrf(screen), namesAndValues);
  }

  /** 操作の確かめの値を付け、名前と値を交互に並べたものを送る。画面は開き直さない。 */
  HttpResponse<String> postInOrder(String address, String csrf, String... namesAndValues) {
    StringBuilder body = new StringBuilder(encode(Map.of("_csrf", csrf)));
    for (int i = 0; i < namesAndValues.length; i += 2) {
      body.append('&').append(encode(Map.of(namesAndValues[i], namesAndValues[i + 1])));
    }
    return send(form(address, BodyPublishers.ofString(body.toString())));
  }

  /** 長さを示さずに送る。 */
  HttpResponse<String> postWithoutLength(String address, Map<String, String> fields) {
    byte[] body = encode(fields).getBytes(StandardCharsets.UTF_8);
    return send(form(address, BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body))));
  }

  /** 中身のバイトだけを本文にして送る。頭は名前と値を交互に並べる（BR20.8）。 */
  HttpResponse<String> postBytes(String address, byte[] body, String... headers) {
    HttpRequest.Builder request =
        request(address)
            .header("Content-Type", "application/octet-stream")
            .POST(BodyPublishers.ofByteArray(body));
    for (int i = 0; i < headers.length; i += 2) {
      request.header(headers[i], headers[i + 1]);
    }
    return send(request);
  }

  /** 長さを示さずに、中身のバイトだけを送る。 */
  HttpResponse<String> postBytesWithoutLength(String address, byte[] body, String... headers) {
    HttpRequest.Builder request =
        request(address)
            .header("Content-Type", "application/octet-stream")
            .POST(BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body)));
    for (int i = 0; i < headers.length; i += 2) {
      request.header(headers[i], headers[i + 1]);
    }
    return send(request);
  }

  /** 写真のように、バイトのまま受け取る。 */
  HttpResponse<byte[]> getBytes(String address) {
    try {
      return http.send(request(address).GET().build(), BodyHandlers.ofByteArray());
    } catch (IOException e) {
      throw new AssertionError("答えを受け取れませんでした", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  HttpResponse<String> send(String method, String address) {
    return send(request(address).method(method, BodyPublishers.noBody()));
  }

  /** S1 を開き、操作の確かめの値を付けてログインを送る。 */
  HttpResponse<String> login(String loginName, String password) {
    return post(
        "/staff/login",
        Map.of("_csrf", csrf("/staff/login"), "loginName", loginName, "password", password));
  }

  /** 画面を開き、操作の確かめの値を読む。 */
  String csrf(String address) {
    return csrfIn(get(address).body());
  }

  /** 開いてある画面から、操作の確かめの値を読む。 */
  static String csrfIn(String page) {
    Matcher field = CSRF_FIELD.matcher(page);
    if (!field.find()) {
      throw new AssertionError("操作の確かめの値がない画面です: " + page);
    }
    return field.group(1);
  }

  /** 画面の見えない欄のうち、同じ名前の欄の値。画面の順に並べる。 */
  static List<String> hiddenValues(String page, String name) {
    return HIDDEN_FIELD
        .matcher(page)
        .results()
        .filter(field -> field.group(1).equals(name))
        .map(field -> HtmlUtils.htmlUnescape(field.group(2)))
        .toList();
  }

  /** 画面の見えない欄の名前と値。操作の確かめの値は除く。 */
  static Map<String, String> hiddenFields(String page) {
    Map<String, String> fields = new LinkedHashMap<>();
    HIDDEN_FIELD
        .matcher(page)
        .results()
        .filter(field -> !field.group(1).equals("_csrf"))
        .forEach(field -> fields.put(field.group(1), HtmlUtils.htmlUnescape(field.group(2))));
    return fields;
  }

  /** 画面の見えない欄をすべてそのまま使い、入力した欄を足して送る。同じ名前の欄が何度あってもよい。 */
  HttpResponse<String> sendBack(String page, String address, Map<String, String> entered) {
    String hidden =
        HIDDEN_FIELD
            .matcher(page)
            .results()
            .map(field -> encode(Map.of(field.group(1), HtmlUtils.htmlUnescape(field.group(2)))))
            .collect(Collectors.joining("&"));
    return send(form(address, BodyPublishers.ofString(hidden + "&" + encode(entered))));
  }

  /** 画面のうち、形に合う部分ごとの文字。書式の記号を除き、空白は 1 つにまとめる。 */
  static List<String> texts(Pattern part, String page) {
    return part.matcher(page)
        .results()
        .map(found -> found.group(1).replaceAll("<[^>]+>", " "))
        .map(text -> HtmlUtils.htmlUnescape(text).replaceAll("\\s+", " ").strip())
        .toList();
  }

  static String encode(Map<String, String> fields) {
    return fields.entrySet().stream()
        .map(field -> encode(field.getKey()) + "=" + encode(field.getValue()))
        .collect(Collectors.joining("&"));
  }

  private static String encode(String text) {
    return URLEncoder.encode(text, StandardCharsets.UTF_8);
  }

  private HttpRequest.Builder form(String address, BodyPublisher body) {
    return request(address).header("Content-Type", "application/x-www-form-urlencoded").POST(body);
  }

  private HttpRequest.Builder request(String address) {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + address));
    if (!cookies.isEmpty()) {
      builder.header(
          "Cookie",
          cookies.entrySet().stream()
              .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
              .collect(Collectors.joining("; ")));
    }
    return builder;
  }

  private HttpResponse<String> send(HttpRequest.Builder request) {
    try {
      HttpResponse<String> response = http.send(request.build(), BodyHandlers.ofString());
      response.headers().allValues("Set-Cookie").forEach(this::remember);
      return response;
    } catch (IOException e) {
      throw new AssertionError("答えを受け取れませんでした", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  private void remember(String setCookie) {
    String[] pair = setCookie.split(";", 2)[0].split("=", 2);
    if (setCookie.contains("Max-Age=0")) {
      cookies.remove(pair[0]);
    } else {
      cookies.put(pair[0], pair[1]);
    }
  }
}
