package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.PhotoSeats;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 花材と花束の変更、削除、写真の確かめの故障と、混み合っているときの文（NFR11.13、NFR11.16）。 */
@Tag("u3")
@DisplayName("花材と花束の故障と混み合い")
class CatalogFaultsTest extends EntryTestApp {

  private static final String MATERIALS = "/staff/materials";
  private static final String BOUQUETS = "/staff/bouquets";
  private static final String UPLOAD = BOUQUETS + "/photos";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");
  private static final String TRY_AGAIN = "保存できませんでした。もう一度お試しください";
  private static final Pattern INQUIRY = Pattern.compile("問い合わせの番号：([0-9a-z]{8})");
  private static final Pattern PENDING_ID =
      Pattern.compile("name=\"pendingPhotoId\" value=\"([0-9a-f]{32})\"");

  @Autowired PhotoSeats photoSeats;

  private EntryClient client;

  @BeforeEach
  void logIn() {
    String loginName = "faults-" + UUID.randomUUID();
    client = newClient();
    client.login(loginName, registerStaff(loginName));
  }

  @Test
  @DisplayName("花材の変更が故障したら、入力を残して番号を示し、その番号で記録の行が 1 つ見つかる")
  void showsInquiryWhenMaterialUpdateFails() {
    String name = unique("変更が故障する花材");
    String id = registerMaterial(name);
    String form = client.get(MATERIALS + "?edit=" + id).body();

    HttpResponse<String> failed =
        whileRejecting13(
            "material",
            "shelf_life_days",
            () -> client.sendBack(form, MATERIALS, Map.of("name", name, "shelfLifeDays", "13")));

    assertThat(failed.statusCode()).isEqualTo(500);
    assertThat(failed.body()).contains(TRY_AGAIN, "value=\"13\"");
    assertThat(logLine(inquiryNumber(failed))).contains("op=updateMaterial kind=fault");
  }

  @Test
  @DisplayName("写真を取り替える花束の変更が故障したら、入力と預かりを残して番号を示し、その番号で記録の行が 1 つ見つかる")
  void showsInquiryWhenBouquetUpdateFails() {
    String materialId = registerMaterial(unique("変更が故障する花束の花材"));
    String name = unique("変更が故障する花束");
    String id = bouquet(name, materialId);
    String form = client.get(BOUQUETS + "?edit=" + id).body();
    String pendingId = upload(form);

    HttpResponse<String> failed =
        whileRejecting13(
            "recipe_line",
            "quantity",
            () ->
                client.sendBack(
                    form,
                    BOUQUETS,
                    Map.of(
                        "name", name,
                        "price", "5500",
                        "materialId", materialId,
                        "quantity", "13",
                        "listed", "true",
                        "photoChange", "replace",
                        "pendingPhotoId", pendingId,
                        "photoDescription", "架空の説明")));

    assertThat(failed.statusCode()).isEqualTo(500);
    assertThat(failed.body()).contains(TRY_AGAIN, "value=\"13\"", "value=\"" + pendingId + "\"");
    assertThat(logLine(inquiryNumber(failed))).contains("op=updateBouquet kind=fault");
  }

  @Test
  @DisplayName("「はい、消す」が故障したら、消さずに番号を示し、その番号で記録の行が 1 つ見つかる")
  void showsInquiryWhenRemovalFails() {
    String name = unique("削除が故障する花材");
    String id = registerMaterial(name);
    String form = client.get(MATERIALS + "?edit=" + id).body();
    String checked = client.sendBack(form, MATERIALS + "/remove-check", Map.of()).body();

    HttpResponse<String> failed =
        whileMissing("stock", () -> client.sendBack(checked, MATERIALS + "/remove", Map.of()));

    assertThat(failed.statusCode()).isEqualTo(500);
    assertThat(failed.body()).contains("消せませんでした。もう一度お試しください");
    assertThat(logLine(inquiryNumber(failed))).contains("op=removeMaterial kind=fault");
    assertThat(catalog.listMaterials()).anyMatch(material -> material.materialId().equals(id));
  }

  @Test
  @DisplayName("写真の確かめと預かりが故障したら、故障の画面に番号を示し、その番号で記録の行が 1 つ見つかる")
  void showsInquiryWhenPhotoHoldingFails() {
    String form = client.get(BOUQUETS + "?add").body();

    HttpResponse<String> failed =
        whilePhotoHoldingBreaks(() ->
            client.postBytes(
                UPLOAD,
                TestPhotos.jpeg(32, 32),
                "X-XSRF-TOKEN",
                EntryClient.csrfIn(form),
                "X-Photo-Name",
                "a.jpg"));

    assertThat(failed.statusCode()).isEqualTo(500);
    // 画面の写真の欄は、この印の文から番号を読む
    assertThat(failed.body()).doesNotContain("data-photo-field").contains("data-inquiry-number");
    assertThat(logLine(inquiryNumber(failed))).contains("kind=fault");
  }

  @Test
  @DisplayName("読み解きの席が空かなければ、預けるときと保存のときに、設計の「混み合っている」の文を示す（NFR11.16）")
  void showsBusyTexts() {
    String materialId = registerMaterial(unique("混み合いの花材"));
    String form = client.get(BOUQUETS + "?add").body();
    String pendingId = upload(form);
    assertThat(photoSeats.tryTake(Duration.ZERO)).isTrue();
    assertThat(photoSeats.tryTake(Duration.ZERO)).isTrue();
    try {
      HttpResponse<String> held =
          client.postBytes(
              UPLOAD,
              TestPhotos.jpeg(32, 32),
              "X-XSRF-TOKEN",
              EntryClient.csrfIn(form),
              "X-Photo-Name",
              "a.jpg");
      HttpResponse<String> saved =
          client.sendBack(
              form,
              BOUQUETS,
              Map.of(
                  "name", unique("混み合いの花束"),
                  "price", "3000",
                  "materialId", materialId,
                  "quantity", "2",
                  "listed", "true",
                  "photoChange", "replace",
                  "pendingPhotoId", pendingId,
                  "photoDescription", "架空の説明"));

      assertThat(held.statusCode()).isEqualTo(503);
      assertThat(held.body()).contains("写真を受け取れませんでした。もう一度選んでください");
      assertThat(saved.statusCode()).isEqualTo(503);
      assertThat(saved.body()).contains("混み合っているため、保存できませんでした。もう一度「保存する」を押してください");
    } finally {
      photoSeats.give();
      photoSeats.give();
    }
  }

  @Test
  @DisplayName("入力の誤り、消せない、預かりが切れたは記録に残さず、先の変更は故障と違う種類で 1 行だけ残す（NFR11.15、OD6）")
  void keepsRefusalsOutOfFaults() {
    String materialName = unique("断りの花材");
    String materialId = registerMaterial(materialName);
    String bouquetName = unique("断りの花束");
    String bouquetId = bouquet(bouquetName, materialId);
    String materialForm = client.get(MATERIALS + "?edit=" + materialId).body();
    String bouquetForm = client.get(BOUQUETS + "?edit=" + bouquetId).body();
    catalog.updateMaterial(materialId, materialName, "4", "1", NOW);
    catalog.updateBouquet(
        bouquetId,
        new BouquetInput(
            bouquetName, "6000", List.of(new BouquetInput.Line(materialId, "3")), true),
        "1",
        NOW);
    int before = log().length();

    client.sendBack(materialForm, MATERIALS, Map.of("name", "", "shelfLifeDays", "4"));
    client.sendBack(materialForm, MATERIALS, Map.of("name", materialName, "shelfLifeDays", "6"));
    client.sendBack(
        bouquetForm,
        BOUQUETS,
        Map.of(
            "name", bouquetName,
            "price", "6500",
            "materialId", materialId,
            "quantity", "3",
            "listed", "true"));
    client.sendBack(materialForm, MATERIALS + "/remove-check", Map.of());
    // 預かりが切れたは、今の版の画面から送る（古い版なら、BR19.5 で先の変更になる）
    client.sendBack(
        client.get(BOUQUETS + "?edit=" + bouquetId).body(),
        BOUQUETS,
        Map.of(
            "name", bouquetName,
            "price", "6000",
            "materialId", materialId,
            "quantity", "3",
            "listed", "true",
            "photoChange", "replace",
            "pendingPhotoId", "0".repeat(32),
            "photoDescription", "架空の説明"));

    List<String> added = log().substring(before).lines().toList();
    assertThat(added).noneMatch(line -> line.contains("kind=fault"));
    assertThat(added)
        .filteredOn(line -> line.contains("kind=conflict"))
        .satisfiesExactly(
            line ->
                assertThat(line).contains("op=updateMaterial kind=conflict material=" + materialId),
            line ->
                assertThat(line).contains("op=updateBouquet kind=conflict bouquet=" + bouquetId));
    assertThat(String.join("\n", added)).doesNotContain(materialName, bouquetName);
  }

  private String bouquet(String name, String materialId) {
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(
            new BouquetInput(name, "5500", List.of(new BouquetInput.Line(materialId, "3")), true));
    assertThat(saved).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
  }

  private String upload(String screen) {
    HttpResponse<String> answer =
        client.postBytes(
            UPLOAD,
            TestPhotos.jpeg(64, 48),
            "X-XSRF-TOKEN",
            EntryClient.csrfIn(screen),
            "X-Photo-Name",
            "a.jpg");
    Matcher found = PENDING_ID.matcher(answer.body());
    assertThat(found.find()).isTrue();
    return found.group(1);
  }

  private static String inquiryNumber(HttpResponse<String> response) {
    Matcher inquiry = INQUIRY.matcher(response.body());
    assertThat(inquiry.find()).as("問い合わせの番号がある").isTrue();
    return inquiry.group(1);
  }

  private static String logLine(String id) {
    List<String> lines = log().lines().filter(line -> line.contains("id=" + id)).toList();
    assertThat(lines).hasSize(1);
    return lines.getFirst();
  }

  private static String unique(String name) {
    return name + " " + UUID.randomUUID().toString().substring(0, 8);
  }
}
