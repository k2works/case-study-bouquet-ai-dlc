package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("見た目と動きのファイル")
class AssetTest extends EntryTestApp {

  private static final Pattern ADDRESS =
      Pattern.compile("\"(/assets/app-[0-9a-f]{32}\\.(?:css|js))\"");

  @Test
  @DisplayName("中身から作った名前で示し、ログインなしで開け、控えに残してよいとする")
  void servesVersionedFiles() {
    EntryClient client = newClient();
    List<String> addresses = addresses(client.get("/staff/login").body());

    assertThat(addresses).hasSize(2);
    for (String address : addresses) {
      HttpResponse<String> response = client.get(address);
      assertThat(response.statusCode()).isEqualTo(200);
      assertThat(response.headers().allValues("Cache-Control"))
          .containsExactly("max-age=31536000, public");
      assertThat(response.headers().allValues("X-Content-Type-Options")).containsExactly("nosniff");
    }
  }

  @Test
  @DisplayName("誤りの画面にも、同じファイルが付く")
  void linksFromErrorScreen() {
    assertThat(addresses(newClient().get("/error").body())).hasSize(2);
  }

  @Test
  @DisplayName("決めた場所の外のファイルは出さない")
  void hidesOtherFiles() {
    for (String address :
        List.of("/assets/nothing.css", "/assets/..%2fapplication.properties", "/assets/")) {
      assertThat(newClient().get(address).statusCode()).as(address).isBetween(400, 404);
    }
  }

  private static List<String> addresses(String page) {
    return ADDRESS.matcher(page).results().map((MatchResult result) -> result.group(1)).toList();
  }
}
