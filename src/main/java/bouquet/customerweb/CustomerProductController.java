package bouquet.customerweb;

import bouquet.catalog.Catalog;
import bouquet.catalog.PhotoSize;
import bouquet.catalog.Product;
import bouquet.catalog.ProductPhotos;
import bouquet.ordering.Calendar;
import bouquet.ordering.CalendarService;
import bouquet.shared.JapaneseText;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 花束を選ぶ（C2）。注文できる商品の一覧、詳細、届け日の暦。 */
@Controller
class CustomerProductController {
  /** その人のブラウザにだけ 1 日覚えさせる。番号は写真ごとに違う。 */
  private static final String CACHE = "private, max-age=86400";

  private final Catalog catalog;
  private final CalendarService calendars;
  private final ProductPhotos photos;
  private final bouquet.ordering.SweepThrottle sweep;

  CustomerProductController(
      Catalog catalog,
      CalendarService calendars,
      ProductPhotos photos,
      bouquet.ordering.SweepThrottle sweep) {
    this.catalog = catalog;
    this.calendars = calendars;
    this.photos = photos;
    this.sweep = sweep;
  }

  /** 暦の 1 日。 */
  public record DayView(
      String value, String label, String shipLabel, boolean isAvailable, String reason) {}

  /** 暦の 1 週間。 */
  public record WeekView(List<DayView> days) {}

  @GetMapping(CustomerPaths.ROOT)
  ModelAndView root() {
    return CustomerPages.redirect(CustomerPaths.PRODUCTS);
  }

  @GetMapping(CustomerPaths.PRODUCTS)
  @CustomerScreen
  ModelAndView list() {
    sweep.trigger();
    var model = new HashMap<String, Object>();
    model.put("products", catalog.listOrderableProducts());
    return CustomerPages.show("shop/products", model);
  }

  @GetMapping(CustomerPaths.PRODUCTS + "/{productCode}")
  @CustomerScreen
  ModelAndView show(
      @PathVariable String productCode, @RequestParam(required = false) @Nullable String date) {
    var product =
        catalog.listOrderableProducts().stream()
            .filter(candidate -> candidate.productCode().equals(productCode))
            .findFirst()
            .orElseThrow(() -> new CustomerFailureException(CustomerFailure.PRODUCT_NOT_FOUND));
    var calendar = calendars.getCalendar(productCode);
    var model = new HashMap<String, Object>();
    model.put("product", product);
    model.put("weeks", weeksOf(calendar));
    model.put("isCalendarShown", calendar.isComputed() && !calendar.days().isEmpty());
    model.put("hasCalendarFailed", !calendar.isComputed());
    model.put("selected", date == null ? "" : date);
    model.put("hasAvailableDay", calendar.days().stream().anyMatch(Calendar.Day::isAvailable));
    return CustomerPages.show("shop/product", model);
  }

  @GetMapping(CustomerPaths.PHOTOS + "/{photoId}")
  void photo(@PathVariable String photoId, HttpServletResponse response) throws IOException {
    sendPhoto(photoId, PhotoSize.LARGE, response);
  }

  @GetMapping(CustomerPaths.PHOTOS + "/{photoId}/small")
  void smallPhoto(@PathVariable String photoId, HttpServletResponse response) throws IOException {
    sendPhoto(photoId, PhotoSize.SMALL, response);
  }

  private void sendPhoto(String photoId, PhotoSize size, HttpServletResponse response)
      throws IOException {
    var photo =
        photos
            .read(photoId, size)
            .orElseThrow(() -> new CustomerFailureException(CustomerFailure.NOT_FOUND));
    var bytes = photo.file().toBytes();
    response.setHeader("Cache-Control", CACHE);
    response.setContentType(photo.contentType());
    response.setContentLength(bytes.length);
    response.getOutputStream().write(bytes);
  }

  private static List<WeekView> weeksOf(Calendar calendar) {
    var weeks = new ArrayList<WeekView>();
    var current = new ArrayList<DayView>();
    for (var day : calendar.days()) {
      if (day.deliveryDate().getDayOfWeek() == DayOfWeek.MONDAY && !current.isEmpty()) {
        weeks.add(new WeekView(List.copyOf(current)));
        current.clear();
      }
      current.add(viewOf(day));
    }
    if (!current.isEmpty()) {
      weeks.add(new WeekView(List.copyOf(current)));
    }
    return weeks;
  }

  private static DayView viewOf(Calendar.Day day) {
    LocalDate date = day.deliveryDate();
    return new DayView(
        date.toString(),
        JapaneseText.date(date),
        JapaneseText.date(date.minusDays(1)),
        day.isAvailable(),
        day.reason());
  }

  /** 商品の詳細の表示に使う、価格の文字。 */
  static String priceOf(Product product) {
    return JapaneseText.money(product.priceIncludingTax());
  }
}
