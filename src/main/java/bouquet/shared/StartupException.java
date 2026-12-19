package bouquet.shared;

import java.util.Optional;

/** 起動をやめる理由。文は、そのまま動かす人に示す。秘密の値を入れない。 */
public class StartupException extends RuntimeException {

  public StartupException(String message) {
    super(message);
  }

  public StartupException(String message, Throwable cause) {
    super(message, cause);
  }

  /** 起動の失敗の中から、人に示す理由を探す。なければ空。 */
  public static Optional<String> messageIn(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof StartupException found) {
        return Optional.of(found.getMessage());
      }
    }
    return Optional.empty();
  }
}
