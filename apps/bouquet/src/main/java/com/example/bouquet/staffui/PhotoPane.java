package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.PhotoCheckAnswer;
import com.example.bouquet.shared.FieldError;
import java.util.Optional;
import org.springframework.web.servlet.ModelAndView;

/**
 * S6 の写真の欄（W23、BR20.4）。写真を預けた答えでも、花束の枠でも、同じ部分を示す。
 *
 * @param change 保存のときの写真の扱い。keep、replace、remove のどれか
 * @param pendingId 預かりの番号。なければ空の文字
 * @param current 登録済みの写真
 * @param pending 預かった、使える写真
 * @param error 写真の欄の誤り
 */
record PhotoPane(
    String change,
    String pendingId,
    Optional<Thumb> current,
    Optional<Thumb> pending,
    Optional<String> error) {

  /** 写真を預けるときに、混み合っていたときの文。 */
  static final String BUSY = "写真を受け取れませんでした。もう一度選んでください";

  /**
   * 小さく示す写真。
   *
   * @param address 写真のアドレス
   * @param width 幅
   * @param height 高さ
   */
  record Thumb(String address, int width, int height) {}

  /** 写真の欄の部分だけの画面。 */
  static ModelAndView view(PhotoPane pane) {
    return new ModelAndView("staffui/photo :: field").addObject("photo", pane);
  }

  /** 預かった直後。使えなければ、理由と案内を示す（BR20.2、BR22.7）。 */
  static PhotoPane held(String pendingId, PendingPhotos.Held.Content content) {
    Optional<Thumb> pending =
        content.usable() ? Optional.of(pendingThumb(pendingId, content)) : Optional.empty();
    return new PhotoPane("replace", pendingId, Optional.empty(), pending, errorOf(content));
  }

  /** 混み合っていて、預からなかった（SC7）。 */
  static PhotoPane busy() {
    return new PhotoPane("replace", "", Optional.empty(), Optional.empty(), Optional.of(BUSY));
  }

  /**
   * 花束の枠の写真の欄。
   *
   * @param change 送られた写真の扱い
   * @param bouquetId 直している花束の番号。足すときは空
   * @param photo 登録済みの写真
   * @param held 預かった写真
   * @param error 保存で返った写真の誤り
   */
  static PhotoPane of(
      String change,
      String bouquetId,
      Optional<BouquetView.Photo> photo,
      Optional<PendingPhotos.Held> held,
      Optional<String> error) {
    Optional<Thumb> current =
        photo.map(shown ->
            new Thumb(
                StaffAddresses.BOUQUETS + "/" + bouquetId + "/photo",
                shown.width(),
                shown.height()));
    Optional<Thumb> pending =
        held.filter(found -> found.content().usable())
            .map(found -> pendingThumb(found.pendingId(), found.content()));
    String pendingId = held.map(PendingPhotos.Held::pendingId).orElse("");
    return new PhotoPane(change, pendingId, current, pending, error);
  }

  /** 写真があり、説明の欄を示すか（BR20.3）。 */
  public boolean hasPhoto() {
    return switch (change) {
      case "replace" -> !pendingId.isEmpty();
      case "remove" -> false;
      default -> current.isPresent();
    };
  }

  private static Thumb pendingThumb(String pendingId, PendingPhotos.Held.Content content) {
    PhotoCheckAnswer.Ok ok = (PhotoCheckAnswer.Ok) content.answer();
    return new Thumb(StaffAddresses.PHOTO_UPLOAD + "/" + pendingId, ok.width(), ok.height());
  }

  private static Optional<String> errorOf(PendingPhotos.Held.Content content) {
    if (content.answer() instanceof PhotoCheckAnswer.InvalidInput invalid) {
      return Optional.of(CatalogMessages.photo(invalid.errors().getFirst(), content.fileName()));
    }
    return content.screenUnreadable()
        ? Optional.of(CatalogMessages.photo(FieldError.photoUnreadable(), content.fileName()))
        : Optional.empty();
  }
}
