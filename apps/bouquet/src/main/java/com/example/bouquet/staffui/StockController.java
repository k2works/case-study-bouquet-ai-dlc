package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.WholeNumber;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S4 現在の在庫の入力（W5）。 */
@Controller
class StockController {

  private static final String OPERATION = "replaceStock";
  private static final LotInput EMPTY_LOT = new LotInput("", "");

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  StockController(
      ProductCatalog catalog,
      Inventory inventory,
      SaveProblems problems,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  /** 花材を選んでいなければ、登録した順の最初の花材を示す。 */
  @GetMapping(StaffAddresses.STOCK)
  ModelAndView showStock(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(required = false) String materialId,
      @RequestParam(required = false) String saved) {
    List<MaterialView> materials = catalog.listMaterials();
    if (materials.isEmpty()) {
      return new ModelAndView("staffui/stock").addObject("materials", materials);
    }
    String selected = materialId == null ? materials.getFirst().materialId() : materialId;
    if (materials.stream().noneMatch(material -> material.materialId().equals(selected))) {
      return materialNotFound(materials);
    }
    Optional<StockView> stock = inventory.getStock(selected);
    return screen(materials, Form.of(selected, stock), stock, now)
        .addObject("saved", saved != null);
  }

  @PostMapping(StaffAddresses.STOCK)
  ModelAndView replaceStock(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(defaultValue = "") String materialId,
      @RequestParam(defaultValue = "") String version,
      @RequestParam MultiValueMap<String, String> sent) {
    Form form =
        new Form(materialId, version, SentRows.read(sent, "arrivedOn", "quantity", LotInput::new));
    StockSaveResult result;
    try {
      // 読めない番号は、どの版とも合わない値にして、上書きさせない
      int expectedVersion = WholeNumber.parse(version).orElse(-1);
      result = inventory.replaceStock(materialId, form.lots(), expectedVersion, now);
    } catch (RuntimeException fault) {
      return problems.fault(screenAgain(form, now), OPERATION, fault);
    }
    return switch (result) {
      case StockSaveResult.Saved _ -> {
        operationLog.done(OPERATION, materialId);
        yield SeeOther.to(StaffAddresses.STOCK + "?materialId=" + materialId + "&saved");
      }
      case StockSaveResult.InvalidInput invalid ->
          screenAgain(form, now).addObject("errors", messages(invalid.errors(), form.lots()));
      case StockSaveResult.Conflict _ ->
          problems.refused(screenAgain(form, now), HttpStatus.CONFLICT, "ほかの人が先に直していました。保存していません");
      case StockSaveResult.MaterialNotFound _ -> materialNotFound(catalog.listMaterials());
    };
  }

  private ModelAndView screenAgain(Form form, OffsetDateTime now) {
    return screen(catalog.listMaterials(), form, inventory.getStock(form.materialId()), now);
  }

  private static ModelAndView screen(
      List<MaterialView> materials, Form form, Optional<StockView> stock, OffsetDateTime now) {
    return new ModelAndView("staffui/stock")
        .addObject("materials", materials)
        .addObject("form", form)
        .addObject("emptyLot", EMPTY_LOT)
        .addObject("countedAt", stock.map(StockView::countedAt).map(DateTexts::time).orElse(null))
        .addObject("today", now.toLocalDate());
  }

  private ModelAndView materialNotFound(List<MaterialView> materials) {
    return problems.refused(
        new ModelAndView("staffui/stock").addObject("materials", materials),
        HttpStatus.NOT_FOUND,
        "花材が見つかりません。選び直してください");
  }

  private static Map<String, String> messages(List<FieldError> errors, List<LotInput> lots) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      int row = error.row().orElseThrow();
      messages.put(error.field() + "-" + row, (row + 1) + " 行目：" + message(error, lots));
    }
    return messages;
  }

  private static String message(FieldError error, List<LotInput> lots) {
    if (error.field().equals("quantity")) {
      return "本数は 0 以上の整数で入力してください";
    }
    return switch (error.kind()) {
      case FUTURE_DATE -> "在庫の入荷日は、今日までの日を選んでください";
      case DUPLICATE_DATE -> {
        String date = lots.get(error.row().orElseThrow()).arrivedOn();
        long rows = lots.stream().filter(lot -> lot.arrivedOn().equals(date)).count();
        yield DateTexts.date(LocalDate.parse(date.strip()))
            + " の行が "
            + rows
            + " つあります。1 つにまとめてください";
      }
      default -> "入荷日を選んでください";
    };
  }

  /** 入力の枠に入っている文字。version は、画面を開いたときの版の番号。 */
  record Form(String materialId, String version, List<LotInput> lots) {

    /** 今の在庫を入れた枠。未入力なら、空の行を 1 つ入れる（W5）。 */
    private static Form of(String materialId, Optional<StockView> stock) {
      return stock
          .map(entered ->
              new Form(
                  materialId,
                  String.valueOf(entered.version()),
                  entered.lots().stream()
                      .map(lot ->
                          new LotInput(lot.arrivedOn().toString(), String.valueOf(lot.quantity())))
                      .toList()))
          .orElse(new Form(materialId, "0", List.of(EMPTY_LOT)));
    }
  }
}
