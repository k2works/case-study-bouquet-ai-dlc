package com.example.bouquet.bootstrap;

import java.sql.SQLException;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.boot.web.server.PortInUseException;

/** 起動できなかった理由を、次にすることが分かる文にする。 */
final class StartupMessages {

  /** H2 のファイルを、ほかのプログラムが開いているときの番号。 */
  private static final int FILE_ALREADY_OPEN = 90020;

  private StartupMessages() {}

  /** 原因をたどり、分かる理由があればその文を返す。知らない例外の文は、値を含むことがあるので示さない。 */
  static String explain(Throwable failure) {
    return Stream.iterate(failure, cause -> cause != null, Throwable::getCause)
        .map(StartupMessages::messageOf)
        .flatMap(Optional::stream)
        .findFirst()
        .orElse("環境変数 BOUQUET_PORT と BOUQUET_VAR_DIR の値を確かめてください。くわしくは、動作の記録を見てください。");
  }

  private static Optional<String> messageOf(Throwable cause) {
    return switch (cause) {
      case StartupProblem problem -> Optional.of(problem.getMessage());
      case PortInUseException used ->
          Optional.of(used.getPort() + " 番は、ほかのソフトが使っています。環境変数 BOUQUET_PORT で、別の番号に変えられます。");
      case SQLException sql when sql.getErrorCode() == FILE_ALREADY_OPEN ->
          Optional.of("データのファイルを、ほかのアプリが開いています。アプリを止めてから動かしてください。");
      case SQLException _ ->
          Optional.of("データのファイルを開けません。環境変数 BOUQUET_VAR_DIR の置き場所と、その権限を確かめてください。");
      default -> Optional.empty();
    };
  }
}
