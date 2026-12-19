package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.NEW_BOUQUET;

import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.FormInput;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 花束の登録（S-05b）です。 */
@Controller
class BouquetsController {

  private final StaffPages pages;
  private final CatalogScreen catalog;

  BouquetsController(StaffPages pages, CatalogScreen catalog) {
    this.pages = pages;
    this.catalog = catalog;
  }

  /**
   * 空の入力欄を出します。
   *
   * @param registered 今登録した花束の番号。販売中の花束にあれば、登録したことを知らせる
   */
  @GetMapping(NEW_BOUQUET)
  ModelAndView newBouquet(SessionToken token, @RequestParam(defaultValue = "") String registered) {
    return pages.open(
        token,
        NEW_BOUQUET,
        operator ->
            pages.showOr(
                registeredName(registered),
                operator,
                name ->
                    formWithItems(token, operator, FormInput.empty(), BouquetRows.initial())
                        .addObject("registeredName", name)));
  }

  /** JavaScript が動かないときに、行を足すか外します。何も保存しません。 */
  @PostMapping("/staff/bouquets/rows")
  ModelAndView changeRows(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    return pages.open(
        token,
        NEW_BOUQUET,
        operator ->
            formWithItems(token, operator, form, BouquetRows.in(form).changed(form.get("change"))));
  }

  @PostMapping("/staff/bouquets")
  ModelAndView register(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    BouquetRows rows = BouquetRows.in(form);
    Result<BouquetSnapshot> result =
        catalog.registerBouquet(
            token, new BouquetRegistration(form.get("name"), form.get("price"), rows.lines()));
    return result instanceof Result.Ok<BouquetSnapshot>(BouquetSnapshot bouquet)
        ? new ModelAndView("redirect:" + NEW_BOUQUET + "?registered=" + bouquet.bouquetId())
        : pages.again(
            result,
            token,
            operator -> form(operator, form, rows, ItemChoices.parse(form.get("choices"))));
  }

  /** 登録した花束の名前です。番号がないか、見つからなければ空の文字です。 */
  private Result<String> registeredName(String registered) {
    if (registered.isEmpty()) {
      return Result.ok("");
    }
    return catalog
        .onSaleBouquets()
        .map(bouquets ->
            bouquets.stream()
                .filter(bouquet -> registered.equals(String.valueOf(bouquet.bouquetId())))
                .map(BouquetSnapshot::name)
                .findFirst()
                .orElse(""));
  }

  private ModelAndView formWithItems(
      SessionToken token, OperatorView operator, FormInput form, BouquetRows rows) {
    Result<List<ItemView>> items = catalog.items(token);
    return pages.showOr(
        items, operator, found -> form(operator, form, rows, ItemChoices.of(found)));
  }

  private ModelAndView form(
      OperatorView operator, FormInput form, BouquetRows rows, ItemChoices choices) {
    return pages
        .page("bouquet-form", NEW_BOUQUET, operator)
        .addObject("form", form)
        .addObject("rows", rows)
        .addObject("itemChoices", choices);
  }
}
