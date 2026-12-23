package com.bouquet.ordering.internal;

import com.bouquet.ordering.internal.OrderingTables.Duplicate;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.ViolatedConstraint;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * 表の変更（V6）が止まったときに、確定用の番号の重なりを探す操作と、1 件ずつ付け替える操作の中身です（NFR8.36）。
 *
 * <p>付け替える操作は、V6 が当たる前だけ動きます。確定用の番号の値は、出しません。
 */
final class OrderingRepair {

  private static final int DONE = 0;
  private static final int NOT_DONE = 1;
  private static final String NOT_LISTED = "探す操作に出ていない受注です。何も変えていません。";

  private final OrderingTables tables;
  private final PrintStream out;

  private OrderingRepair(OrderingTables tables, PrintStream out) {
    this.tables = tables;
    this.out = out;
  }

  /**
   * 操作を 1 つ動かします。1 つの保存のまとまりで行い、断ったときと失敗したときは何も変えません。
   *
   * @param arguments 操作の名前と、その操作に渡すもの
   * @return 終わり方の番号。できたときは 0、断ったときと失敗したときは 1
   */
  static int run(Connection connection, PrintStream out, String... arguments) {
    try {
      connection.setAutoCommit(false);
      try {
        new OrderingRepair(new OrderingTables(connection), out).perform(List.of(arguments));
        return DONE;
      } finally {
        // 保存まで進んでいれば、取り消すものはない
        connection.rollback();
      }
    } catch (Refusal refusal) {
      out.println(refusal.getMessage());
    } catch (SQLException failure) {
      out.println(textOf(failure));
    }
    return NOT_DONE;
  }

  /** データベースの失敗の文章です。確定用の番号の値は、出しません。 */
  static String textOf(SQLException failure) {
    return "データベースの操作に失敗しました。今の内容を findDuplicateSubmissions で確かめてください。決まりの名前：%s、SQL State：%s"
        .formatted(ViolatedConstraint.nameIn(failure).orElse("なし"), failure.getSQLState());
  }

  private void perform(List<String> arguments) throws SQLException, Refusal {
    tables.limitWaiting();
    String operation = arguments.isEmpty() ? "" : arguments.getFirst();
    switch (operation + " " + arguments.size()) {
      case "findDuplicateSubmissions 1" -> find();
      case "reissueSubmissionKey 3" -> reissue(arguments.get(1), arguments.get(2));
      default -> throw new Refusal("操作の名前か、渡すものの数が違います。手順書を確かめてください。");
    }
  }

  private void find() throws SQLException, Refusal {
    requireTables();
    List<Duplicate> found = tables.duplicates();
    if (found.isEmpty()) {
      out.println("重なりはありません");
      return;
    }
    for (Duplicate duplicate : found) {
      out.println(
          "組 %d：%s、状態 %s".formatted(duplicate.group(), duplicate.text(), duplicate.statusLabel()));
    }
    out.println("重なっている組：" + found.getLast().group() + " 組");
    out.println("reissueSubmissionKey で、組の中の受注を 1 件ずつ付け替えてください。組の中の 1 件は、付け替えずに残します。");
  }

  private void reissue(String orderText, String groupText) throws SQLException, Refusal {
    long orderNumber = numberIn(orderText);
    int group = (int) Math.min(numberIn(groupText), Integer.MAX_VALUE);
    requireTables();
    tables.holdOthers();
    if (tables.isUpgraded()) {
      throw new Refusal("表の変更は終わっています。重なりを断る決まりがあるので、付け替える必要はありません。");
    }

    List<Duplicate> found = tables.duplicates();
    Duplicate target =
        found.stream()
            .filter(one -> one.orderNumber() == orderNumber && one.group() == group)
            .findFirst()
            .orElseThrow(() -> new Refusal(NOT_LISTED));
    String key = "reissued-" + orderNumber;
    if (tables.keyTaken(key)) {
      throw new Refusal("付け替える先の値を、ほかの受注が使っています。何も変えていません。");
    }
    tables.reissue(orderNumber, key);
    tables.commit();

    out.println("直す前：" + target.text());
    // 保存した後の表から、読み直して出す
    out.println("直した後：" + tables.textOf(orderNumber));
    out.println("組 %d の残り：%d 件".formatted(group, target.members() - 1));
  }

  private void requireTables() throws SQLException, Refusal {
    if (!tables.exist()) {
      throw new Refusal("受注の表がありません");
    }
  }

  private static long numberIn(String text) throws Refusal {
    InputCheck check = new InputCheck();
    long number = check.id("id", text);
    if (!check.errors().isEmpty()) {
      throw new Refusal("番号は、1 以上の整数で渡してください。");
    }
    return number;
  }

  /** 決まりに合わないので、何も変えずに断ることを表します。 */
  private static final class Refusal extends Exception {

    private static final long serialVersionUID = 1L;

    private Refusal(String reason) {
      super(reason);
    }
  }
}
