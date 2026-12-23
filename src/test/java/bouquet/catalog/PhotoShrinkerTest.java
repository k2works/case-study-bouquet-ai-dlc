package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.FieldError;
import bouquet.shared.database.BusyException;
import bouquet.shared.database.ConcurrencyLimit;
import bouquet.testing.Pictures;
import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("u2")
@DisplayName("写真の確かめと縮小（BR9.1、BR9.2、NFR3.10、NFR3.11、NFR4.5）")
class PhotoShrinkerTest {
  private static final int MAX_BYTES = 5_242_880;
  private static final String WRONG_FORMAT = "JPEGか PNGの写真を選んでください。";
  private static final String TOO_MANY_PIXELS = "写真の画素が多すぎます。小さくしてから選んでください。";
  private static final String UNREADABLE = "この写真は読み込めませんでした。別の写真を選んでください。";

  private static final byte[] SMALL_JPEG = Pictures.jpeg(Pictures.fourColors(40, 20));
  private static final byte[] SMALL_PNG = Pictures.png(Pictures.fourColors(40, 20));

  private final PhotoShrinker shrinker = new PhotoShrinker();

  @Nested
  @DisplayName("広げる前の確かめ")
  class Check {
    @Test
    @DisplayName("形式は、初めの数バイトで決める。画像の形でなければ断る")
    void decidesFormatByContent() {
      assertThat(check(SMALL_JPEG).value().format()).isEqualTo(PhotoFormat.JPEG);
      assertThat(check(SMALL_PNG).value().format()).isEqualTo(PhotoFormat.PNG);
      for (var other : List.of("", "GIF89a...", "<html></html>", "\u00ff\u00d8", "\u0089PN")) {
        assertThat(errorOf(Pictures.ascii(other))).as(other).isEqualTo(WRONG_FORMAT);
      }
    }

    @Test
    @DisplayName("ちょうど 5,242,880 バイトは受け付け、1 バイト超えたら、切り上げた MB を示して断る")
    void limitsBytes() {
      // 画像の後ろに付けた分も、大きさに数える。
      assertThat(check(Arrays.copyOf(SMALL_JPEG, MAX_BYTES)).isDone()).isTrue();
      assertThat(errorOf(Arrays.copyOf(SMALL_JPEG, MAX_BYTES + 1)))
          .isEqualTo("写真は 5MBまでです。選んだ写真は 6MBです。");
      assertThat(errorOf(Arrays.copyOf(SMALL_JPEG, 8 * 1024 * 1024)))
          .isEqualTo("写真は 5MBまでです。選んだ写真は 8MBです。");
    }

    @ParameterizedTest
    @CsvSource({
      "10000, 5000, true",
      "10000, 5001, false",
      "20000, 2500, true",
      "20001, 1, false",
      "1, 20001, false",
      "65535, 65535, false"
    })
    @DisplayName("名乗る画素が 5,000 万を超えるか、どちらかの辺が 20,000 を超えたら、広げずに断る")
    void limitsPixels(int width, int height, boolean isAccepted) {
      for (var file :
          List.of(
              Pictures.jpegClaiming(SMALL_JPEG, width, height),
              Pictures.pngClaiming(SMALL_PNG, width, height))) {
        var result = check(file);
        assertThat(result.isDone()).isEqualTo(isAccepted);
        if (!isAccepted) {
          assertThat(errorOf(file)).isEqualTo(TOO_MANY_PIXELS);
        }
      }
    }

    @Test
    @DisplayName("途中で切れたもの、つなぎ目の長さがおかしいもの、縦か横が 0 のものを断る")
    void rejectsBrokenFiles() {
      for (var file : List.of(SMALL_JPEG, SMALL_PNG)) {
        for (var length : new int[] {12, 30, file.length / 2, file.length - 2}) {
          assertThat(errorOf(Arrays.copyOf(file, length))).as("長さ " + length).isEqualTo(UNREADABLE);
        }
      }
      assertThat(errorOf(Pictures.jpegClaiming(SMALL_JPEG, 40, 0))).isEqualTo(UNREADABLE);
      assertThat(errorOf(Pictures.pngClaiming(SMALL_PNG, 0, 20))).isEqualTo(UNREADABLE);
      assertThat(errorOf(Pictures.pngClaiming(SMALL_PNG, -5, 20))).isEqualTo(UNREADABLE);
      var negativeLength = SMALL_PNG.clone();
      negativeLength[33] = (byte) 0xFF;
      assertThat(errorOf(negativeLength)).isEqualTo(UNREADABLE);
    }

    @Test
    @DisplayName("とても多くの回数に分けて書かれた JPEG は、時間がかかりすぎるため断る")
    void limitsScans() {
      var progressive = Pictures.jpeg(Pictures.fourColors(40, 20), 0.9f, true);
      assertThat(check(progressive).value().scans()).isBetween(2, 20);
      var end = progressive.length - 2;
      var scan = Pictures.jpegSegment(0xDA, new byte[] {1, 1, 0, 0, 0, 0});
      var scans = IntStream.range(0, 100).mapToObj(i -> scan).toArray(byte[][]::new);
      var many =
          Pictures.concat(
              Pictures.slice(progressive, 0, end),
              Pictures.concat(scans),
              Pictures.slice(progressive, end, progressive.length));

      assertThat(errorOf(many)).isEqualTo(UNREADABLE);
    }
  }

  @Nested
  @DisplayName("向きを直して縮める")
  class Shrink {
    @ParameterizedTest
    @CsvSource({
      "1, RGBW", "2, GRWB", "3, WBGR", "4, BWRG", "5, RBGW", "6, BRWG", "7, WGBR", "8, GWRB",
      "0, RGBW", "9, RGBW"
    })
    @DisplayName("付いた向き 8 通りのとおりに直す。知らない番号なら直さない")
    void correctsOrientation(int orientation, String corners) {
      var file = Pictures.withCameraInformation(SMALL_JPEG, orientation);

      var shrunk = shrink(file);

      var isTurned = orientation >= 5 && orientation <= 8;
      for (var photo : List.of(shrunk.large(), shrunk.small())) {
        var image = Pictures.read(photo.toBytes());
        assertThat(List.of(image.getWidth(), image.getHeight()))
            .isEqualTo(isTurned ? List.of(20, 40) : List.of(40, 20));
        assertThat(cornersOf(image)).isEqualTo(corners);
      }
    }

    @Test
    @DisplayName("向きの情報がおかしくても、向きがないものとして受け付ける")
    void ignoresBrokenOrientation() {
      var exif = Pictures.exif(6);
      var farAway = exif.clone();
      farAway[10] = 0x7F;
      var manyEntries = exif.clone();
      manyEntries[14] = (byte) 0xFF;
      for (var broken :
          List.of(
              Pictures.ascii("Exif\0\0"),
              Pictures.slice(exif, 0, 20),
              Pictures.ascii("Exif\0\0XX123456"),
              farAway)) {
        assertThat(check(Pictures.withExif(SMALL_JPEG, broken)).value().orientation()).isEqualTo(1);
      }
      // 数がおかしくても、その前に読めた向きは使える。途中で読めなくなっても失敗にしない。
      assertThat(check(Pictures.withExif(SMALL_JPEG, manyEntries)).isDone()).isTrue();
      assertThat(check(Pictures.withExif(SMALL_JPEG, exif)).value().orientation()).isEqualTo(6);
    }

    @ParameterizedTest
    @CsvSource({
      "1600, 100, 1600, 100, 320, 20",
      "1601, 801, 1600, 800, 320, 160",
      "300, 200, 300, 200, 300, 200",
      "800, 3200, 400, 1600, 80, 320",
      "4000, 3000, 1600, 1200, 320, 240",
      "5000, 1, 1600, 1, 320, 1"
    })
    @DisplayName("長い辺を 1,600 と 320 に縮め、比を保つ。小さい写真は引き伸ばさない")
    void shrinks(
        int width, int height, int largeWidth, int largeHeight, int smallWidth, int smallHeight) {
      var picture = Pictures.fourColors(width, height);
      for (var file : List.of(Pictures.jpeg(picture), Pictures.png(picture))) {
        var shrunk = shrink(file);

        var large = Pictures.read(shrunk.large().toBytes());
        var small = Pictures.read(shrunk.small().toBytes());
        assertThat(List.of(large.getWidth(), large.getHeight()))
            .containsExactly(largeWidth, largeHeight);
        assertThat(List.of(small.getWidth(), small.getHeight()))
            .containsExactly(smallWidth, smallHeight);
        if (largeHeight > 1) {
          assertThat(cornersOf(large)).isEqualTo("RGBW");
          assertThat(cornersOf(small)).isEqualTo("RGBW");
        }
      }
    }

    @Test
    @DisplayName("形式を変えずに保存し、小さい写真はいつも JPEG で、透けた所を白にする")
    void keepsFormat() {
      var transparent = new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB);
      transparent.setRGB(20, 10, Color.RED.getRGB());

      var png = shrink(Pictures.png(transparent));
      var jpeg = shrink(SMALL_JPEG);

      assertThat(check(png.large().toBytes()).value().format()).isEqualTo(PhotoFormat.PNG);
      assertThat(Pictures.read(png.large().toBytes()).getRGB(0, 0) >>> 24).isZero();
      assertThat(check(png.small().toBytes()).value().format()).isEqualTo(PhotoFormat.JPEG);
      assertThat(letterOf(Pictures.read(png.small().toBytes()).getRGB(1, 1))).isEqualTo("W");
      assertThat(check(jpeg.large().toBytes()).value().format()).isEqualTo(PhotoFormat.JPEG);
    }

    @ParameterizedTest
    @MethodSource("bouquet.catalog.PhotoShrinkerTest#kindsOfPictures")
    @DisplayName("色の持ち方が違う画像でも、色を変えずに読める")
    void readsKindsOfPictures(String name, byte[] file) {
      assertThat(cornersOf(Pictures.read(shrink(file).large().toBytes()))).isEqualTo("RGBW");
    }

    @Test
    @DisplayName("標準と違う色の決まりが付いた JPEG は、標準の色に直す")
    void convertsColors() {
      // 明るさに比例した値（リニア）の灰色 55 は、標準の色ではおよそ 128 になる。
      var linear = ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB);
      var raw = new BufferedImage(40, 20, BufferedImage.TYPE_3BYTE_BGR);
      var graphics = raw.createGraphics();
      graphics.setColor(new Color(55, 55, 55));
      graphics.fillRect(0, 0, 40, 20);
      graphics.dispose();
      var plain = Pictures.jpeg(raw, 1, false);
      var profile = Pictures.concat(Pictures.ascii("ICC_PROFILE\0\1\1"), linear.getData());
      var file =
          Pictures.concat(
              Pictures.slice(plain, 0, 2),
              Pictures.jpegSegment(0xE2, profile),
              Pictures.slice(plain, 2, plain.length));

      var large = Pictures.read(shrink(file).large().toBytes());

      assertThat(new ICC_ColorSpace(linear).getNumComponents()).isEqualTo(3);
      assertThat(new Color(large.getRGB(20, 10)).getGreen()).isBetween(118, 138);
    }
  }

  @Nested
  @DisplayName("残さないものと、細工したファイル")
  class Safety {
    @Test
    @DisplayName("撮った場所、機種、説明の文、画像の後ろに付けたものを、どちらの写真にも残さない")
    void dropsInformation() {
      var html = Pictures.ascii("<script>" + Pictures.SECRET + "</script>");
      var jpeg = Pictures.concat(Pictures.withCameraInformation(SMALL_JPEG, 1), html);
      var png =
          Pictures.concat(
              Pictures.withPngChunk(
                  Pictures.withPngChunk(
                      SMALL_PNG, "tEXt", Pictures.ascii("Comment\0" + Pictures.SECRET)),
                  "eXIf",
                  Pictures.ascii(Pictures.SECRET)),
              html);

      for (var file : List.of(jpeg, png)) {
        var shrunk = shrink(file);
        for (var photo : List.of(shrunk.large(), shrunk.small())) {
          var text = new String(photo.toBytes(), StandardCharsets.ISO_8859_1);
          assertThat(text).doesNotContain("SECRET", "Exif", "eXIf", "tEXt", "<script>", "http:");
        }
      }
    }

    @Test
    @DisplayName("圧縮した大きな説明の文は、広げずに飛ばす")
    void skipsHugeText() {
      var file = SMALL_PNG;
      var text = Pictures.hugeCompressedText(512);
      for (var i = 0; i < 8; i++) {
        file = Pictures.withPngChunk(file, "zTXt", text);
      }

      var checked = check(file).value();

      // 広げると 4 GB になる。
      assertThat(file.length).isBetween(3_000_000, MAX_BYTES);
      assertThat(checked.pixels().size()).isLessThanOrEqualTo(SMALL_PNG.length);
      assertThat(shrinker.shrink(checked).isDone()).isTrue();
    }

    @Test
    @DisplayName("画素の中身が足りないか壊れていたら、入力の誤りとして断る")
    void rejectsBrokenPixels() {
      var claiming = Pictures.pngClaiming(SMALL_PNG, 4000, 3000);
      var broken = Pictures.jpeg(Pictures.fourColors(40, 20));
      // 縮めた値の表（DHT）の中身を、ありえない値にする。
      for (var i = 2; i < broken.length - 1; i++) {
        if ((broken[i] & 0xFF) == 0xFF && (broken[i + 1] & 0xFF) == 0xC4) {
          Arrays.fill(broken, i + 5, i + 21, (byte) 0xF0);
        }
      }

      for (var file : List.of(claiming, broken)) {
        assertThat(shrinker.shrink(check(file).value()).refusal().fieldErrors())
            .containsExactly(new FieldError("photo", UNREADABLE));
      }
    }

    @Test
    @DisplayName("縮める処理は 1 枚ずつ。空きが時間内に出なければ、混んでいると伝える")
    void shrinksOneByOne() throws Exception {
      var limit = new ConcurrencyLimit(1, Duration.ofMillis(100));
      var busy = new PhotoShrinker(limit);
      var checked = busy.check(new PhotoFile(SMALL_JPEG)).value();
      var started = new CountDownLatch(1);
      var finish = new CountDownLatch(1);
      var other =
          CompletableFuture.runAsync(() ->
              limit.run(() -> {
                started.countDown();
                return awaitQuietly(finish);
              }));
      started.await();

      assertThatThrownBy(() -> busy.shrink(checked)).isInstanceOf(BusyException.class);

      finish.countDown();
      other.join();
      assertThat(busy.shrink(checked).isDone()).isTrue();
    }
  }

  static Stream<Arguments> kindsOfPictures() {
    var colors = Pictures.fourColors(40, 20);
    return Stream.of(
        Arguments.of("少しずつ鮮明になる JPEG", Pictures.jpeg(colors, 0.9f, true)),
        Arguments.of("色を間引かず、Exif だけを持つ JPEG", exifOnly(Pictures.jpeg(colors))),
        Arguments.of("パレットを使う PNG", Pictures.png(copy(colors, BufferedImage.TYPE_BYTE_INDEXED))),
        Arguments.of("透けた所を持てる PNG", Pictures.png(copy(colors, BufferedImage.TYPE_INT_ARGB))));
  }

  /** 標準の印（JFIF）を外し、Exif だけにする。カメラが作る形に多い。 */
  private static byte[] exifOnly(byte[] jpeg) {
    return Pictures.concat(
        Pictures.slice(jpeg, 0, 2),
        Pictures.jpegSegment(0xE1, Pictures.exif(1)),
        Pictures.slice(jpeg, 20, jpeg.length));
  }

  private static BufferedImage copy(BufferedImage image, int type) {
    var copy = new BufferedImage(image.getWidth(), image.getHeight(), type);
    var graphics = copy.createGraphics();
    graphics.drawImage(image, 0, 0, null);
    graphics.dispose();
    return copy;
  }

  private static boolean awaitQuietly(CountDownLatch latch) {
    try {
      latch.await();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return true;
  }

  private bouquet.shared.Result<CheckedPhoto> check(byte[] file) {
    return shrinker.check(new PhotoFile(file));
  }

  private ShrunkPhoto shrink(byte[] file) {
    return shrinker.shrink(check(file).value()).value();
  }

  private String errorOf(byte[] file) {
    var result = check(file);
    if (result.isDone()) {
      return "断られていない";
    }
    var error = result.refusal().fieldErrors().getFirst();
    assertThat(error.field()).isEqualTo("photo");
    return error.message();
  }

  /** 四隅の少し内側の色を、左上、右上、左下、右下の順に並べる。 */
  private static String cornersOf(BufferedImage image) {
    var width = image.getWidth();
    var height = image.getHeight();
    return letterOf(image.getRGB(width / 5, height / 5))
        + letterOf(image.getRGB(width * 4 / 5, height / 5))
        + letterOf(image.getRGB(width / 5, height * 4 / 5))
        + letterOf(image.getRGB(width * 4 / 5, height * 4 / 5));
  }

  private static String letterOf(int rgb) {
    var color = new Color(rgb);
    var isRed = color.getRed() > 170;
    var isGreen = color.getGreen() > 170;
    var isBlue = color.getBlue() > 170;
    if (isRed && isGreen && isBlue) {
      return "W";
    }
    return (isRed ? "R" : "") + (isGreen ? "G" : "") + (isBlue ? "B" : "");
  }
}
