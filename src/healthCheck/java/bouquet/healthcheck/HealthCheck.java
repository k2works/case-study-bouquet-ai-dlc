package bouquet.healthcheck;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;

/**
 * 入れ物の中から、仕組みが使えるかを確かめる小さな処理（NFR10.3）。
 *
 * <p>Docker が 10 秒ごとに動かす。土台の入れ物に curl などの道具を足さないために使う。使えれば 0、使えなければ 1 で終わる。
 */
public final class HealthCheck {
  private static final URI READY = URI.create("http://127.0.0.1:8080/health/ready");
  private static final int TIMEOUT_MILLIS = 4_000;

  private HealthCheck() {}

  /** 使えるかを確かめて、番号で答える。 */
  public static void main(String[] arguments) {
    System.exit(isReady(READY) ? 0 : 1);
  }

  private static boolean isReady(URI address) {
    try {
      var connection = (HttpURLConnection) address.toURL().openConnection();
      connection.setConnectTimeout(TIMEOUT_MILLIS);
      connection.setReadTimeout(TIMEOUT_MILLIS);
      try {
        return connection.getResponseCode() == HttpURLConnection.HTTP_OK;
      } finally {
        connection.disconnect();
      }
    } catch (IOException e) {
      // 理由は docker inspect で見られるように、標準エラーに残す。
      System.err.println(e);
      return false;
    }
  }
}
