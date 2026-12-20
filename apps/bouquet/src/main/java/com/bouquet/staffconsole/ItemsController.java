package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.ITEMS;

import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.catalog.screen.ProductToChange;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.staffconsole.ProductNotice.Kind;
import com.bouquet.web.FormInput;
import com.bouquet.web.OpenedScreen;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.util.CollectionUtils;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 単品の一覧（S-04）と、登録と修正（S-04b）です。 */
@Controller
class ItemsController {

  private final StaffPages pages;
  private final CatalogScreen catalog;

  ItemsController(StaffPages pages, CatalogScreen catalog) {
    this.pages = pages;
    this.catalog = catalog;
  }

  /**
   * 一覧を出します。
   *
   * @param query 今保存した単品の知らせ。{@link ProductNotice} が読む
   */
  @GetMapping(ITEMS)
  ModelAndView items(SessionToken token, @RequestParam MultiValueMap<String, String> query) {
    return pages.open(
        token,
        ITEMS,
        opened ->
            pages.showOr(
                catalog.items(token),
                opened,
                items ->
                    pages
                        .page("items", ITEMS, opened)
                        .addObject("items", items)
                        .addObject("productNotice", noticeIn(query, items))));
  }

  @GetMapping(StaffMenu.NEW_ITEM)
  ModelAndView newItem(SessionToken token) {
    return pages.open(token, ITEMS, opened -> form(opened, FormInput.empty(), null));
  }

  @GetMapping("/staff/items/{itemId}/edit")
  ModelAndView edit(SessionToken token, @PathVariable String itemId) {
    return pages.open(
        token,
        ITEMS,
        opened ->
            pages.showOr(
                catalog.itemToChange(token, itemId),
                opened,
                found -> form(opened, inputOf(found), itemId)));
  }

  @PostMapping(ITEMS)
  ModelAndView register(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    return savedOr(
        catalog.registerItem(token, registrationIn(form)), Kind.REGISTERED, token, form, null);
  }

  @PostMapping("/staff/items/{itemId}")
  ModelAndView change(
      SessionToken token,
      @PathVariable String itemId,
      @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    return savedOr(
        catalog.changeItem(token, itemId, form.get("revision"), registrationIn(form)),
        Kind.SAVED,
        token,
        form,
        itemId);
  }

  private ModelAndView savedOr(
      Result<ItemView> result, Kind kind, SessionToken token, FormInput form, String itemId) {
    return result instanceof Result.Ok<ItemView>(ItemView item)
        ? new ModelAndView("redirect:" + kind.listAddress(ITEMS, item.itemId()))
        : pages.again(result, token, ProductField.ITEM_TEXTS, opened -> form(opened, form, itemId));
  }

  /** 入力の画面です。itemId は直す単品の番号で、登録では null です。 */
  private ModelAndView form(OpenedScreen opened, FormInput form, String itemId) {
    return pages
        .page("item-form", ITEMS, opened)
        .addObject("form", form)
        .addObject("itemId", itemId);
  }

  private static ProductNotice noticeIn(MultiValueMap<String, String> query, List<ItemView> items) {
    Map<String, String> names =
        items.stream()
            .collect(Collectors.toMap(item -> String.valueOf(item.itemId()), ItemView::name));
    return ProductNotice.in(FormInput.of(query), names, Kind.REGISTERED, Kind.SAVED);
  }

  private static FormInput inputOf(ProductToChange<ItemView> found) {
    ItemView item = found.content();
    return FormInput.of(
        CollectionUtils.toMultiValueMap(
            Map.of(
                "name", List.of(item.name()),
                "shelfLifeDays", List.of(String.valueOf(item.shelfLifeDays())),
                "purchaseUnit", List.of(String.valueOf(item.purchaseUnit())),
                "leadTimeDays", List.of(String.valueOf(item.leadTimeDays())),
                "supplierName", List.of(item.supplierName()),
                "revision", List.of(String.valueOf(found.revision())))));
  }

  private static ItemRegistration registrationIn(FormInput form) {
    return new ItemRegistration(
        form.get("name"),
        form.get("shelfLifeDays"),
        form.get("purchaseUnit"),
        form.get("leadTimeDays"),
        form.get("supplierName"));
  }
}
