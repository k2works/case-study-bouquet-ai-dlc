package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.bouquet.productcatalog.application.BouquetView;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

@Tag("u1")
@Tag("u3")
@DisplayName("S5 花材と S6 花束の受け付け")
class CatalogScreensTest extends EntryTestApp {

  private static final String MATERIALS = "/staff/materials";
  private static final String BOUQUETS = "/staff/bouquets";
  private static final String ADD_MATERIAL = MATERIALS + "?add";
  private static final String ADD_BOUQUET = BOUQUETS + "?add";
  private static final String NOT_SAVED = "保存できませんでした。入力した内容を確かめてください";
  private static final String TRY_AGAIN = "保存できませんでした。もう一度お試しください";

  private EntryClient client;

  @BeforeEach
  void logIn(TestInfo test) {
    String loginName = "catalog-" + test.getTestMethod().orElseThrow().getName();
    client = newClient();
    client.login(loginName, registerStaff(loginName));
  }

  @Test
  @DisplayName("花材の入力の枠は、「花材を足す」か「直す」を押すまで出さない。上のメニューに花材と花束がある")
  void showsMaterialFormOnlyWhenAdding() {
    String list = client.get(MATERIALS).body();

    assertThat(list)
        .contains("花材を足す", "href=\"/staff/materials\"", "href=\"/staff/bouquets\"")
        .doesNotContain("name=\"shelfLifeDays\"", "この花材を消す", "保存しました");
    assertThat(client.get(BOUQUETS).body()).doesNotContain("name=\"price\"", "保存しました");
    assertThat(client.get(ADD_MATERIAL).body())
        .contains("name=\"shelfLifeDays\"", "入荷した日の翌日を 1 日目と数えます。直すと、すでに入荷した分も新しい日数で計算し直します");
  }

  @Test
  @DisplayName("花材を保存すると一覧に移り、文字のまま示す。記録には花材の番号だけを残す")
  void savesMaterial() {
    HttpResponse<String> response =
        client.submit(ADD_MATERIAL, MATERIALS, "name", " 目印 <b>バラ</b> ", "shelfLifeDays", "12");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).isEqualTo(MATERIALS + "?saved");
    String list = client.get(location(response)).body();
    assertThat(list)
        .contains("保存しました", "目印 &lt;b&gt;バラ&lt;/b&gt;", "12 日")
        .doesNotContain("<b>バラ", "花材がまだありません");
    String materialId = catalog.listMaterials().getLast().materialId();
    assertThat(list).contains("/staff/stock?materialId=" + materialId);
    assertThat(log())
        .contains("op=registerMaterial kind=done material=" + materialId)
        .doesNotContain("目印 <b>");
  }

  @Test
  @DisplayName("花材の欠けている欄を、まとめて示し、入力を残す")
  void showsMissingMaterialFields() {
    int before = catalog.listMaterials().size();

    HttpResponse<String> nothing =
        client.submit(ADD_MATERIAL, MATERIALS, "name", "　", "shelfLifeDays", "");
    HttpResponse<String> onlyDays =
        client.submit(ADD_MATERIAL, MATERIALS, "name", "", "shelfLifeDays", "77");

    assertThat(nothing.statusCode()).isEqualTo(200);
    assertThat(nothing.body()).contains("花材名を入力してください", "品質維持日数は 1 以上の整数で入力してください");
    assertThat(onlyDays.body())
        .contains("花材名を入力してください", "value=\"77\"")
        .doesNotContain("品質維持日数は 1 以上の整数で入力してください");
    assertThat(catalog.listMaterials()).hasSize(before);
  }

  @Test
  @DisplayName("花材の形に合わない値は、入力を残して欄の誤りとして示し、値を記録しない（BR1.4、U3 の BR18.3 で欄の誤りに変えた）")
  void refusesMalformedMaterial() {
    int before = catalog.listMaterials().size();

    HttpResponse<String> response =
        client.submit(ADD_MATERIAL, MATERIALS, "name", "目印の花", "shelfLifeDays", "目印五日\"><script>");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "品質維持日数は 1 以上の整数で入力してください", "value=\"目印の花\"", "value=\"目印五日&quot;&gt;&lt;script&gt;\"")
        .doesNotContain(NOT_SAVED);
    assertThat(catalog.listMaterials()).hasSize(before);
    assertThat(log()).doesNotContain("目印の花", "目印五日", "op=registerMaterial kind=malformed");
  }

  @Test
  @DisplayName("保存先が故障したら、入力を残して問い合わせの番号を示し、値を記録しない（NFR11）")
  void keepsMaterialInputOnFault() {
    HttpResponse<String> response =
        whileRejecting13(
            "material",
            "shelf_life_days",
            () -> client.submit(ADD_MATERIAL, MATERIALS, "name", "故障目印の花", "shelfLifeDays", "13"));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains(TRY_AGAIN, "value=\"故障目印の花\"")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    assertThat(log()).contains("op=registerMaterial kind=fault").doesNotContain("故障目印");
  }

  @Test
  @DisplayName("花束を保存すると、価格、構成、商品一覧に出すかを一覧に示す")
  void savesBouquets() {
    String rose = registerMaterial("花束用のバラ");
    String gypsophila = registerMaterial("花束用のカスミソウ");

    HttpResponse<String> response =
        client.submit(
            ADD_BOUQUET,
            BOUQUETS,
            "name",
            "試しの花束",
            "price",
            "1234567",
            "listed",
            "true",
            "materialId",
            rose,
            "quantity",
            "5",
            "materialId",
            gypsophila,
            "quantity",
            "3");
    client.submit(
        ADD_BOUQUET,
        BOUQUETS,
        "name",
        "出さない花束",
        "price",
        "100",
        "listed",
        "false",
        "materialId",
        rose,
        "quantity",
        "1");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).isEqualTo(BOUQUETS + "?saved");
    assertThat(client.get(location(response)).body())
        .contains("保存しました", "試しの花束", "1,234,567 円", "花束用のバラ 5 本、花束用のカスミソウ 3 本");
    assertThat(catalog.listBouquets())
        .filteredOn(bouquet -> bouquet.recipe().getFirst().materialId().equals(rose))
        .extracting(BouquetView::name, BouquetView::listed)
        .containsExactly(tuple("試しの花束", true), tuple("出さない花束", false));
    assertThat(log()).contains("op=registerBouquet kind=done").doesNotContain("試しの花束");
  }

  @Test
  @DisplayName("花束の欠けている欄を、行の番号を付けてまとめて示し、入力した行を残す（BR2.1）")
  void showsMissingBouquetFields() {
    String rose = registerMaterial("残る花材");

    HttpResponse<String> noRows =
        client.submit(ADD_BOUQUET, BOUQUETS, "name", "", "price", " ", "listed", "false");
    HttpResponse<String> brokenRows =
        client.submit(
            ADD_BOUQUET,
            BOUQUETS,
            "name",
            "花束",
            "price",
            "3800",
            "listed",
            "false",
            "materialId",
            rose,
            "quantity",
            "",
            "materialId",
            "",
            "quantity",
            "45");

    assertThat(noRows.statusCode()).isEqualTo(200);
    assertThat(noRows.body()).contains("花束名を入力してください", "価格は 1 以上の整数で入力してください", "花材を 1 つ以上入れてください");
    assertThat(brokenRows.body())
        .contains(
            "構成の 1 行目：本数は 1 以上の整数で入力してください",
            "構成の 2 行目：花材を選んでください",
            "value=\"3800\"",
            "value=\"45\"")
        .containsPattern("<option value=\"" + rose + "\"\\s+selected=\"selected\"")
        .containsPattern("value=\"false\"[^>]*checked=\"checked\"");
  }

  @Test
  @DisplayName("花束の形に合わない値は、入力を残して欄の誤りとして示し、値を記録しない（BR1.4、U3 の BR19 で欄の誤りに変えた）")
  void refusesMalformedBouquet() {
    String rose = registerMaterial("形に合わない花束の花材");
    int before = catalog.listBouquets().size();

    HttpResponse<String> response =
        client.submit(
            ADD_BOUQUET,
            BOUQUETS,
            "name",
            "目印の花束",
            "price",
            "0",
            "listed",
            "true",
            "materialId",
            rose,
            "quantity",
            "1",
            "materialId",
            "ない目印",
            "quantity",
            "目印三");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "価格は 1 以上の整数で入力してください",
            // 一覧にない花材は、ほかの人が消したものとして伝える（BR22.2）
            "構成の 2 行目：この花材は、ほかの人が消しました。別の花材を選んでください",
            "構成の 2 行目：本数は 1 以上の整数で入力してください",
            "value=\"目印の花束\"",
            "value=\"目印三\"")
        .doesNotContain(NOT_SAVED);
    assertThat(catalog.listBouquets()).hasSize(before);
    assertThat(log()).doesNotContain("目印の花束", "ない目印", "目印三", "op=registerBouquet kind=malformed");
  }

  @Test
  @DisplayName("花束の保存先が故障したら、入力した行を残して、もう一度試すように示す")
  void keepsBouquetInputOnFault() {
    String rose = registerMaterial("故障する花束の花材");

    HttpResponse<String> response =
        whileRejecting13(
            "recipe_line",
            "quantity",
            () ->
                client.submit(
                    ADD_BOUQUET,
                    BOUQUETS,
                    "name",
                    "故障目印の花束",
                    "price",
                    "100",
                    "listed",
                    "true",
                    "materialId",
                    rose,
                    "quantity",
                    "13"));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body()).contains(TRY_AGAIN, "value=\"故障目印の花束\"", "value=\"13\"");
    assertThat(catalog.listBouquets()).extracting(BouquetView::name).doesNotContain("故障目印の花束");
    assertThat(log()).contains("op=registerBouquet kind=fault").doesNotContain("故障目印");
  }
}
