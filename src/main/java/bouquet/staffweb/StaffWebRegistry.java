package bouquet.staffweb;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** 社内の共通の枠への登録（K11）。枠は、登録された項目だけを出す。 */
public class StaffWebRegistry {
  private final List<MenuItem> menuItems = new CopyOnWriteArrayList<>();
  private final List<BasicInfoTab> basicInfoTabs = new CopyOnWriteArrayList<>();
  private final List<ScreenAction> screenActions = new CopyOnWriteArrayList<>();
  private final List<OperationKind> operationKinds = new CopyOnWriteArrayList<>();

  /**
   * メニューの項目。
   *
   * @param screen 開く画面の場所
   * @param adminOnly 見せ方だけの決まり。受け付ける側では requireAdmin で確かめる
   */
  public record MenuItem(String label, String screen, int order, boolean adminOnly) {}

  /** S8 の切り替え。場所は /basic-info/{key} になる。 */
  public record BasicInfoTab(String label, String key, int order) {}

  /**
   * ほかの単位の画面に足す、リンク。
   *
   * @param screen 画面の番号（例 S3-1）
   * @param slot 画面の中の置き場所
   * @param target 画面が渡す値（例 itemCode）から、進む先を作る
   */
  public record ScreenAction(
      String screen, String slot, String label, Function<Map<String, String>, String> target) {}

  /** 操作の記録の種類と、画面に示す名前。 */
  public record OperationKind(String kind, String label) {}

  /** 画面に示すリンク。 */
  public record Link(String label, String href) {}

  public void registerMenuItem(MenuItem item) {
    menuItems.add(item);
  }

  public void registerBasicInfoTab(BasicInfoTab tab) {
    basicInfoTabs.add(tab);
  }

  public void registerScreenAction(ScreenAction action) {
    screenActions.add(action);
  }

  /** 操作の記録（S11）に示す、種類の名前を足す（BR12.4）。作る単位が、自分の種類を登録する。 */
  public void registerOperationKind(String kind, String label) {
    operationKinds.add(new OperationKind(kind, label));
  }

  /** 登録した順の、操作の種類。 */
  List<OperationKind> operationKinds() {
    return List.copyOf(operationKinds);
  }

  List<MenuItem> menuFor(boolean isAdmin) {
    return menuItems.stream()
        .filter(item -> isAdmin || !item.adminOnly())
        .sorted(Comparator.comparingInt(MenuItem::order))
        .toList();
  }

  List<BasicInfoTab> tabs() {
    return basicInfoTabs.stream().sorted(Comparator.comparingInt(BasicInfoTab::order)).toList();
  }

  List<Link> actionsOf(String screen, String slot, Map<String, String> context) {
    return screenActions.stream()
        .filter(action -> action.screen().equals(screen) && action.slot().equals(slot))
        .map(action -> new Link(action.label(), action.target().apply(context)))
        .toList();
  }
}
