package com.example.bouquet.productcatalog.domain;

import static com.example.bouquet.TestPhotos.concat;
import static com.example.bouquet.TestPhotos.cut;
import static com.example.bouquet.TestPhotos.flip;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.shared.FieldError;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("写真の確かめ")
class PhotoCheckTest {

  private static final FieldError FORMAT = FieldError.photoFormat();
  private static final FieldError TOO_LARGE = FieldError.photoTooLarge(5_000_000);
  private static final FieldError TOO_MANY_PIXELS = FieldError.photoTooLarge(50_000_000);
  private static final FieldError TOO_MANY_PROGRESSIVE_PIXELS =
      FieldError.photoTooLarge(10_000_000);
  private static final FieldError UNREADABLE = FieldError.photoUnreadable();

  private final PhotoCheck check = new PhotoCheck();

  @Test
  @DisplayName("JPEG、PNG、WebP の VP8、VP8L、VP8X は、形式と幅と高さを返す（BR20.1、AC1.2.7）")
  void acceptsEveryFormat() {
    assertThat(check.check(TestPhotos.jpeg(64, 48), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.JPEG, 64, 48));
    assertThat(check.check(TestPhotos.png(40, 30), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.PNG, 40, 30));
    assertThat(check.check(TestPhotos.webpLossy(320, 240), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.WEBP, 320, 240));
    assertThat(check.check(TestPhotos.webpLossless(16383, 2), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.WEBP, 16383, 2));
    assertThat(check.check(TestPhotos.webpExtended(1000, 800), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.WEBP, 1000, 800));
  }

  @Test
  @DisplayName("形式は先頭の印で決める。名前だけ「.jpg」の PDF や、空のファイルは photoFormat（BR20.1、AC1.2.8）")
  void decidesFormatByContent() {
    byte[] pdf = "%PDF-1.4 架空の文書".getBytes(StandardCharsets.UTF_8);

    assertThat(errors(check.check(pdf, false))).containsExactly(FORMAT);
    assertThat(errors(check.check(new byte[0], false))).containsExactly(FORMAT);
    assertThat(errors(check.check("RIFF0000AVI ".getBytes(StandardCharsets.US_ASCII), false)))
        .containsExactly(FORMAT);
  }

  @Test
  @DisplayName("5,000,000 バイトちょうどは通り、5,000,001 バイトは断る。形式も違えば両方を返す（BR20.1）")
  void limitsBytes() {
    byte[] exact = TestPhotos.pngOfSize(5_000_000);
    byte[] over = TestPhotos.pngOfSize(5_000_001);

    assertThat(exact).hasSize(5_000_000);
    assertThat(check.check(exact, false)).isInstanceOf(PhotoCheckResult.Ok.class);
    assertThat(errors(check.check(over, false))).containsExactly(TOO_LARGE);
    assertThat(errors(check.check(new byte[5_000_001], false))).containsExactly(FORMAT, TOO_LARGE);
  }

  @Test
  @DisplayName("幅と高さを掛けた画素数が 5,000 万を超えると、読み解かずに断る（BR20.1、Q8）")
  void limitsPixelsBeforeDecoding() {
    PhotoCheck neverDecodes =
        new PhotoCheck((bytes, dimensions) -> {
          throw new AssertionError("読み解いてはいけない");
        });

    assertThat(errors(neverDecodes.check(TestPhotos.pngHeaderOnly(10_000, 5_001), false)))
        .containsExactly(TOO_MANY_PIXELS);
    assertThat(
            errors(
                neverDecodes.check(
                    TestPhotos.jpegWithSize(TestPhotos.jpeg(16, 16), 10_000, 5_001), false)))
        .containsExactly(TOO_MANY_PIXELS);
    assertThat(errors(neverDecodes.check(TestPhotos.webpExtended(10_000, 5_001), false)))
        .containsExactly(TOO_MANY_PIXELS);
    assertThat(check.check(TestPhotos.pngHeaderOnly(10_000, 5_000), false))
        .isEqualTo(new PhotoCheckResult.Invalid(List.of(UNREADABLE)));
  }

  @Test
  @DisplayName(
      "プログレッシブの JPEG は 1,000 万画素ちょうどまで通し、上限を 1 画素以上超えれば（最小で 10,000,002 画素）読み解かずに断る（BR20.1）")
  void limitsProgressiveJpegPixels() {
    PhotoCheck decodesAnything = new PhotoCheck((bytes, dimensions) -> {});
    PhotoCheck neverDecodes =
        new PhotoCheck((bytes, dimensions) -> {
          throw new AssertionError("読み解いてはいけない");
        });
    byte[] progressive = TestPhotos.progressiveJpeg(16, 16);

    assertThat(decodesAnything.check(TestPhotos.jpegWithSize(progressive, 4_000, 2_500), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.JPEG, 4_000, 2_500));
    assertThat(errors(neverDecodes.check(TestPhotos.jpegWithSize(progressive, 282, 35_461), false)))
        .containsExactly(TOO_MANY_PROGRESSIVE_PIXELS);
  }

  @Test
  @DisplayName("プログレッシブでない JPEG は、今までどおり 5,000 万画素まで通す（BR20.1）")
  void keepsBaselineJpegLimit() {
    PhotoCheck decodesAnything = new PhotoCheck((bytes, dimensions) -> {});

    assertThat(
            decodesAnything.check(
                TestPhotos.jpegWithSize(TestPhotos.jpeg(16, 16), 10_000, 5_000), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.JPEG, 10_000, 5_000));
  }

  @Test
  @DisplayName("小さなプログレッシブの JPEG は、標準の部品で読み解いて通す（BR20.1）")
  void acceptsSmallProgressiveJpeg() {
    assertThat(check.check(TestPhotos.progressiveJpeg(64, 48), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.JPEG, 64, 48));
  }

  @Test
  @DisplayName("JPEG：途中で切れたもの、読み解きで警告が出るもの、高さが 0 のものは photoUnreadable（SD19）")
  void refusesBrokenJpeg() {
    byte[] jpeg = TestPhotos.jpeg(64, 48);

    assertThat(errors(check.check(cut(jpeg, jpeg.length / 2), false))).containsExactly(UNREADABLE);
    assertThat(errors(check.check(cut(jpeg, 40), false))).containsExactly(UNREADABLE);
    assertThat(errors(check.check(TestPhotos.jpegWithSize(jpeg, 64, 0), false)))
        .containsExactly(UNREADABLE);
  }

  @Test
  @DisplayName("PNG：CRC が合わない、区切りの長さがファイルの終わりを超える、終わりの区切りがないものは photoUnreadable（SD19）")
  void refusesBrokenPng() {
    byte[] png = TestPhotos.png(40, 30);

    assertThat(errors(check.check(flip(png, png.length - 20), false))).containsExactly(UNREADABLE);
    assertThat(errors(check.check(cut(png, png.length - 30), false))).containsExactly(UNREADABLE);
    assertThat(errors(check.check(cut(png, png.length - 12), false))).containsExactly(UNREADABLE);
    assertThat(errors(check.check(TestPhotos.pngHeaderOnly(0, 30), false)))
        .containsExactly(UNREADABLE);
  }

  @Test
  @DisplayName("WebP：RIFF の長さが合わない、区切りが終わりを超える、幅が 0、画像の区切りがないものは photoUnreadable（SD19）")
  void refusesBrokenWebp() {
    byte[] lossy = TestPhotos.webpLossy(320, 240);
    byte[] longer = concat(lossy, new byte[2]);

    assertThat(errors(check.check(longer, false))).containsExactly(UNREADABLE);
    assertThat(errors(check.check(cut(lossy, lossy.length - 4), false)))
        .containsExactly(UNREADABLE);
    assertThat(errors(check.check(TestPhotos.webpLossy(0, 240), false)))
        .containsExactly(UNREADABLE);
    assertThat(errors(check.check(TestPhotos.riff(new byte[0]), false)))
        .containsExactly(UNREADABLE);
    byte[] tooLongChunk =
        TestPhotos.riff(
            concat(
                "VP8 ".getBytes(StandardCharsets.US_ASCII),
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(1_000).array(),
                new byte[20]));
    assertThat(errors(check.check(tooLongChunk, false))).containsExactly(UNREADABLE);
  }

  @Test
  @DisplayName("画面で読めなかった印があれば、受け取る側で読めても photoUnreadable（BR20.2）")
  void trustsScreenWhenItCouldNotRead() {
    assertThat(errors(check.check(TestPhotos.webpLossy(320, 240), true)))
        .containsExactly(UNREADABLE);
  }

  @Test
  @DisplayName("読み解きで出た標準の部品の例外は photoUnreadable にし、メモリーが足りない誤りだけは受け止めない（OD7）")
  void letsOnlyOutOfMemoryThrough() {
    PhotoCheck failing =
        new PhotoCheck((bytes, dimensions) -> {
          throw new IllegalArgumentException("架空の壊れた画像");
        });
    PhotoCheck exhausted =
        new PhotoCheck((bytes, dimensions) -> {
          throw new OutOfMemoryError("架空のメモリー不足");
        });

    assertThat(errors(failing.check(TestPhotos.jpeg(64, 48), false))).containsExactly(UNREADABLE);
    assertThatThrownBy(() -> exhausted.check(TestPhotos.png(40, 30), false))
        .isInstanceOf(OutOfMemoryError.class);
  }

  @Test
  @DisplayName("広げる画像は、400 万画素以下になるように間引く（SC8）")
  void subsamplesLargeImages() {
    assertThat(ImageDecoder.subsampling(new PhotoDimensions(2_000, 2_000))).isEqualTo(1);
    assertThat(ImageDecoder.subsampling(new PhotoDimensions(2_001, 2_000))).isEqualTo(2);
    assertThat(ImageDecoder.subsampling(new PhotoDimensions(10_000, 5_000))).isEqualTo(4);
    assertThat(check.check(TestPhotos.jpeg(4_000, 1_200), false))
        .isEqualTo(new PhotoCheckResult.Ok(PhotoFormat.JPEG, 4_000, 1_200));
  }

  private static List<FieldError> errors(PhotoCheckResult result) {
    assertThat(result).isInstanceOf(PhotoCheckResult.Invalid.class);
    return ((PhotoCheckResult.Invalid) result).errors();
  }
}
