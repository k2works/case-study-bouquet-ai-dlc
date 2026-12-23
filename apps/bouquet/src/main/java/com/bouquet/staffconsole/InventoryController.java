package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.INVENTORY;

import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockCount;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.DisplayText;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FormInput;
import com.bouquet.web.OpenedScreen;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 在庫と入荷予定（S-06）です。左に単品の一覧、右に選んだ単品の入力を出し、1 つの単品ずつ保存します。 */
@Controller
class InventoryController {

  private static final String STOCK = INVENTORY + "/{itemId}";
  private static final String TEMPLATE = "inventory";

  private final StaffPages pages;
  private final InventoryScreen inventory;
  private final CatalogScreen catalog;
  private final DisplayText dates;

  InventoryController(
      StaffPages pages, InventoryScreen inventory, CatalogScreen catalog, DisplayText dates) {
    this.pages = pages;
    this.inventory = inventory;
    this.catalog = catalog;
    this.dates = dates;
  }

  /** 単品を選ぶ前の画面です。 */
  @GetMapping(INVENTORY)
  ModelAndView list(SessionToken token) {
    return pages.open(
        token,
        INVENTORY,
        opened ->
            pages.showOr(
                itemRows(token),
                opened,
                rows ->
                    pages
                        .page(TEMPLATE, INVENTORY, opened)
                        .addObject("items", rows)
                        .addObject("errors", StockErrors.NONE)));
  }

  /**
   * 選んだ単品の入力の画面です。
   *
   * @param saved 保存した直後に付く印。あれば「保存しました。」を出す
   */
  @GetMapping(STOCK)
  ModelAndView stock(
      SessionToken token,
      @PathVariable String itemId,
      @RequestParam(required = false) String saved) {
    return pages.open(
        token,
        INVENTORY,
        opened ->
            pages.showOr(
                inventory.stockForm(token, itemId),
                opened,
                stock ->
                    show(token, opened, stock, StockEntry.of(stock))
                        .addObject("saved", saved != null)));
  }

  @PostMapping(STOCK)
  ModelAndView save(
      SessionToken token,
      @PathVariable String itemId,
      @RequestParam MultiValueMap<String, String> values) {
    StockEntry entry = StockEntry.in(FormInput.of(values));
    Result<StockForm> result = inventory.save(token, itemId, entry.input());
    if (result instanceof Result.Ok<StockForm>(StockForm stock)) {
      return new ModelAndView("redirect:" + INVENTORY + "/" + stock.itemId() + "?saved=1");
    }
    return again(result, token, itemId, entry);
  }

  /** 入力欄を最新の内容に変えます。自分の入力は、直せない参考として画面に残します（AC4.3.1）。 */
  @PostMapping(STOCK + "/latest")
  ModelAndView latest(
      SessionToken token,
      @PathVariable String itemId,
      @RequestParam MultiValueMap<String, String> values) {
    StockEntry mine = StockEntry.in(FormInput.of(values));
    return pages.open(
        token,
        INVENTORY,
        opened ->
            pages.showOr(
                inventory.stockForm(token, itemId),
                opened,
                stock ->
                    show(token, opened, stock, StockEntry.of(stock))
                        .addObject("reference", mine.reference())));
  }

  /** JavaScript が動かないときに、行を足すか外します。何も保存しません。 */
  @PostMapping(STOCK + "/rows")
  ModelAndView rows(
      SessionToken token,
      @PathVariable String itemId,
      @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    StockEntry entry = StockEntry.in(form).changed(form.get("change"));
    return pages.open(
        token,
        INVENTORY,
        opened ->
            pages.showOr(
                inventory.stockForm(token, itemId),
                opened,
                stock -> show(token, opened, stock, entry)));
  }

  /** 入荷した日から、使える最後の日の文章だけを返します。画面の入荷日の欄の横に、その場で出すためです（BR24.6）。 */
  @GetMapping(STOCK + "/usable-until")
  ModelAndView usableUntil(
      SessionToken token,
      @PathVariable String itemId,
      @RequestParam(defaultValue = "") String arrivedOn) {
    return pages.open(
        token,
        INVENTORY,
        opened -> {
          Result<java.time.LocalDate> result = inventory.usableUntil(token, itemId, arrivedOn);
          return result.refusedFor(RefusalReason.INVALID_INPUT)
              ? PlainText.of(HttpStatus.UNPROCESSABLE_CONTENT, "日付の形で入力してください。")
              : pages.showOr(
                  result, opened, date -> PlainText.of(HttpStatus.OK, dates.staffDate(date)));
        });
  }

  private ModelAndView again(
      Result<?> result, SessionToken token, String itemId, StockEntry entry) {
    ModelAndView page =
        pages.again(
            result, token, StockField.TEXTS, opened -> unsaved(token, opened, itemId, entry));
    if (page.getViewName() != null && page.getViewName().startsWith("redirect:")) {
      return page;
    }
    // 最新の内容を見るには、入力を送って、参考として残すため、案内のリンクは使わない
    page.getModel().remove("latestAddress");
    if (page.getModel().get("fieldErrors") instanceof FieldErrors errors) {
      page.addObject("errors", new StockErrors(errors));
    }
    return page.addObject("conflict", result.refusedFor(RefusalReason.ALREADY_UPDATED));
  }

  /** 保存できなかった画面です。入力はそのまま残します。故障の後は、読み直さずに入力だけを出します（NFR8.5）。 */
  private ModelAndView unsaved(
      SessionToken token, OpenedScreen opened, String itemId, StockEntry entry) {
    ModelAndView page =
        pages
            .page(TEMPLATE, INVENTORY, opened)
            .addObject("items", List.of())
            .addObject("entry", entry)
            .addObject("errors", StockErrors.NONE);
    if (opened == null
        || !(inventory.stockForm(token, itemId) instanceof Result.Ok<StockForm>(StockForm stock))) {
      return page;
    }
    return pages.showOr(itemRows(token), opened, rows -> withStock(page, rows, stock, entry));
  }

  /** 選んだ単品の画面を作ります。 */
  private ModelAndView show(
      SessionToken token, OpenedScreen opened, StockForm stock, StockEntry entry) {
    return pages.showOr(
        itemRows(token),
        opened,
        rows ->
            withStock(
                pages.page(TEMPLATE, INVENTORY, opened).addObject("errors", StockErrors.NONE),
                rows,
                stock,
                entry));
  }

  private static ModelAndView withStock(
      ModelAndView page, List<ItemRow> rows, StockForm stock, StockEntry entry) {
    List<ItemRow> shown = rows.stream().map(row -> row.selectedIf(stock.itemId())).toList();
    return page.addObject("items", shown)
        .addObject("item", shown.stream().filter(ItemRow::selected).findFirst().orElse(null))
        .addObject("stock", stock)
        .addObject("entry", entry)
        .addObject("pastArrivals", stock.arrivals().stream().filter(a -> !a.editable()).toList());
  }

  /** 単品の一覧です。単品の名前は商品の部品から、数えた日は在庫の部品から、1 回ずつ読んで合わせます。 */
  private Result<List<ItemRow>> itemRows(SessionToken token) {
    return inventory
        .counts(token)
        .then(counts -> {
          Map<Long, StockCount> byItem =
              counts.stream().collect(Collectors.toMap(StockCount::itemId, Function.identity()));
          return catalog
              .items(token)
              .map(items ->
                  items.stream().map(item -> ItemRow.of(item, byItem.get(item.itemId()))).toList());
        });
  }

  /**
   * 一覧の 1 行です。
   *
   * @param missingToday 今日の在庫がまだ入っていないとき true。一度も数えていない単品も含む（BR24.5）
   */
  public record ItemRow(
      long itemId, String name, int shelfLifeDays, boolean missingToday, boolean selected) {

    static ItemRow of(ItemView item, StockCount count) {
      return new ItemRow(
          item.itemId(),
          item.name(),
          item.shelfLifeDays(),
          count == null || count.missingToday(),
          false);
    }

    ItemRow selectedIf(long chosen) {
      return new ItemRow(itemId, name, shelfLifeDays, missingToday, itemId == chosen);
    }
  }
}
