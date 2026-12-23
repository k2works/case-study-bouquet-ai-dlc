package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.PhotoFile;
import bouquet.catalog.PhotoInput;
import bouquet.catalog.ProductInput;
import bouquet.catalog.ShopContactInput;
import bouquet.catalog.ShopContacts;
import bouquet.testing.Pictures;
import com.microsoft.playwright.options.FilePayload;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u2")
@DisplayName("写真と店の連絡先の画面（S8、US1.3、US1.6、F14、F15、BR9、BR10）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class PhotoAndContactScreenTest extends ScreenTest {
  private static final byte[] JPEG = Pictures.jpeg(Pictures.fourColors(400, 200));

  private static FilePayload file(String name, String type, byte[] content) {
    return new FilePayload(name, type, content);
  }

  private static void addProduct(PhotoInput photo) {
    addItem("BA001", "バラ 赤", addSupplier("花の市場"), 3);
    app.get(Catalog.class).registerProduct(SATO, "HT001", inputOf("春のブーケ", photo)).value();
  }

  private static ProductInput inputOf(String name, PhotoInput photo) {
    return new ProductInput(name, "", 3300, List.of(new ProductInput.Line("BA001", 4)), photo);
  }

  // ---- 写真 ----

  @Test
  @DisplayName("写真を選ぶと保存の前に小さく見え、保存すると一覧に出る。外すと名称だけになる（AC1.3.1、BR9.4）")
  void attachesAndRemovesPhoto() {
    addProduct(PhotoInput.NONE);
    logIn();
    assertThat(at("row-HT001").locator("img")).hasCount(0);
    at("edit-HT001").click();
    assertThat(page.locator("#photo-hint")).hasText("JPEGか PNG、5MBまで");
    assertThat(at("photo-preview")).isHidden();

    at("photo").setInputFiles(file("花.jpg", "image/jpeg", JPEG));
    assertThat(at("photo-preview")).isVisible();
    at("photoDescription").fill("赤いバラの花束");
    save();

    assertThat(at("notice")).containsText("商品 HT001 を変更しました。");
    var image = at("row-HT001").locator("img");
    assertThat(image).hasAttribute("loading", "lazy");
    assertThat(image).hasJSProperty("complete", true);
    assertThat(image.evaluate("image => image.decode().then(() => image.naturalWidth)"))
        .isEqualTo(320);

    at("edit-HT001").click();
    assertThat(at("current-photo")).isVisible();
    assertThat(at("photoDescription")).hasValue("赤いバラの花束");
    // 代わりの文は、説明があれば説明、なければ商品の名称（NFR11.5）。
    assertThat(at("current-photo")).hasAttribute("alt", "赤いバラの花束");
    at("photoDescription").fill("");
    save();
    at("edit-HT001").click();
    assertThat(at("current-photo")).hasAttribute("alt", "春のブーケ");
    at("removePhoto").check();
    save();
    assertThat(at("notice")).containsText("商品 HT001 を変更しました。");
    assertThat(at("row-HT001").locator("img")).hasCount(0);
    assertThat(app.get(Catalog.class).findProduct("HT001").orElseThrow().photoDescription())
        .isNull();
  }

  @Test
  @DisplayName("形式と大きさが合わない写真は、送る前にその場で知らせる（F14、BR9.1）")
  void checksPhotoBeforeSending() {
    addProduct(PhotoInput.NONE);
    logIn();
    page.navigate("/basic-info/products/HT001/edit");

    at("photo").setInputFiles(file("花.gif", "image/gif", Pictures.ascii("GIF89a")));
    assertThat(page.locator("#photo-error")).hasText("JPEGか PNGの写真を選んでください。");
    at("photo").setInputFiles(file("花.jpg", "image/jpeg", new byte[7 * 1024 * 1024 + 1]));
    assertThat(page.locator("#photo-error")).hasText("写真は 5MBまでです。選んだ写真は 8MBです。");
    assertThat(at("photo-preview")).isHidden();

    at("photo").setInputFiles(file("花.jpg", "image/jpeg", JPEG));
    assertThat(page.locator("#photo-error")).hasCount(0);
    assertThat(at("photo-preview")).isVisible();
  }

  @Test
  @DisplayName("ほかの項目の誤りで戻ったら、写真を選び直すことを示す。先に変わっていたら写真も並べる（F14、BR1.5）")
  void asksToChoosePhotoAgain() {
    addProduct(new PhotoInput("", false, new PhotoFile(JPEG)));
    logIn();
    page.navigate("/basic-info/products/HT001/edit");
    at("photo").setInputFiles(file("花.jpg", "image/jpeg", JPEG));
    at("priceIncludingTax").fill("-1");
    save();
    assertThat(at("photo-lost")).hasText("写真をもう一度選んでください。");
    assertThat(at("current-photo")).isVisible();

    app.get(Catalog.class)
        .changeProduct(SATO, "HT001", 1, inputOf("夏のブーケ", new PhotoInput("", true, null)))
        .value();
    at("photo").setInputFiles(file("花.jpg", "image/jpeg", JPEG));
    at("priceIncludingTax").fill("3500");
    save();
    assertThat(at("conflict-photo").locator("th, td")).hasText(new String[] {"写真", "写真なし", "写真あり"});
    assertThat(at("conflict-status").locator("th, td")).hasText(new String[] {"状態", "使用中", "使用中"});
    assertThat(page.locator("main")).containsText("写真をもう一度選んでください。");
  }

  @Test
  @DisplayName("写真の中身がなくなっていたら、同じ大きさの枠に商品の名称を出す（BR9.6）")
  void showsNameWhenPhotoIsMissing() {
    addProduct(new PhotoInput("", false, new PhotoFile(JPEG)));
    logIn();
    var frame = at("row-HT001").locator(".photo-frame");
    assertThat(frame.locator("img")).isVisible();
    var before = Objects.requireNonNull(frame.boundingBox());

    page.route("**/product-photos/**", route -> route.abort());
    page.reload();

    assertThat(frame).containsText("春のブーケ");
    assertThat(frame.locator("img")).isHidden();
    var after = Objects.requireNonNull(frame.boundingBox());
    assertThat(after.width).isEqualTo(before.width);
    assertThat(after.height).isEqualTo(before.height);
  }

  // ---- 店の連絡先 ----

  @Test
  @DisplayName("店の連絡先を登録すると、入力に合わせて得意先向けの見え方が変わり、保存が残る（AC1.6.1、AC1.6.2、F15）")
  void savesShopContact() {
    logIn();
    at("tab-shop-contact").click();
    assertThat(at("empty")).hasText("店の連絡先がまだ登録されていません。");
    assertThat(page.locator("main")).containsText("得意先向けのすべての画面の下に出ます");

    field("電話番号 (必須)").fill("０３－００００－００００");
    field("受付時間 (必須)").fill("10:00〜18:00");
    assertThat(at("contact-preview")).hasText("お問い合わせ 03-0000-0000（10:00〜18:00）");
    save();

    assertThat(at("notice")).containsText("店の連絡先を保存しました。");
    assertThat(at("phoneNumber")).hasValue("03-0000-0000");
    assertThat(at("empty")).hasCount(0);
    save();
    assertThat(at("notice")).containsText("変更はありません。");
  }

  @Test
  @DisplayName("電話番号と受付時間の誤りをまとめて示し、初めての登録が重なったら、先の値と並べる（BR10.1、BR10.2）")
  void explainsShopContactErrors() {
    logIn();
    page.navigate("/basic-info/shop-contact");
    at("phoneNumber").fill("03-0000");
    save();
    assertThat(at("error-summary")).containsText("電話番号は、数字 10桁か 11桁で入れてください。");
    assertThat(at("error-summary")).containsText("受付時間を入れてください。");
    assertThat(at("phoneNumber")).hasValue("03-0000");

    app.get(ShopContacts.class)
        .save(SATO, null, new ShopContactInput("03-1111-1111", "9:00〜17:00"))
        .value();
    at("phoneNumber").fill("03-0000-0000");
    at("receptionHours").fill("10:00〜18:00");
    save();
    assertThat(at("conflict")).containsText("佐藤さんが 9:15 に変更しました。");
    assertThat(at("conflict-phoneNumber").locator("th, td"))
        .hasText(new String[] {"電話番号", "03-1111-1111", "03-0000-0000"});
    at("start-over").click();
    assertThat(at("phoneNumber")).hasValue("03-1111-1111");
  }
}
