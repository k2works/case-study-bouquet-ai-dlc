package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.WholeNumber;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * S4 在庫と入荷予定の入力（W10、W11、W12、W14）。
 *
 * <p>どの操作でも 2 つの枠の入力をまとめて受け取り、操作していない枠は、送られたまま返す（RD12）。
 */
@Controller
class StockController {

  private static final String REPLACE_STOCK = "replaceStock";
  private static final String REPLACE_ARRIVALS = "replaceArrivalPlan";

  /** 操作した枠を、画面に伝える名前と値。操作の場所を、その枠の知らせに置く。 */
  private static final String OPERATED = "operated";

  private static final String STOCK = "stock";
  private static final String ARRIVALS = "arrivals";

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final StockScreen screen;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  StockController(
      ProductCatalog catalog,
      Inventory inventory,
      StockScreen screen,
      SaveProblems problems,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.screen = screen;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  /** 花材を選んでいなければ、登録した順の最初の花材を示す。 */
  @GetMapping(StaffAddresses.STOCK)
  ModelAndView showStock(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(required = false) String materialId) {
    List<MaterialView> materials = catalog.listMaterials();
    if (materials.isEmpty()) {
      return screen.withoutMaterials();
    }
    String selected = materialId == null ? materials.getFirst().materialId() : materialId;
    return isRegistered(selected)
        ? screen.show(selected, savedStock(selected), savedArrivals(selected), now)
        : screen.materialNotFound();
  }

  @PostMapping(StaffAddresses.STOCK)
  ModelAndView replaceStock(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(defaultValue = "") String materialId,
      @RequestParam MultiValueMap<String, String> sent) {
    StockPane stock = StockPane.read(sent);
    ArrivalPane arrivals = ArrivalPane.read(sent);
    StockSaveResult result;
    try {
      result = inventory.replaceStock(materialId, stock.lots(), versionOf(stock.version()), now);
    } catch (RuntimeException fault) {
      return problems.fault(
          screen.show(materialId, stock, arrivals, now).addObject(OPERATED, STOCK),
          REPLACE_STOCK,
          fault);
    }
    return switch (result) {
      case StockSaveResult.Saved saved -> {
        operationLog.done(REPLACE_STOCK, materialId);
        yield screen
            .show(materialId, StockPane.of(Optional.of(saved.stock())), arrivals, now)
            .addObject(OPERATED, STOCK)
            .addObject("saved", true);
      }
      case StockSaveResult.InvalidInput invalid ->
          screen
              .show(materialId, stock, arrivals, now)
              .addObject(OPERATED, STOCK)
              .addObject("errors", StockMessages.ofStock(invalid.errors(), stock.lots()));
      case StockSaveResult.Conflict _ ->
          conflict(
              REPLACE_STOCK,
              materialId,
              screen
                  .show(materialId, stock.afterConflict(), arrivals, now)
                  .addObject(OPERATED, STOCK));
      case StockSaveResult.MaterialNotFound _ -> screen.materialNotFound();
    };
  }

  @PostMapping(StaffAddresses.ARRIVALS)
  ModelAndView replaceArrivalPlan(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(defaultValue = "") String materialId,
      @RequestParam MultiValueMap<String, String> sent) {
    StockPane stock = StockPane.read(sent);
    ArrivalPane arrivals = ArrivalPane.read(sent);
    List<Integer> positions;
    ArrivalPlanSaveResult result;
    try {
      positions = arrivals.positionsToSave(inventory.getArrivalPlan(materialId));
      result =
          inventory.replaceArrivalPlan(
              materialId,
              positions.stream().map(arrivals.rows()::get).toList(),
              versionOf(arrivals.version()),
              now);
    } catch (RuntimeException fault) {
      return problems.fault(
          screen.show(materialId, stock, arrivals, now).addObject(OPERATED, ARRIVALS),
          REPLACE_ARRIVALS,
          fault);
    }
    return switch (result) {
      case ArrivalPlanSaveResult.Saved saved -> {
        operationLog.done(REPLACE_ARRIVALS, materialId);
        yield screen
            .show(materialId, stock, ArrivalPane.of(saved.plan()), now)
            .addObject(OPERATED, ARRIVALS)
            .addObject("saved", true);
      }
      case ArrivalPlanSaveResult.InvalidInput invalid ->
          screen
              .show(materialId, stock, arrivals, now)
              .addObject(OPERATED, ARRIVALS)
              .addObject("errors", StockMessages.ofArrivals(invalid.errors(), positions));
      case ArrivalPlanSaveResult.Conflict _ ->
          conflict(
              REPLACE_ARRIVALS,
              materialId,
              screen
                  .show(materialId, stock, arrivals.afterConflict(), now)
                  .addObject(OPERATED, ARRIVALS));
      case ArrivalPlanSaveResult.MaterialNotFound _ -> screen.materialNotFound();
    };
  }

  /** 「入力を元に戻す」「今の在庫を読み込む」。入荷予定の入力は残す。 */
  @PostMapping(StaffAddresses.STOCK_RESET)
  ModelAndView resetStock(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(defaultValue = "") String materialId,
      @RequestParam MultiValueMap<String, String> sent) {
    return isRegistered(materialId)
        ? screen
            .show(materialId, savedStock(materialId), ArrivalPane.read(sent), now)
            .addObject(OPERATED, STOCK)
        : screen.materialNotFound();
  }

  /** 「入力を元に戻す」「今の入荷予定を読み込む」。現在の在庫の入力は残す。 */
  @PostMapping(StaffAddresses.ARRIVALS_RESET)
  ModelAndView resetArrivals(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(defaultValue = "") String materialId,
      @RequestParam MultiValueMap<String, String> sent) {
    return isRegistered(materialId)
        ? screen
            .show(materialId, StockPane.read(sent), savedArrivals(materialId), now)
            .addObject(OPERATED, ARRIVALS)
        : screen.materialNotFound();
  }

  /** 先の変更を知らせる。花材は、登録されていると分かっている（OD4）。 */
  private ModelAndView conflict(String operation, String materialId, ModelAndView shown) {
    operationLog.conflict(operation, materialId);
    shown.setStatus(HttpStatus.CONFLICT);
    return shown;
  }

  private StockPane savedStock(String materialId) {
    return StockPane.of(inventory.getStock(materialId));
  }

  private ArrivalPane savedArrivals(String materialId) {
    return ArrivalPane.of(inventory.getArrivalPlan(materialId));
  }

  private boolean isRegistered(String materialId) {
    return catalog.listMaterials().stream()
        .anyMatch(material -> material.materialId().equals(materialId));
  }

  /** 読めない番号は、どの版とも合わない値にして、上書きさせない（SD9）。 */
  private static int versionOf(String sent) {
    return WholeNumber.parse(sent).orElse(-1);
  }
}
