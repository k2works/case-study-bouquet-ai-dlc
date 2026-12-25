package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.PhotoInput;
import java.net.http.HttpResponse;
import java.time.LocalDate;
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

@Tag("u3")
@DisplayName("S5 と S6 の直す、先の変更、消す。C1 の写真（W21 から W27）")
class CatalogEditScreensTest extends EntryTestApp {

  private static final String MATERIALS = "/staff/materials";
  private static final String BOUQUETS = "/staff/bouquets";
  private static final String UPLOAD = BOUQUETS + "/photos";
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");
  private static final Pattern PENDING_ID =
      Pattern.compile("name=\"pendingPhotoId\" value=\"([0-9a-f]{32})\"");

  @Autowired Inventory inventory;

  private EntryClient client;

  @BeforeEach
  void logIn() {
    String loginName = "edit-" + UUID.randomUUID();
    client = newClient();
    client.login(loginName, registerStaff(loginName));
  }

  private static String unique(String name) {
    return name + " " + UUID.randomUUID().toString().substring(0, 8);
  }

  private MaterialView material(String id) {
    return catalog.listMaterials().stream()
        .filter(material -> material.materialId().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private String bouquet(String name, String materialId, boolean listed, PhotoInput photo) {
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(
            new BouquetInput(
                name, "5500", List.of(new BouquetInput.Line(materialId, "3")), listed, photo, ""));
    assertThat(saved).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
  }

  private String upload(String screen, byte[] photo) {
    HttpResponse<String> answer =
        client.postBytes(
            UPLOAD, photo, "X-XSRF-TOKEN", client.csrf(screen), "X-Photo-Name", "a.jpg");
    Matcher found = PENDING_ID.matcher(answer.body());
    assertThat(found.find()).isTrue();
    return found.group(1);
  }

  // S5

  @Test
  @DisplayName("花材の一覧の行に「直す」があり、押すと今の内容と版の番号が欄に入る（W21）")
  void opensMaterialForEditing() {
    String name = unique("直す花材");
    String id = registerMaterial(name);

    assertThat(client.get(MATERIALS).body()).contains("href=\"/staff/materials?edit=" + id + "\"");
    String form = client.get(MATERIALS + "?edit=" + id).body();

    assertThat(form)
        .contains("花材を直す", "value=\"" + name + "\"", "value=\"5\"", "この花材を消す")
        .contains("入荷した日の翌日を 1 日目と数えます");
    assertThat(EntryClient.hiddenValues(form, "materialId")).containsExactly(id);
    assertThat(EntryClient.hiddenValues(form, "version")).containsExactly("1");
  }

  @Test
  @DisplayName("直した花材を保存すると一覧に移り、版の番号が上がる。記録には番号だけを残す")
  void updatesMaterial() {
    String name = unique("日数を直す花材");
    String id = registerMaterial(name);
    String form = client.get(MATERIALS + "?edit=" + id).body();

    HttpResponse<String> saved =
        client.sendBack(form, MATERIALS, Map.of("name", name, "shelfLifeDays", "4"));

    assertThat(saved.statusCode()).isEqualTo(303);
    assertThat(location(saved)).isEqualTo(MATERIALS + "?saved");
    assertThat(material(id).shelfLifeDays()).isEqualTo(4);
    assertThat(material(id).version()).isEqualTo(2);
    assertThat(log()).contains("op=updateMaterial kind=done material=" + id).doesNotContain(name);
  }

  @Test
  @DisplayName("先に直されていたら、保存せずに、直された日時、今の内容、自分の入力を並べ、今の版で保存し直せる（W25、AC1.1.6）")
  void showsMaterialConflict() {
    String name = unique("先に直された花材");
    String id = registerMaterial(name);
    String form = client.get(MATERIALS + "?edit=" + id).body();
    catalog.updateMaterial(id, name, "4", "1", NOW);

    HttpResponse<String> conflict =
        client.sendBack(form, MATERIALS, Map.of("name", name, "shelfLifeDays", "6"));

    assertThat(conflict.statusCode()).isEqualTo(409);
    assertThat(conflict.body())
        .contains("ほかの人が先に直していました。保存していません", "先に直された日時：12/19 10:00")
        .contains("品質維持日数：4 日", "value=\"6\"", "今の内容を読み込む", "自分の入力で保存し直す");
    assertThat(material(id).shelfLifeDays()).isEqualTo(4);
    assertThat(EntryClient.hiddenValues(conflict.body(), "version")).containsExactly("2");

    HttpResponse<String> again =
        client.sendBack(conflict.body(), MATERIALS, Map.of("name", name, "shelfLifeDays", "6"));

    assertThat(again.statusCode()).isEqualTo(303);
    assertThat(material(id).shelfLifeDays()).isEqualTo(6);
  }

  @Test
  @DisplayName("直す花材が消されていたら、何が起きたかを示して一覧に戻る。正しくない番号も一覧を示す（BR22.2）")
  void showsListWhenMaterialIsGone() {
    String gone = "この花材は、ほかの人が消しました。一覧から選び直してください";

    HttpResponse<String> opened = client.get(MATERIALS + "?edit=no-such-material");
    assertThat(opened.statusCode()).isEqualTo(200);
    assertThat(opened.body()).contains(gone).doesNotContain("name=\"shelfLifeDays\"");

    HttpResponse<String> saved =
        client.submit(
            MATERIALS,
            MATERIALS,
            "materialId",
            "no-such-material",
            "version",
            "1",
            "name",
            "消えた花材",
            "shelfLifeDays",
            "5");
    assertThat(saved.body()).contains(gone).doesNotContain("name=\"shelfLifeDays\"");
  }

  @Test
  @DisplayName("使われていない花材は、確認の窓を開き、「はい、消す」で消して名前を示す（W24、AC1.1.4）")
  void removesUnusedMaterial() {
    String name = unique("消す花材");
    String id = registerMaterial(name);
    String form = client.get(MATERIALS + "?edit=" + id).body();

    HttpResponse<String> checked = client.sendBack(form, MATERIALS + "/remove-check", Map.of());

    assertThat(checked.body())
        .contains("data-opens-now", "花材を消しますか", "消すと、元に戻せません", "消さずに戻る", "はい、消す");
    assertThat(material(id).name()).isEqualTo(name);

    HttpResponse<String> removed = client.sendBack(checked.body(), MATERIALS + "/remove", Map.of());

    assertThat(removed.body()).contains("「" + name + "」を消しました");
    assertThat(catalog.listMaterials()).noneMatch(material -> material.materialId().equals(id));
    assertThat(log()).contains("op=removeMaterial kind=done material=" + id);
  }

  @Test
  @DisplayName("使われている花材は、窓を開かずに、花束の名前、受注の件数、在庫の本数を示す。0 のものは示さない（BR22.1、AC1.1.5）")
  void refusesToRemoveUsedMaterial() {
    String name = unique("使われる花材");
    String id = registerMaterial(name);
    String bouquetName = unique("花材を使う花束");
    bouquet(bouquetName, id, true, PhotoInput.keep());
    inventory.replaceStock(id, List.of(new LotInput("2026-12-18", "3")), 0, NOW);
    String form = client.get(MATERIALS + "?edit=" + id).body();

    HttpResponse<String> checked = client.sendBack(form, MATERIALS + "/remove-check", Map.of());

    assertThat(checked.body())
        .contains(name + "は消せません", "使っている花束：" + bouquetName, "在庫：3 本")
        .doesNotContain("data-opens-now", "受注：", "入荷予定：");
    assertThat(material(id).name()).isEqualTo(name);
  }

  // S6

  @Test
  @DisplayName("花束を直すときは、今の内容、写真、説明、版の番号が欄に入り、「写真を除く」がある（W22、W23）")
  void opensBouquetForEditing() {
    String materialId = registerMaterial(unique("直す花束の花材"));
    String name = unique("直す花束");
    String id =
        bouquet(name, materialId, true, PhotoInput.replace(TestPhotos.jpeg(64, 48), "白い花", false));

    assertThat(client.get(BOUQUETS).body()).contains("href=\"/staff/bouquets?edit=" + id + "\"");
    String form = client.get(BOUQUETS + "?edit=" + id).body();

    assertThat(form)
        .contains("花束を直す", "value=\"" + name + "\"", "value=\"5500\"", "value=\"白い花\"")
        .contains("src=\"/staff/bouquets/" + id + "/photo\"", "写真を除く", "この花束を消す")
        .contains("JPEG、PNG、WebP のどれかで、5 MB までの写真を選べます")
        .contains("loading=\"lazy\"", "width=\"64\"", "height=\"48\"");
    assertThat(EntryClient.hiddenValues(form, "bouquetId")).containsExactly(id);
    assertThat(EntryClient.hiddenValues(form, "version")).containsExactly("1");
    assertThat(EntryClient.hiddenValues(form, "photoChange")).containsExactly("keep");
  }

  @Test
  @DisplayName("新しい花束の枠には、送り直しの印が隠れた欄で入り、押し直しても 1 件だけ保存される（RD27）")
  void registersBouquetOnceWithSubmissionKey() {
    String materialId = registerMaterial(unique("印の花材"));
    String name = unique("印の花束");
    String form = client.get(BOUQUETS + "?add").body();
    List<String> keys = EntryClient.hiddenValues(form, "submissionKey");
    assertThat(keys).singleElement().asString().matches("[0-9a-f-]{36}");
    Map<String, String> entered =
        Map.of(
            "name",
            name,
            "price",
            "3000",
            "materialId",
            materialId,
            "quantity",
            "2",
            "listed",
            "true");

    assertThat(client.sendBack(form, BOUQUETS, entered).statusCode()).isEqualTo(303);
    assertThat(client.sendBack(form, BOUQUETS, entered).statusCode()).isEqualTo(303);

    assertThat(catalog.listBouquets())
        .filteredOn(bouquet -> bouquet.name().equals(name))
        .hasSize(1);
  }

  @Test
  @DisplayName("預けた写真で花束を保存すると写真が付き、預かりを捨てる（W22、SC9）")
  void savesBouquetWithPendingPhoto() {
    String materialId = registerMaterial(unique("写真の花束の花材"));
    String name = unique("写真の花束");
    String form = client.get(BOUQUETS + "?add").body();
    String pendingId = upload(BOUQUETS + "?add", TestPhotos.jpeg(64, 48));

    HttpResponse<String> saved =
        client.sendBack(
            form,
            BOUQUETS,
            Map.of(
                "name",
                name,
                "price",
                "3000",
                "materialId",
                materialId,
                "quantity",
                "2",
                "listed",
                "true",
                "photoChange",
                "replace",
                "pendingPhotoId",
                pendingId,
                "photoDescription",
                "赤い花の写真"));

    assertThat(saved.statusCode()).isEqualTo(303);
    BouquetView bouquet =
        catalog.listBouquets().stream()
            .filter(b -> b.name().equals(name))
            .findFirst()
            .orElseThrow();
    assertThat(bouquet.photo())
        .hasValueSatisfying(photo -> assertThat(photo.description()).isEqualTo("赤い花の写真"));
    assertThat(client.getBytes(UPLOAD + "/" + pendingId).statusCode()).isEqualTo(404);
    assertThat(log())
        .contains("op=registerBouquet kind=done bouquet=" + bouquet.bouquetId() + " photo=yes");
  }

  @Test
  @DisplayName("預かりがないまま写真を取り替えて保存すると、ほかの欄の誤りと一緒に預かりの文を示し、入力を残す（BR20.5、BR22.2）")
  void refusesBouquetWithoutPendingPhoto() {
    String materialId = registerMaterial(unique("預かりの花材"));
    String form = client.get(BOUQUETS + "?add").body();

    HttpResponse<String> refused =
        client.sendBack(
            form,
            BOUQUETS,
            Map.of(
                "name",
                "",
                "price",
                "3000",
                "materialId",
                materialId,
                "quantity",
                "2",
                "listed",
                "true",
                "photoChange",
                "replace",
                "pendingPhotoId",
                "0".repeat(32),
                "photoDescription",
                "説明"));

    assertThat(refused.statusCode()).isEqualTo(200);
    assertThat(refused.body())
        .contains("花束名を入力してください", "写真の預かりが切れました。写真をもう一度選んでください")
        .contains("value=\"3000\"", "value=\"説明\"");
  }

  @Test
  @DisplayName("使えない写真を預けたまま保存すると、写真の理由と案内を示し、預かりは残す（BR20.2、BR22.7）")
  void refusesBouquetWithUnusablePhoto() {
    String materialId = registerMaterial(unique("使えない写真の花材"));
    String form = client.get(BOUQUETS + "?add").body();
    String pendingId = upload(BOUQUETS + "?add", TestPhotos.cut(TestPhotos.jpeg(64, 48), 100));

    HttpResponse<String> refused =
        client.sendBack(
            form,
            BOUQUETS,
            Map.of(
                "name",
                unique("使えない写真の花束"),
                "price",
                "3000",
                "materialId",
                materialId,
                "quantity",
                "2",
                "listed",
                "true",
                "photoChange",
                "replace",
                "pendingPhotoId",
                pendingId,
                "photoDescription",
                "説明"));

    assertThat(refused.body())
        .contains("この写真は読み込めません。別の写真を選んでください。JPEG、PNG、WebP のどれかで、5 MB までの写真を選べます");
    assertThat(EntryClient.hiddenValues(refused.body(), "pendingPhotoId"))
        .containsExactly(pendingId);
  }

  @Test
  @DisplayName("構成の行の誤りは、行と結び付けて種類ごとの文で示す（BR19.3、BR22.1、BR22.2）")
  void showsRecipeErrorsByKind() {
    String materialName = unique("二重の花材");
    String materialId = registerMaterial(materialName);
    HttpResponse<String> refused =
        client.submit(
            BOUQUETS + "?add",
            BOUQUETS,
            "name",
            unique("二重の花束"),
            "price",
            "3000",
            "listed",
            "true",
            "materialId",
            materialId,
            "quantity",
            "1",
            "materialId",
            materialId,
            "quantity",
            "2",
            "materialId",
            "no-such-material",
            "quantity",
            "3");

    assertThat(refused.body())
        .contains("構成の 2 行目：「" + materialName + "」が 2 回入っています。1 つにまとめてください")
        .contains("構成の 3 行目：この花材は、ほかの人が消しました。別の花材を選んでください");
  }

  @Test
  @DisplayName("先に直された花束は、今の内容と写真、自分の入力を並べて示す（W25、AC1.3.5）")
  void showsBouquetConflict() {
    String materialId = registerMaterial(unique("先の変更の花材"));
    String name = unique("先に直された花束");
    String id =
        bouquet(name, materialId, true, PhotoInput.replace(TestPhotos.jpeg(64, 48), "前の写真", false));
    String form = client.get(BOUQUETS + "?edit=" + id).body();
    catalog.updateBouquet(
        id,
        new BouquetInput(
            name,
            "6000",
            List.of(new BouquetInput.Line(materialId, "7")),
            true,
            PhotoInput.keep(),
            ""),
        "1",
        NOW);

    HttpResponse<String> conflict =
        client.sendBack(
            form,
            BOUQUETS,
            Map.of(
                "name",
                name,
                "price",
                "6500",
                "materialId",
                materialId,
                "quantity",
                "5",
                "listed",
                "true",
                "photoDescription",
                "前の写真"));

    assertThat(conflict.statusCode()).isEqualTo(409);
    assertThat(conflict.body())
        .contains("ほかの人が先に直していました。保存していません", "価格：6,000 円", "value=\"6500\"")
        .contains("src=\"/staff/bouquets/" + id + "/photo\"", "自分の入力で保存し直す");
    assertThat(EntryClient.hiddenValues(conflict.body(), "version")).containsExactly("2");
  }

  @Test
  @DisplayName("受注のある花束は消せず、「出さない」にできることを示す。受注のない花束は確認のあとで消え、写真も消える（AC1.3.3、AC1.3.4）")
  void removesBouquetOnlyWithoutOrders() {
    String materialId = registerMaterial(unique("消す花束の花材"));
    String ordered = unique("受注のある花束");
    String orderedId = bouquet(ordered, materialId, true, PhotoInput.keep());
    placeOrder(orderedId, LocalDate.of(2026, 12, 25), NOW);
    String form = client.get(BOUQUETS + "?edit=" + orderedId).body();

    assertThat(client.sendBack(form, BOUQUETS + "/remove-check", Map.of()).body())
        .contains(ordered + "は、受注があるため消せません。商品一覧に「出さない」にできます")
        .doesNotContain("data-opens-now");

    String free = unique("受注のない花束");
    String freeId =
        bouquet(free, materialId, false, PhotoInput.replace(TestPhotos.jpeg(64, 48), "写真", false));
    String freeForm = client.get(BOUQUETS + "?edit=" + freeId).body();
    String checked = client.sendBack(freeForm, BOUQUETS + "/remove-check", Map.of()).body();
    assertThat(checked).contains("data-opens-now", "花束を消しますか");

    assertThat(client.sendBack(checked, BOUQUETS + "/remove", Map.of()).body())
        .contains("「" + free + "」を消しました");
    assertThat(catalog.getBouquet(freeId)).isEmpty();
    assertThat(catalog.getPhoto(freeId)).isEmpty();
  }

  // C1

  @Test
  @DisplayName("商品一覧は、写真のある花束に写真のアドレスと説明を、ない花束に「写真はありません」を示し、写真の中身は入れない（W27、AC2.1.1）")
  void showsPhotosOnStorefront() {
    String materialId = registerMaterial(unique("一覧の花材"));
    String withPhoto =
        bouquet(
            unique("一覧の写真の花束"),
            materialId,
            true,
            PhotoInput.replace(TestPhotos.jpeg(64, 48), "黄色い花束の写真", false));
    bouquet(unique("一覧の写真のない花束"), materialId, true, PhotoInput.keep());
    String hidden =
        bouquet(
            unique("一覧に出さない花束"),
            materialId,
            false,
            PhotoInput.replace(TestPhotos.jpeg(64, 48), "出さない花束の写真", false));

    String page = newClient().get("/").body();

    assertThat(page)
        .contains(
            "src=\"/bouquets/" + withPhoto + "/photo\"", "alt=\"黄色い花束の写真\"", "loading=\"lazy\"")
        .contains("写真はありません")
        .doesNotContain(hidden, "出さない花束の写真", "base64");
  }
}
