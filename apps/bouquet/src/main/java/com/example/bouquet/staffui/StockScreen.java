package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** S4 の画面を、2 つの枠の状態と、今の保存済みの内容から作る（RD12）。 */
@Component
class StockScreen {

  private static final String TEMPLATE = "staffui/stock";
  private static final ArrivalPane.Line EMPTY_ARRIVAL =
      new ArrivalPane.Line(new ArrivalInput("", "", ""), ArrivalPane.Kind.EDITABLE, "", "");

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final SaveProblems problems;

  StockScreen(ProductCatalog catalog, Inventory inventory, SaveProblems problems) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.problems = problems;
  }

  /**
   * 2 つの枠を示す。
   *
   * <p>先の変更を知らせている枠では、今の内容と版の番号を、同じ 1 回の読み取りからそろえる。
   */
  ModelAndView show(String materialId, StockPane stock, ArrivalPane arrivals, OffsetDateTime now) {
    StockSaveResult.Conflict current = inventory.describeConflict(materialId);
    Optional<StockView> currentStock = current.current();
    ArrivalPlanView currentPlan = inventory.getArrivalPlan(materialId);
    Optional<OffsetDateTime> countedAt = currentStock.map(StockView::countedAt);
    List<MaterialView> materials = catalog.listMaterials();
    return new ModelAndView(TEMPLATE)
        .addObject("materials", materials)
        .addObject("materialId", materialId)
        .addObject("materialName", nameOf(materialId, materials))
        .addObject("receipt", ReceiptPane.CLOSED)
        .addObject("countedOn", countedAt.map(OffsetDateTime::toLocalDate).orElse(null))
        .addObject(
            "countedOnText", countedAt.map(time -> DateTexts.date(time.toLocalDate())).orElse(null))
        .addObject("today", now.toLocalDate())
        .addObject("stock", stock.alignedTo(currentStock))
        .addObject("currentLots", currentLots(currentStock))
        .addObject("stockChangedAt", changedAt(current.changedAt()))
        .addObject("countedAt", countedAt.map(DateTexts::time).orElse(null))
        .addObject("isOld", isBeforeToday(countedAt, now))
        .addObject("emptyLot", StockPane.EMPTY_LOT)
        .addObject("arrivals", arrivals.alignedTo(currentPlan))
        .addObject("arrivalLines", arrivals.lines(currentPlan, now.toLocalDate()))
        .addObject("currentArrivals", currentArrivals(currentPlan))
        .addObject("arrivalsChangedAt", changedAt(currentPlan.changedAt()))
        .addObject("emptyArrival", EMPTY_ARRIVAL);
  }

  /** 花材がまだ 1 つもない。 */
  ModelAndView withoutMaterials() {
    return new ModelAndView(TEMPLATE).addObject("materials", List.of());
  }

  /** 花材が登録されていない。選び直してもらう。 */
  ModelAndView materialNotFound() {
    List<MaterialView> materials = catalog.listMaterials();
    return problems.refused(
        new ModelAndView(TEMPLATE).addObject("materials", materials),
        HttpStatus.NOT_FOUND,
        "花材が見つかりません。選び直してください");
  }

  private static String nameOf(String materialId, List<MaterialView> materials) {
    return materials.stream()
        .filter(material -> material.materialId().equals(materialId))
        .map(MaterialView::name)
        .findFirst()
        .orElse("");
  }

  private static List<String> currentLots(Optional<StockView> stock) {
    return stock.map(StockView::lots).orElse(List.of()).stream()
        .map(lot -> DateTexts.date(lot.arrivedOn()) + " 入荷 " + lot.quantity() + " 本")
        .toList();
  }

  private static List<String> currentArrivals(ArrivalPlanView plan) {
    return plan.arrivals().stream()
        .map(row -> DateTexts.date(row.expectedOn()) + " " + row.quantity() + " 本")
        .toList();
  }

  private static boolean isBeforeToday(Optional<OffsetDateTime> time, OffsetDateTime now) {
    return time.filter(counted -> counted.toLocalDate().isBefore(now.toLocalDate())).isPresent();
  }

  private static String changedAt(Optional<OffsetDateTime> time) {
    return time.map(DateTexts::time).orElse(null);
  }
}
