package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.BOUQUETS;
import static com.bouquet.staffconsole.StaffMenu.NEW_BOUQUET;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ProductToChange;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.staffconsole.ProductNotice.Kind;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FormInput;
import com.bouquet.web.OpenedScreen;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.util.CollectionUtils;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 花束の登録と修正（S-05b）です。 */
@Controller
class BouquetFormController {

  private static final String SALE_STATUS = "saleStatus";

  /** 行ごとにすべての単品を出している画面の、隠れた欄の名前です。誤りの後も、同じ出し方を続けます。 */
  private static final String ALL_ITEMS = "allItems";

  private final StaffPages pages;
  private final CatalogScreen catalog;

  BouquetFormController(StaffPages pages, CatalogScreen catalog) {
    this.pages = pages;
    this.catalog = catalog;
  }

  /** 空の入力欄を出します。状態は、はじめに「販売中」を選んでおきます（BR14.6）。 */
  @GetMapping(NEW_BOUQUET)
  ModelAndView newBouquet(SessionToken token) {
    FormInput onSale =
        FormInput.of(
            CollectionUtils.toMultiValueMap(
                Map.of(SALE_STATUS, List.of(SaleStatus.ON_SALE.name()))));
    return pages.open(
        token,
        BOUQUETS,
        opened ->
            formWithItems(token, opened, new Entry(null, onSale, BouquetRows.initial(), false)));
  }

  @GetMapping("/staff/bouquets/{bouquetId}/edit")
  ModelAndView edit(SessionToken token, @PathVariable String bouquetId) {
    return pages.open(
        token,
        BOUQUETS,
        opened ->
            pages.showOr(
                catalog.bouquetToChange(token, bouquetId),
                opened,
                found ->
                    formWithItems(
                        token,
                        opened,
                        new Entry(
                            bouquetId, inputOf(found), BouquetRows.of(found.content()), false))));
  }

  /** JavaScript が動かないときに、登録の画面の行を足すか外すか、単品の一覧をすべて出します。何も保存しません。 */
  @PostMapping("/staff/bouquets/rows")
  ModelAndView changeNewRows(
      SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    return pages.open(
        token,
        BOUQUETS,
        opened -> formWithItems(token, opened, Entry.withChangedRows(null, values)));
  }

  /** JavaScript が動かないときに、修正の画面で同じことをします。更新の回数も引き継ぎ、何も保存しません。 */
  @PostMapping("/staff/bouquets/{bouquetId}/rows")
  ModelAndView changeRows(
      SessionToken token,
      @PathVariable String bouquetId,
      @RequestParam MultiValueMap<String, String> values) {
    return pages.open(
        token,
        BOUQUETS,
        opened ->
            pages.showOr(
                catalog.bouquetToChange(token, bouquetId),
                opened,
                _ -> formWithItems(token, opened, Entry.withChangedRows(bouquetId, values))));
  }

  @PostMapping(BOUQUETS)
  ModelAndView register(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    Entry entry = Entry.in(null, values);
    return savedOr(
        catalog.registerBouquet(token, entry.registration()), Kind.REGISTERED, token, entry);
  }

  @PostMapping("/staff/bouquets/{bouquetId}")
  ModelAndView change(
      SessionToken token,
      @PathVariable String bouquetId,
      @RequestParam MultiValueMap<String, String> values) {
    Entry entry = Entry.in(bouquetId, values);
    return savedOr(
        catalog.changeBouquet(token, bouquetId, entry.form().get("revision"), entry.registration()),
        Kind.SAVED,
        token,
        entry);
  }

  private ModelAndView savedOr(
      Result<BouquetSnapshot> result, Kind kind, SessionToken token, Entry entry) {
    if (result instanceof Result.Ok<BouquetSnapshot>(BouquetSnapshot bouquet)) {
      return new ModelAndView("redirect:" + kind.listAddress(BOUQUETS, bouquet.bouquetId()));
    }
    ModelAndView page =
        pages.again(
            result,
            token,
            ProductField.BOUQUET_TEXTS,
            opened ->
                form(
                    opened,
                    entry,
                    ItemChoices.parse(entry.form().get("choices"), entry.showsAllItems())));
    return page.getModel().get("fieldErrors") instanceof FieldErrors errors
        ? page.addObject("rowErrors", new RowErrors(errors))
        : page;
  }

  private ModelAndView formWithItems(SessionToken token, OpenedScreen opened, Entry entry) {
    return pages.showOr(
        catalog.items(token),
        opened,
        items -> form(opened, entry, ItemChoices.of(items, entry.showsAllItems())));
  }

  private ModelAndView form(OpenedScreen opened, Entry entry, ItemChoices choices) {
    return pages
        .page("bouquet-form", BOUQUETS, opened)
        .addObject("bouquetId", entry.bouquetId())
        .addObject("form", entry.form())
        .addObject("rows", entry.rows())
        .addObject("rowErrors", RowErrors.NONE)
        .addObject("itemChoices", choices);
  }

  private static FormInput inputOf(ProductToChange<BouquetSnapshot> found) {
    BouquetSnapshot bouquet = found.content();
    return FormInput.of(
        CollectionUtils.toMultiValueMap(
            Map.of(
                "name",
                List.of(bouquet.name()),
                "price",
                List.of(String.valueOf(bouquet.price())),
                SALE_STATUS,
                List.of(bouquet.saleStatus().name()),
                "revision",
                List.of(String.valueOf(found.revision())))));
  }

  /**
   * 画面に入っている内容です。
   *
   * @param bouquetId 直す花束の番号。登録では null
   * @param showsAllItems 行ごとにすべての単品を出すか
   */
  private record Entry(String bouquetId, FormInput form, BouquetRows rows, boolean showsAllItems) {

    static Entry in(String bouquetId, MultiValueMap<String, String> values) {
      FormInput form = FormInput.of(values);
      return new Entry(
          bouquetId, form, BouquetRows.in(form).orOneEmpty(), "true".equals(form.get(ALL_ITEMS)));
    }

    static Entry withChangedRows(String bouquetId, MultiValueMap<String, String> values) {
      FormInput form = FormInput.of(values);
      return new Entry(bouquetId, form, BouquetRows.in(form).changed(form.get("change")), true);
    }

    BouquetRegistration registration() {
      return new BouquetRegistration(
          form.get("name"), form.get("price"), form.get(SALE_STATUS), rows.lines());
    }
  }
}
