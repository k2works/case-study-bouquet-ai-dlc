package bouquet.catalog;

/** 写真が壊れているか、途中で切れている。使う人の入力の誤りで、仕組みの失敗ではない。 */
class UnreadablePhotoException extends RuntimeException {

  UnreadablePhotoException(String message) {
    super(message);
  }

  UnreadablePhotoException(String message, Throwable cause) {
    super(message, cause);
  }
}
