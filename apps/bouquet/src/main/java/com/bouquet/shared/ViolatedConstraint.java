package com.bouquet.shared;

import java.util.Optional;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

/** データベースの例外から、当たった決まり（制約）の名前を取り出します。ドライバーの型を使うのは、ここだけです。 */
public final class ViolatedConstraint {

  private ViolatedConstraint() {}

  /** 当たった決まりの名前です。決まりに当たったのではない失敗なら、空です。 */
  public static Optional<String> nameIn(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof PSQLException postgres) {
        return Optional.ofNullable(postgres.getServerErrorMessage())
            .map(ServerErrorMessage::getConstraint);
      }
    }
    return Optional.empty();
  }
}
