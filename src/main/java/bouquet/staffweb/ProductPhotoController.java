package bouquet.staffweb;

import bouquet.catalog.PhotoSize;
import bouquet.catalog.ProductPhotos;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 商品に付いている写真（BR9.6）。ログインした担当者だけが読める。画面ではないため、ログインの後の行き先にしない。 */
@Controller
class ProductPhotoController {
  static final String PATH = "/product-photos/{photoId}";

  /** その人のブラウザにだけ 1 日覚えさせる（NFR1.9）。番号は写真ごとに違うため、古い写真は出ない。 */
  private static final String CACHE = "private, max-age=86400";

  private final ProductPhotos photos;

  ProductPhotoController(ProductPhotos photos) {
    this.photos = photos;
  }

  @GetMapping(PATH)
  void showLarge(@PathVariable String photoId, HttpServletResponse response) throws IOException {
    show(photoId, PhotoSize.LARGE, response);
  }

  @GetMapping(PATH + "/small")
  void showSmall(@PathVariable String photoId, HttpServletResponse response) throws IOException {
    show(photoId, PhotoSize.SMALL, response);
  }

  /** ない写真と、外れた写真は、同じ答えにする（NFR3.9）。 */
  private void show(String photoId, PhotoSize size, HttpServletResponse response)
      throws IOException {
    var photo =
        photos.read(photoId, size).orElseThrow(() -> new FailureException(Failure.NOT_FOUND));
    var bytes = photo.file().toBytes();
    response.setHeader("Cache-Control", CACHE);
    response.setContentType(photo.contentType());
    response.setContentLength(bytes.length);
    response.getOutputStream().write(bytes);
  }
}
