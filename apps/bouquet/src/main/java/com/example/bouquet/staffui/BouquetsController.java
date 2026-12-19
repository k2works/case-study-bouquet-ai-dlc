package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MalformedInput;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S6 花束の一覧と登録（W4）。 */
@Controller
class BouquetsController {

  private static final String OPERATION = "registerBouquet";

  /** 行の外の欄の文。 */
  private static final Map<String, String> MESSAGES =
      Map.of(
          "name", "花束名を入力してください",
          "price", "価格は 1 以上の整数で入力してください",
          "recipe", "花材を 1 つ以上入れてください");

  /** 構成の行の欄の文。 */
  private static final Map<String, String> ROW_MESSAGES =
      Map.of("materialId", "花材を選んでください", "quantity", "本数は 1 以上の整数で入力してください");

  private static final BouquetInput.Line EMPTY_LINE = new BouquetInput.Line("", "");

  private static final BouquetInput EMPTY = new BouquetInput("", "", List.of(EMPTY_LINE), true);

  private final ProductCatalog catalog;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  BouquetsController(ProductCatalog catalog, SaveProblems problems, OperationLog operationLog) {
    this.catalog = catalog;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  @GetMapping(StaffAddresses.BOUQUETS)
  ModelAndView showBouquets(
      @RequestParam(required = false) String add, @RequestParam(required = false) String saved) {
    ModelAndView screen = add == null ? list() : form(EMPTY);
    return screen.addObject("saved", saved != null);
  }

  @PostMapping(StaffAddresses.BOUQUETS)
  ModelAndView registerBouquet(
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String price,
      @RequestParam(defaultValue = "") String listed,
      @RequestParam MultiValueMap<String, String> sent) {
    BouquetInput input =
        new BouquetInput(
            name,
            price,
            SentRows.read(sent, "materialId", "quantity", BouquetInput.Line::new),
            listed.equals("true"));
    CatalogSaveResult<BouquetView> result;
    try {
      result = catalog.registerBouquet(input);
    } catch (MalformedInput malformed) {
      return problems.malformed(form(input), OPERATION, malformed);
    } catch (RuntimeException fault) {
      return problems.fault(form(input), OPERATION, fault);
    }
    return switch (result) {
      case CatalogSaveResult.Saved<BouquetView> _ -> {
        operationLog.done(OPERATION);
        yield SeeOther.to(StaffAddresses.BOUQUETS + "?saved");
      }
      case CatalogSaveResult.InvalidInput<BouquetView> invalid ->
          form(input).addObject("errors", messages(invalid.errors()));
    };
  }

  private ModelAndView list() {
    List<MaterialView> materials = catalog.listMaterials();
    Map<String, String> names =
        materials.stream().collect(Collectors.toMap(MaterialView::materialId, MaterialView::name));
    return new ModelAndView("staffui/bouquets")
        .addObject("materials", materials)
        .addObject("materialNames", names)
        .addObject(
            "bouquets",
            catalog.listBouquets().stream().map(bouquet -> Row.of(bouquet, names)).toList());
  }

  private ModelAndView form(BouquetInput input) {
    return list().addObject("form", input).addObject("emptyLine", EMPTY_LINE);
  }

  private static Map<String, String> messages(List<FieldError> errors) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      if (error.row().isPresent()) {
        int row = error.row().getAsInt();
        messages.put(
            error.field() + "-" + row,
            "構成の " + (row + 1) + " 行目：" + ROW_MESSAGES.get(error.field()));
      } else {
        messages.put(error.field(), MESSAGES.get(error.field()));
      }
    }
    return messages;
  }

  /** 一覧の 1 行。 */
  record Row(String name, int price, String recipe, boolean listed) {

    private static Row of(BouquetView bouquet, Map<String, String> names) {
      String recipe =
          bouquet.recipe().stream()
              .map(line -> names.get(line.materialId()) + " " + line.quantity() + " 本")
              .collect(Collectors.joining("、"));
      return new Row(bouquet.name(), bouquet.price(), recipe, bouquet.listed());
    }
  }
}
