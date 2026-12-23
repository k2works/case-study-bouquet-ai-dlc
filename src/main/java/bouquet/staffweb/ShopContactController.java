package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.catalog.ShopContact;
import bouquet.catalog.ShopContactInput;
import bouquet.catalog.ShopContacts;
import bouquet.shared.InputNormalizer;
import bouquet.shared.Refusal;
import bouquet.staffweb.BasicInfoPages.Difference;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 店の連絡先（S8、F15）。 */
@Controller
class ShopContactController {
  private static final String PATH = "/basic-info/shop-contact";

  /** まだ登録されていないことを表す、版の代わりの値。 */
  private static final String NOT_YET = "none";

  private final ShopContacts contacts;
  private final BasicInfoPages pages;

  ShopContactController(ShopContacts contacts, BasicInfoPages pages) {
    this.contacts = contacts;
    this.pages = pages;
  }

  /** 店の連絡先のフォームに入れた文字。 */
  public record Form(String phoneNumber, String receptionHours) {

    ShopContactInput toInput() {
      return new ShopContactInput(
          InputNormalizer.phoneNumber(phoneNumber), InputNormalizer.text(receptionHours));
    }
  }

  @Screen
  @GetMapping(PATH)
  ModelAndView open(@RequestParam(required = false) @Nullable String saved) {
    var contact = contacts.getShopContact();
    var form =
        contact
            .map(one -> new Form(one.phoneNumber(), one.receptionHours()))
            .orElseGet(() -> new Form("", ""));
    var version = contact.map(one -> String.valueOf(one.version())).orElse(NOT_YET);
    var notice = contact.isEmpty() ? null : noticeOf(saved);
    return show(200, notice, version, form, FormErrors.NONE);
  }

  private static @Nullable String noticeOf(@Nullable String saved) {
    if (saved == null) {
      return null;
    }
    return switch (saved) {
      case "changed" -> "店の連絡先を保存しました。";
      case "unchanged" -> "変更はありません。";
      default -> null;
    };
  }

  @PostMapping(PATH)
  ModelAndView save(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(defaultValue = "") String phoneNumber,
      @RequestParam(defaultValue = "") String receptionHours,
      HttpServletRequest request) {
    var form = new Form(phoneNumber, receptionHours);
    var input = form.toInput();
    var readVersion = version.equals(NOT_YET) ? null : BasicInfoPages.readVersion(version);
    var result = contacts.save(identity.actor(), readVersion, input);
    if (result.isDone()) {
      return Pages.redirect(
          PATH + "?saved=" + (result.value().isChanged() ? "changed" : "unchanged"));
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, refusal.reason());
      return show(422, null, version, form, new FormErrors(refusal.fieldErrors()));
    }
    var conflict = BasicInfoPages.conflictIn(request, refusal, Failure.NOT_FOUND);
    var current = (ShopContact) conflict.currentValue();
    return pages.conflict(
        "店の連絡先",
        PATH,
        conflict,
        List.of(
            new Difference("phoneNumber", "電話番号", current.phoneNumber(), input.phoneNumber()),
            new Difference(
                "receptionHours", "受付時間", current.receptionHours(), input.receptionHours())));
  }

  private ModelAndView show(
      int status, @Nullable String notice, String version, Form form, FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("version", version);
    model.put("isRegistered", !version.equals(NOT_YET));
    model.put("form", form);
    model.put("errors", errors);
    return pages.show("staff/shop-contact", status, notice, model);
  }
}
