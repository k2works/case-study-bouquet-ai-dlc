package com.bouquet.catalog.internal;

import com.bouquet.catalog.internal.CatalogProblems.Kind;
import com.bouquet.catalog.internal.CatalogProblems.Line;
import com.bouquet.catalog.internal.CatalogProblems.Product;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.ViolatedConstraint;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 表の変更（V5）が止まったときに、合わない商品を探す操作と、1 つずつ直す操作の中身です（NFR8.22）。
 *
 * <p>直す操作は、V5 が当たる前だけ動きます。当たった後は、検査と変更のログのある画面から直します。
 */
final class CatalogRepair {

  private static final int DONE = 0;
  private static final int NOT_DONE = 1;

  private final CatalogTables tables;
  private final PrintStream out;

  private CatalogRepair(CatalogTables tables, PrintStream out) {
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
        new CatalogRepair(new CatalogTables(connection), out).perform(List.of(arguments));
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

  /** データベースの失敗の文章です。商品の名前が入りうる、元の文章は出しません。 */
  static String textOf(SQLException failure) {
    return "データベースの操作に失敗しました。今の内容を findCatalogProblems で確かめてください。決まりの名前：%s、SQL State：%s"
        .formatted(ViolatedConstraint.nameIn(failure).orElse("なし"), failure.getSQLState());
  }

  private void perform(List<String> arguments) throws SQLException, Refusal {
    tables.limitWaiting();
    String operation = arguments.isEmpty() ? "" : arguments.getFirst();
    switch (operation + " " + arguments.size()) {
      case "findCatalogProblems 1" -> find();
      case "renameProduct 4" -> rename(arguments.get(1), arguments.get(2), arguments.get(3));
      case "removeDuplicateLine 4" ->
          removeLine(arguments.get(1), arguments.get(2), arguments.get(3));
      default -> throw new Refusal("操作の名前か、渡すものの数が違います。手順書を確かめてください。");
    }
  }

  private void find() throws SQLException, Refusal {
    requireTables();
    CatalogProblems problems = problems();
    if (problems.count() == 0) {
      out.println("合わない商品はありません");
      return;
    }
    problems.texts().forEach(out::println);
    out.println("合わない商品：" + problems.count() + " 件");
    out.println("名前は renameProduct、同じ単品の行は removeDuplicateLine で、1 つずつ直してください。");
  }

  private void rename(String kindText, String idText, String newName) throws SQLException, Refusal {
    Kind kind =
        switch (kindText) {
          case "item" -> Kind.ITEM;
          case "bouquet" -> Kind.BOUQUET;
          default -> throw new Refusal("-Pproduct には、item か bouquet を渡してください。");
        };
    long id = idIn(idText);
    String name = checkedName(newName);
    startRepair();

    List<Product> products = tables.products();
    Product target =
        products.stream()
            .filter(product -> product.kind() == kind && product.id() == id)
            .filter(problems()::isAboutNameOf)
            .findFirst()
            .orElseThrow(() -> new Refusal("探す操作に出ていない商品です。何も変えていません。"));
    boolean taken =
        products.stream()
            .filter(product -> product.kind() == kind && product.id() != id)
            .anyMatch(product -> product.strippedName().equals(name));
    if (taken) {
      throw new Refusal("同じ名前の" + kind.label() + "が、ほかにあります。何も変えていません。");
    }
    tables.rename(target, name);
    tables.commit();

    out.println("直す前：" + target.text());
    for (Product saved : tables.products()) {
      if (saved.kind() == kind && saved.id() == id) {
        out.println("直した後：" + saved.text());
      }
    }
  }

  private void removeLine(String bouquetText, String lineText, String itemText)
      throws SQLException, Refusal {
    long bouquetId = idIn(bouquetText);
    long number = idIn(lineText);
    long itemId = idIn(itemText);
    startRepair();

    List<Line> before = tables.linesOf(bouquetId);
    Line target =
        before.stream()
            .filter(line -> line.number() == number)
            .findFirst()
            .orElseThrow(() -> new Refusal("その行はありません。何も変えていません。"));
    if (target.item().id() != itemId) {
      throw new Refusal("その行の単品の番号が違います。findCatalogProblems をやり直してください。何も変えていません。");
    }
    if (before.stream().filter(line -> line.item().id() == itemId).count() == 1) {
      throw new Refusal("同じ単品の行が、ほかにありません。何も変えていません。");
    }
    tables.remove(target, before);
    tables.commit();

    out.println("直す前：" + lineTexts(before));
    out.println("直した後：" + lineTexts(tables.linesOf(bouquetId)));
  }

  private static String lineTexts(List<Line> lines) {
    return lines.getFirst().bouquet().text()
        + " "
        + lines.stream().map(Line::text).collect(Collectors.joining("、"));
  }

  /** ほかの保存を待たせてから、表の変更が当たっていないことを確かめます。 */
  private void startRepair() throws SQLException, Refusal {
    requireTables();
    tables.holdOthers();
    if (tables.isUpgraded()) {
      throw new Refusal("表の変更は終わっています。画面から直してください。");
    }
  }

  private void requireTables() throws SQLException, Refusal {
    if (!tables.exist()) {
      throw new Refusal("商品の表がありません");
    }
  }

  private CatalogProblems problems() throws SQLException {
    return CatalogProblems.in(tables.products(), tables.lines());
  }

  private static long idIn(String text) throws Refusal {
    InputCheck check = new InputCheck();
    long id = check.id("id", text);
    if (!check.errors().isEmpty()) {
      throw new Refusal("番号は、1 以上の整数で渡してください。行の番号も 1 からです。");
    }
    return id;
  }

  /** 登録と同じ検査をして、前後の空白を除いた名前を返します。 */
  private static String checkedName(String newName) throws Refusal {
    InputCheck check = new InputCheck();
    String name = check.text("name", newName, Limits.NAME_LENGTH);
    if (!check.errors().isEmpty()) {
      throw new Refusal(
          switch (check.errors().getFirst().reason()) {
            case EMPTY -> "新しい名前を入力してください。";
            case TOO_LONG -> "新しい名前は " + Limits.NAME_LENGTH + " 文字以内にしてください。";
            default -> "新しい名前に、使えない文字が入っています。";
          });
    }
    return name;
  }

  /** 決まりに合わないので、何も変えずに断ることを表します。 */
  private static final class Refusal extends Exception {

    private static final long serialVersionUID = 1L;

    private Refusal(String reason) {
      super(reason);
    }
  }
}
