package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("C1 商品一覧の、花束がないときと読めないとき（W28）")
class BouquetListTest extends EntryTestApp {

  private static final String NO_BOUQUETS = "いま注文できる花束はありません";
  private static final String UNREADABLE = "花束を読み込めませんでした。もう一度お試しください";
  private static final Pattern INQUIRY = Pattern.compile("問い合わせの番号：([0-9a-z]{8})");

  @Test
  @DisplayName("「出す」の花束が 0 件なら、「いま注文できる花束はありません」と示す（BR27.1、AC2.1.1）")
  void explainsNoBouquets() {
    List<String> listed =
        database.sql("SELECT bouquet_id FROM bouquet WHERE listed").query(String.class).list();
    database.sql("UPDATE bouquet SET listed = FALSE").update();
    HttpResponse<String> response;
    try {
      response = newClient().get("/");
    } finally {
      database
          .sql("UPDATE bouquet SET listed = TRUE WHERE bouquet_id IN (:ids)")
          .param("ids", listed.isEmpty() ? List.of("") : listed)
          .update();
    }

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(NO_BOUQUETS)
        .doesNotContain(UNREADABLE, "もう一度読み込む", "この花束を注文する");
  }

  @Test
  @DisplayName("一覧を読めないときは、文と番号と「もう一度読み込む」を示し、0 件とは示さない。番号で記録の行が 1 つ見つかる（BR27.2、OD8、NFR11.18）")
  void explainsUnreadableList() {
    registerBouquet("読めない一覧の花束", "5");

    HttpResponse<String> response = whileBouquetListBreaks(() -> newClient().get("/"));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains(UNREADABLE, "もう一度読み込む")
        .doesNotContain(NO_BOUQUETS, "読めない一覧の花束");
    Matcher inquiry = INQUIRY.matcher(response.body());
    assertThat(inquiry.find()).as("問い合わせの番号がある").isTrue();
    assertThat(log().lines().filter(line -> line.contains("id=" + inquiry.group(1))))
        .singleElement()
        .asString()
        .contains("op=listBouquets kind=fault");
  }

  @Test
  @DisplayName("読めなかったあとに「もう一度読み込む」で開くと、花束を示す")
  void showsBouquetsAgain() {
    registerBouquet("読み直す花束", "5");
    whileBouquetListBreaks(() -> newClient().get("/"));

    HttpResponse<String> response = newClient().get("/");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("読み直す花束").doesNotContain(UNREADABLE, NO_BOUQUETS);
  }
}
