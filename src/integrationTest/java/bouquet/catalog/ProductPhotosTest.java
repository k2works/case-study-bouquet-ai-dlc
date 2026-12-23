package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Change;
import bouquet.shared.FieldError;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.Pictures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("商品の保存と写真（US1.3、BR9.3、BR9.4、BR9.6、NFR7.3、NFR9.5）")
class ProductPhotosTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final byte[] JPEG =
      Pictures.withCameraInformation(Pictures.jpeg(Pictures.fourColors(800, 400)), 1);
  private static final byte[] PNG = Pictures.png(Pictures.fourColors(60, 40));

  @TempDir private static Path directory;
  @TempDir private static Path logs;

  private static JdbcClient owner;
  private static TestApp app;
  private static Catalog catalog;
  private static ProductPhotos photos;

  @BeforeAll
  static void start() throws IOException {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app =
        TestApp.withoutWeb(
            database.app(),
            new TestClock("2026-04-06T00:20:00Z"),
            "bouquet.photo-directory=" + directory.resolve("photos"),
            "bouquet.log-directory=" + logs);
    catalog = app.get(Catalog.class);
    photos = app.get(ProductPhotos.class);
    Files.createDirectories(directory.resolve("photos"));
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() throws IOException {
    for (var name : filesIn()) {
      Files.delete(directory.resolve("photos").resolve(name));
    }
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 3);
  }

  @Test
  @DisplayName("写真を付けて登録でき、縮めた大きい写真と小さい写真を読める。撮った場所は残らない")
  void registersWithPhoto() {
    var saved = register(photo("赤いバラ", false, JPEG)).value();

    assertThat(saved.photoDescription()).isEqualTo("赤いバラ");
    var photoId = photoIdOf(saved);
    var large = photos.read(photoId, PhotoSize.LARGE).orElseThrow();
    var small = photos.read(photoId, PhotoSize.SMALL).orElseThrow();
    assertThat(large.contentType()).isEqualTo("image/jpeg");
    assertThat(Pictures.read(large.file().toBytes()).getWidth()).isEqualTo(800);
    assertThat(Pictures.read(small.file().toBytes()).getWidth()).isEqualTo(320);
    assertThat(new String(large.file().toBytes(), java.nio.charset.StandardCharsets.ISO_8859_1))
        .doesNotContain(Pictures.SECRET);
    assertThat(catalog.findProduct("HT001").orElseThrow()).isEqualTo(saved);
    assertThat(lastContent()).contains("写真を付けた").contains("写真の説明: 赤いバラ");
  }

  @Test
  @DisplayName("写真はなくても登録でき、写真を選ばずに保存すると、今の写真のままになる")
  void keepsPhotoUnlessChosen() {
    assertThat(register(PhotoInput.NONE).value().photo()).isNull();
    var withPhoto = change(1, photo("", false, PNG)).value();
    assertThat(withPhoto.isChanged()).isTrue();
    assertThat(withPhoto.value().version()).isEqualTo(2);
    assertThat(withPhoto.value().photoDescription()).isNull();

    var same = change(2, photo("", false, null)).value();
    var described = change(2, photo("青い花", false, null)).value();

    assertThat(same.isChanged()).isFalse();
    assertThat(described.value().photo()).isEqualTo(withPhoto.value().photo());
    assertThat(lastContent()).isEqualTo("商品を変えた（写真の説明: なし → 青い花）");
    assertThat(
            photos.read(photoIdOf(described.value()), PhotoSize.LARGE).orElseThrow().contentType())
        .isEqualTo("image/png");
    assertThat(
            photos.read(photoIdOf(described.value()), PhotoSize.SMALL).orElseThrow().contentType())
        .isEqualTo("image/jpeg");
  }

  @Test
  @DisplayName("写真を替えると、前の写真はすぐ読めなくなり、外れた時刻が付く")
  void replacesPhoto() {
    var before = photoIdOf(register(photo("前", false, JPEG)).value());

    var after = photoIdOf(change(1, photo("前", true, PNG)).value().value());

    assertThat(after).isNotEqualTo(before);
    assertThat(photos.read(before, PhotoSize.LARGE)).isEmpty();
    assertThat(photos.read(after, PhotoSize.LARGE)).isPresent();
    assertThat(detached()).containsExactly(before);
    assertThat(lastContent()).isEqualTo("商品を変えた（写真を変えた）");
  }

  @Test
  @DisplayName("写真を外すと、説明も空になる")
  void removesPhoto() {
    var before = photoIdOf(register(photo("前", false, JPEG)).value());

    var after = change(1, photo("前", true, null)).value().value();

    assertThat(after.photo()).isNull();
    assertThat(after.photoDescription()).isNull();
    assertThat(photos.read(before, PhotoSize.SMALL)).isEmpty();
    assertThat(detached()).containsExactly(before);
    assertThat(lastContent()).isEqualTo("商品を変えた（写真を外した）");
  }

  @Test
  @DisplayName("写真のない商品に説明は付けられず、説明は 100 文字まで")
  void checksDescription() {
    assertThat(errorsOf(register(photo("説明だけ", false, null))))
        .containsExactly(new FieldError("photoDescription", "写真を選ぶか、写真の説明を空にしてください。"));
    assertThat(errorsOf(register(photo("あ".repeat(101), false, JPEG))))
        .containsExactly(new FieldError("photoDescription", "100文字までで入れてください。"));
    assertThat(register(photo("あ".repeat(100), false, JPEG)).isDone()).isTrue();
  }

  @Test
  @DisplayName("ほかの項目と写真の誤りはまとめて返し、写真を置かない。登録済みのコードでも置かない")
  void storesNothingForInvalidInput() throws IOException {
    var input =
        new ProductInput("", "", 3300, List.of(line()), photo("", false, Pictures.ascii("GIF89a")));

    assertThat(errorsOf(catalog.registerProduct(SATO, "HT001", input)))
        .extracting(FieldError::field)
        .containsExactly("name", "photo");

    register(PhotoInput.NONE).value();
    assertThat(register(photo("", false, JPEG)).refusal().reason())
        .isEqualTo(Catalog.DUPLICATE_CODE);
    assertThat(change(9, photo("", false, JPEG)).refusal().reason())
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(filesIn()).isEmpty();
  }

  @Test
  @DisplayName("写真を置けなければ、商品も保存せず、前の写真が残る。原因は動作の記録に残る")
  void savesNothingWithoutPhoto() throws IOException {
    var before = photoIdOf(register(photo("前", false, JPEG)).value());
    var place = directory.resolve("photos");
    var moved = directory.resolve("moved");
    Files.move(place, moved);
    try {
      var refusal = change(1, photo("後", false, PNG)).refusal();
      assertThat(refusal.reason()).isEqualTo(ProductPhotos.NOT_SAVED);
      // 置き場所がないときは、情報があっても、ない写真として扱う。
      assertThat(photos.read(before, PhotoSize.LARGE)).isEmpty();
    } finally {
      Files.move(moved, place);
    }

    var product = catalog.findProduct("HT001").orElseThrow();
    assertThat(product.photo()).isEqualTo(before);
    assertThat(product.version()).isEqualTo(1);
    assertThat(photos.read(before, PhotoSize.LARGE)).isPresent();
    var log = TestLog.read(logs);
    assertThat(log.last("photo.store-failed").get("level").asString()).isEqualTo("ERROR");
    assertThat(log.last("photo.store-failed").get("photoId").asString()).hasSize(32);
    assertThat(log.last("photo.missing").get("level").asString()).isEqualTo("WARN");
    assertThat(log.last("photo.missing").get("photoId").asString()).isEqualTo(before);
  }

  @Test
  @DisplayName("写真を置いた後に商品を保存できなければ、写真はどの商品にも付かない")
  void attachesNothingWhenSavingFails() throws IOException {
    var before = photoIdOf(register(photo("前", false, JPEG)).value());
    var stored = filesIn().size();
    owner.sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
    try {
      assertThatThrownBy(() -> change(1, photo("後", false, PNG)))
          .isInstanceOf(DataAccessException.class);
    } finally {
      owner.sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
    }

    assertThat(catalog.findProduct("HT001").orElseThrow().photo()).isEqualTo(before);
    assertThat(detached()).isEmpty();
    assertThat(owner.sql("SELECT count(*) FROM product_photo").query(Integer.class).single())
        .isEqualTo(1);
    // 置いたファイルは残り、31 日後の片付けが消す（BR9.5）。
    assertThat(filesIn()).hasSize(stored + 2);
  }

  @Test
  @DisplayName("ない番号や、番号の形でない文字では、何も読めない")
  void readsOnlyAttachedPhotos() {
    assertThat(photos.read("a".repeat(32), PhotoSize.LARGE)).isEmpty();
    assertThat(photos.read("../../etc/passwd", PhotoSize.LARGE)).isEmpty();
  }

  // ---- 道具 ----

  private static PhotoInput photo(String description, boolean isRemoved, byte @Nullable [] file) {
    return new PhotoInput(description, isRemoved, file == null ? null : new PhotoFile(file));
  }

  private static ProductInput.Line line() {
    return new ProductInput.Line("BA001", 4);
  }

  private static ProductInput input(PhotoInput photo) {
    return new ProductInput("春のブーケ", "", 3300, List.of(line()), photo);
  }

  private static Result<ProductRecord> register(PhotoInput photo) {
    return catalog.registerProduct(SATO, "HT001", input(photo));
  }

  private static Result<Change<ProductRecord>> change(int readVersion, PhotoInput photo) {
    return catalog.changeProduct(SATO, "HT001", readVersion, input(photo));
  }

  private static String photoIdOf(ProductRecord product) {
    var photo = product.photo();
    assertThat(photo).matches("[0-9a-f]{32}");
    return photo == null ? "" : photo;
  }

  private static List<FieldError> errorsOf(Result<?> result) {
    return result.refusal().fieldErrors();
  }

  private static List<String> detached() {
    return owner
        .sql("SELECT photo_id FROM product_photo WHERE detached_at = '2026-04-06T00:20:00Z'")
        .query(String.class)
        .list();
  }

  private static String lastContent() {
    return LoggedOperation.readAll(owner).getLast().content();
  }

  private static List<String> filesIn() throws IOException {
    try (var files = Files.list(directory.resolve("photos"))) {
      return files.map(file -> file.getFileName().toString()).toList();
    }
  }
}
