package com.bouquet.staffconsole;

import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.FormInput;
import com.bouquet.web.OpenedScreen;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 単品の一覧（S-04）と登録（S-04b）です。 */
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
   * @param registered 今登録した単品の番号。一覧にあれば、登録したことを知らせる
   */
  @GetMapping(StaffMenu.ITEMS)
  ModelAndView items(SessionToken token, @RequestParam(defaultValue = "") String registered) {
    return pages.open(
        token,
        StaffMenu.ITEMS,
        opened ->
            pages.showOr(
                catalog.items(token),
                opened,
                items ->
                    pages
                        .page("items", StaffMenu.ITEMS, opened)
                        .addObject("items", items)
                        .addObject(
                            "registeredName",
                            items.stream()
                                .filter(item -> registered.equals(String.valueOf(item.itemId())))
                                .map(ItemView::name)
                                .findFirst()
                                .orElse(null))));
  }

  @GetMapping(StaffMenu.NEW_ITEM)
  ModelAndView newItem(SessionToken token) {
    return pages.open(token, StaffMenu.ITEMS, opened -> form(opened, FormInput.empty()));
  }

  @PostMapping("/staff/items")
  ModelAndView register(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    Result<ItemView> result =
        catalog.registerItem(
            token,
            new ItemRegistration(
                form.get("name"),
                form.get("shelfLifeDays"),
                form.get("purchaseUnit"),
                form.get("leadTimeDays"),
                form.get("supplierName")));
    return result instanceof Result.Ok<ItemView>(ItemView item)
        ? new ModelAndView("redirect:" + StaffMenu.ITEMS + "?registered=" + item.itemId())
        : pages.again(result, token, opened -> form(opened, form));
  }

  private ModelAndView form(OpenedScreen opened, FormInput form) {
    return pages.page("item-form", StaffMenu.ITEMS, opened).addObject("form", form);
  }
}
