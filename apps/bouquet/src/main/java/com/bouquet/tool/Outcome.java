package com.bouquet.tool;

import com.bouquet.shared.RefusalReason;
import java.util.List;

/**
 * 道具の 1 回の操作の結果です（BR37.1）。出力とログは、この型からだけ作ります（NFR6.20）。
 *
 * <p>持てるのは、行の文章と、ログに残す番号の項目だけです。氏名、電話番号、住所、メッセージ、メールアドレス、パスワードを入れる場所はありません。
 */
sealed interface Outcome {

  /** 成功。{@code body} は結果の行の次に出す行、{@code log} はログに足す項目（例：staff=12）です。 */
  record Done(List<String> body, String log) implements Outcome {

    public Done {
      body = List.copyOf(body);
    }
  }

  /** 断り。何も変えていません。 */
  record Refused(RefusalReason reason, List<String> body, String log) implements Outcome {

    public Refused {
      body = List.copyOf(body);
    }
  }

  /** 想定外の故障。原因はログだけに残し、ここには持ちません。 */
  record Fault() implements Outcome {}

  static Outcome done(String log, String... body) {
    return new Done(List.of(body), log);
  }
}
