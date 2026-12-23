package bouquet.staffweb;

import bouquet.catalog.PhotoFile;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.util.WebUtils;

/** 送られるものの大きさと、ファイルを含む形（multipart）の受け付け方（NFR3.10）。 */
final class Uploads {
  static final String PHOTO = "photo";

  private static final long MEGABYTE = 1024 * 1024;
  private static final long MAX_BYTES = MEGABYTE;

  /** 写真 5 MB と、ほかの欄の分。application.yaml の multipart の上限と同じにする。 */
  private static final long MAX_BYTES_WITH_PHOTO = 6 * MEGABYTE;

  /** 写真を受け取る、ただ 2 つの入口。商品の登録と変更。 */
  private static final Pattern PHOTO_ENTRIES =
      Pattern.compile("/basic-info/products/(new|[^/]+/edit)");

  private Uploads() {}

  static boolean hasFiles(HttpServletRequest request) {
    var type = request.getContentType();
    return type != null && type.toLowerCase(Locale.ROOT).startsWith("multipart/");
  }

  /** 本体を読む前に分かる断り。受け付けられるなら null。 */
  static @Nullable Failure check(HttpServletRequest request) {
    if (hasFiles(request) && !isPhotoEntry(request)) {
      return Failure.UNREADABLE;
    }
    var limit = hasFiles(request) ? MAX_BYTES_WITH_PHOTO : MAX_BYTES;
    return request.getContentLengthLong() > limit ? tooLarge(request) : null;
  }

  static Failure tooLarge(HttpServletRequest request) {
    return hasFiles(request) ? Failure.PHOTO_TOO_LARGE : Failure.TOO_LARGE;
  }

  private static boolean isPhotoEntry(HttpServletRequest request) {
    return request.getMethod().equals("POST")
        && PHOTO_ENTRIES.matcher(request.getServletPath()).matches();
  }

  /** 選ばれた写真。選んでいなければ null。元のファイルの名前は使わない（NFR4.5）。 */
  static @Nullable PhotoFile readPhoto(HttpServletRequest request) {
    var multipart = WebUtils.getNativeRequest(request, MultipartHttpServletRequest.class);
    if (multipart == null) {
      return null;
    }
    var files = multipart.getMultiFileMap().values().stream().flatMap(List::stream).toList();
    if (files.isEmpty()) {
      return null;
    }
    var file = files.getFirst();
    if (files.size() > 1 || !file.getName().equals(PHOTO)) {
      throw new FailureException(Failure.UNREADABLE);
    }
    var name = file.getOriginalFilename();
    if (file.isEmpty() && (name == null || name.isEmpty())) {
      return null;
    }
    try {
      return new PhotoFile(file.getBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
