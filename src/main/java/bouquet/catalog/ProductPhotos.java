package bouquet.catalog;

import bouquet.shared.Result;
import bouquet.shared.database.BusyException;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 商品の写真（BR9）。
 *
 * <p>中身のファイルは、商品を保存するまとまりの外で先に置く。まとまりの中では、情報だけを変える。
 */
@Service
public class ProductPhotos {
  /** 写真を置けなかった。商品も保存していない。 */
  public static final String NOT_SAVED = "photo-not-saved";

  private static final Logger LOG = LoggerFactory.getLogger(ProductPhotos.class);
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int ID_BYTES = 16;

  private final PhotoShrinker shrinker;
  private final PhotoDirectory directory;
  private final PhotoStore store;
  private final Clock clock;

  ProductPhotos(PhotoShrinker shrinker, PhotoDirectory directory, PhotoStore store, Clock clock) {
    this.shrinker = shrinker;
    this.directory = directory;
    this.store = store;
    this.clock = clock;
  }

  /**
   * 商品に付いているのに、ファイルがそろっていない写真の数（控えから戻した後の確かめ (f)。写真は控えに入らないため。NFR9.20）。
   *
   * <p>読むだけ。数えるだけで、直さない。
   */
  public int missingFileCount() {
    return (int) store.readAttached().stream().filter(id -> !directory.isComplete(id)).count();
  }

  /** ファイルを置き終え、まだどの商品にも付いていない写真。 */
  record Stored(String photoId, PhotoFormat format) {}

  /** 大きさ、形式、画素を、広げずに確かめる。 */
  Result<CheckedPhoto> check(PhotoFile file) {
    return shrinker.check(file);
  }

  /** 縮めて、新しい番号で置く。保存場所へのつなぎを取る前に呼ぶ（BR9.3）。 */
  Result<Stored> store(CheckedPhoto checked) {
    var photoId = newPhotoId();
    try {
      return shrinker
          .shrink(checked)
          .then(shrunk -> {
            try {
              directory.store(photoId, shrunk);
            } catch (IOException e) {
              return notSaved(photoId, e);
            }
            return Result.done(new Stored(photoId, shrunk.format()));
          });
    } catch (BusyException e) {
      return notSaved(photoId, e);
    }
  }

  private static <T> Result<T> notSaved(String photoId, Exception cause) {
    LOG.atError()
        .addKeyValue("event", "photo.store-failed")
        .addKeyValue("photoId", photoId)
        .setCause(cause)
        .log("写真を置けませんでした。");
    return Result.refused(NOT_SAVED);
  }

  /** 番号から写真を当てられないよう、無作為の値にする。 */
  private static String newPhotoId() {
    var bytes = new byte[ID_BYTES];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** 写真の情報を作る。商品に番号を入れる前に、同じまとまりの中で呼ぶ。 */
  void insertInformation(Stored photo) {
    store.insertPhoto(photo.photoId(), photo.format(), clock.instant());
  }

  /** 商品から外れたことにする。商品の番号を変えるか消した後に、同じまとまりの中で呼ぶ。 */
  void detach(String photoId) {
    store.detachPhoto(photoId, clock.instant());
  }

  /** 商品に付いている写真を読む（BR9.6）。ない番号、外れた写真、中身を読めない写真なら空。 */
  public Optional<Photo> read(String photoId, PhotoSize size) {
    return store.findAttachedFormat(photoId).flatMap(format -> readFile(photoId, format, size));
  }

  private Optional<Photo> readFile(String photoId, PhotoFormat format, PhotoSize size) {
    var sentFormat = size == PhotoSize.SMALL ? PhotoFormat.JPEG : format;
    try {
      return Optional.of(
          new Photo(sentFormat.contentType(), directory.read(photoId, format, size)));
    } catch (IOException e) {
      LOG.atWarn()
          .addKeyValue("event", "photo.missing")
          .addKeyValue("photoId", photoId)
          .setCause(e)
          .log("商品に付いている写真の中身を読めませんでした。");
      return Optional.empty();
    }
  }
}
