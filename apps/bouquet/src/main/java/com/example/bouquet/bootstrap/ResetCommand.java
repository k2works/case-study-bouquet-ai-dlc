package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Consumer;

/** 架空のデータから作り直す、管理用のコマンド（W9）。 */
final class ResetCommand {

  private static final String OPERATION = "reset";
  private static final String YES = "はい";

  private final Terminal terminal;
  private final Path file;
  private final DatabaseSchema schema;
  private final Consumer<OffsetDateTime> sampleData;
  private final DatabaseCompaction compaction;
  private final JapanClock clock;
  private final OperationLog operationLog;

  ResetCommand(
      Terminal terminal,
      Path file,
      DatabaseSchema schema,
      Consumer<OffsetDateTime> sampleData,
      DatabaseCompaction compaction,
      JapanClock clock,
      OperationLog operationLog) {
    this.terminal = terminal;
    this.file = file;
    this.schema = schema;
    this.sampleData = sampleData;
    this.compaction = compaction;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  /**
   * 対象を示して尋ね、「はい」のときだけ作り直す。
   *
   * <p>件数を数えるときにデータのファイルを開くので、アプリが動いていれば、尋ねる前に例外で終わる（NFR13.2）。
   *
   * @return 尋ねた答えのとおりにできたか。「はい」のほかの答えで何も変えなかったときも true
   */
  boolean run() {
    terminal.show("作り直すデータ: " + file + ".mv.db");
    terminal.show(
        "今のデータ（"
            + counts()
            + "、スタッフ "
            + schema.count("staff_account")
            + " 人と、その在庫とログイン）は、すべて消えます。");
    if (!terminal.isInteractive()) {
      terminal.show("この端末では確かめられないため、作り直しませんでした。ふつうの端末の画面から動かしてください。");
      return false;
    }
    if (!terminal.ask("作り直しますか？ 進めるときは「" + YES + "」と打ってください: ").strip().equals(YES)) {
      terminal.show("作り直しませんでした。何も変わっていません。");
      return true;
    }
    return removeMigrationBackups() && rebuild();
  }

  /**
   * 移し替えの控えと書きかけを消す。作り直したデータが、古い控えで戻されないようにする（RD29）。
   *
   * <p>移し替えが途中で壊れたときは、控えが唯一の元のデータなので、「はい」と答えたあとにだけ消す。
   */
  private boolean removeMigrationBackups() {
    Path backup = Path.of(file + ".mv.db.migrating");
    for (Path leftover : List.of(Path.of(backup + ".part"), backup)) {
      try {
        Files.deleteIfExists(leftover);
      } catch (IOException failure) {
        terminal.show("移し替えの控え " + leftover + " を消せません。このファイルを消してから、もう一度動かしてください。何も変わっていません。");
        return false;
      }
    }
    return true;
  }

  private boolean rebuild() {
    String operationId = operationLog.begin();
    try {
      schema.rebuild(() -> sampleData.accept(clock.now()));
      // 表を消して作り直すと、古い写真の場所が残るので、形の番号を書いたあとで詰める（SC10）
      compaction.compact();
      operationLog.done(OPERATION);
      terminal.show("架空のデータから作り直しました（" + counts() + "）。");
      terminal.show("スタッフも消えました。npx gulp bouquet:staff で登録してください。");
      return true;
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      terminal.show("作り直しが途中で止まりました。もう一度、npx gulp bouquet:reset を動かしてください。問い合わせの番号：" + operationId);
      return false;
    } finally {
      operationLog.end();
    }
  }

  private String counts() {
    return "花材 %d 件、花束 %d 件、受注 %d 件"
        .formatted(schema.count("material"), schema.count("bouquet"), schema.count("orders"));
  }
}
