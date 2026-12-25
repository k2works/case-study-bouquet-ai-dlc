package com.example.bouquet.staffui;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.shared.FieldError;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("写真の誤りの文")
class CatalogMessagesTest {

  private static final String FILE_NAME = "架空の花束.jpg";

  @Test
  @DisplayName("大きさの上限を超えたときは、5 MB までと示す（BR22.7）")
  void tellsByteLimit() {
    assertThat(CatalogMessages.photo(FieldError.photoTooLarge(5_000_000), FILE_NAME))
        .isEqualTo("写真は 5 MB までです。JPEG、PNG、WebP のどれかを選べます");
  }

  @Test
  @DisplayName("画素数の上限を超えたときは、5,000 万画素までと示す（BR22.7）")
  void tellsPixelLimit() {
    assertThat(CatalogMessages.photo(FieldError.photoTooLarge(50_000_000), FILE_NAME))
        .isEqualTo("写真の画素数が多すぎます。5,000 万画素までの写真を選んでください。JPEG、PNG、WebP のどれかを選べます");
  }

  @Test
  @DisplayName("プログレッシブの JPEG の画素数の上限を超えたときは、1,200 万画素までと示す（BR20.1、BR22.7）")
  void tellsProgressiveJpegPixelLimit() {
    assertThat(CatalogMessages.photo(FieldError.photoTooLarge(12_000_000), FILE_NAME))
        .isEqualTo("写真の画素数が多すぎます。プログレッシブの JPEG は、1,200 万画素までの写真を選んでください。JPEG、PNG、WebP のどれかを選べます");
  }
}
