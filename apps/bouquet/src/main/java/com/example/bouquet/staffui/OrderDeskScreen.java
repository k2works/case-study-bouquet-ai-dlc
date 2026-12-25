package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderCancellation;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderDetail;
import com.example.bouquet.ordering.application.OrderPage;
import com.example.bouquet.ordering.application.OrderStatus;
import com.example.bouquet.ordering.application.OrderSummary;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.servlet.ModelAndView;

/**
 * S2 受注一覧の組み立て（W7、W34 から W37、LC27）。一覧を読み、選んだ受注の内容を読み、選べる日とページの移動を作り、知らせを付ける。
 *
 * <p>状態を持たず、保存先は Ordering を通してだけ読む。何も保存しない（SD31）。操作の場所を移す先は、1 つだけ決めて値（focusTarget）でひな型に渡す（RD75）。
 */
@Component
class OrderDeskScreen {

  static final String SCREEN = "staffui/orders";

  /** 操作の場所を移す先を、ひな型に渡す名前（RD75）。 */
  static final String FOCUS = "focusTarget";

  /** 電話の注文の知らせに操作の場所を移すときの、focusTarget の値。 */
  static final String FOCUS_PHONE_NOTICE = "phoneNotice";

  /** 取り消しの知らせ。 */
  static final String FOCUS_CANCEL_NOTICE = "cancelNotice";

  /** 内容の取り消しの文（BR45.1）。 */
  static final String FOCUS_CANCEL_STATE = "cancelState";

  /** 「この受注は見つかりません」。 */
  static final String FOCUS_NOT_FOUND = "notFound";

  /** cancel=notFound で移った先の「この受注は見つかりません」。アドレスから cancel を除く印も付ける。 */
  static final String FOCUS_CANCEL_NOT_FOUND = "cancelNotFound";

  /** 一覧を読めない文。 */
  static final String FOCUS_LIST_FAILED = "listFailed";

  /** 内容を読めない文。 */
  static final String FOCUS_DETAIL_FAILED = "detailFailed";

  private final Ordering ordering;
  private final OperationLog operationLog;

  OrderDeskScreen(Ordering ordering, OperationLog operationLog) {
    this.ordering = ordering;
    this.operationLog = operationLog;
  }

  /** アドレスの選び方の S2。一覧を読めなければ、内容は読まずに、見出しと文と番号だけを示す（BR32.1、OD12）。 */
  ModelAndView show(OffsetDateTime now, MultiValueMap<String, String> query) {
    Built built = build(now, query);
    return withNotice(built.screen(), query, built.reading());
  }

  /**
   * 取り消しの確かめの POST の答え（W50、BR45.3、BR45.4、RD72、RD75）。送られた選び方の一覧と受注の内容を示し、取り消せる受注なら確認の窓を開く。
   * 取り消せないとき、見つからないとき、読めないときは、窓を開かずに、その文に操作の場所を移す。
   *
   * @param form 受注番号がちょうど 1 つで、決まった形のもの
   */
  ModelAndView check(OffsetDateTime now, MultiValueMap<String, String> form) {
    Built built = build(now, form);
    ModelAndView screen = built.screen();
    return switch (built.reading().kind()) {
      case READ -> openDialog(screen, built.reading().detail().orElseThrow());
      case NOT_FOUND -> screen.addObject(FOCUS, FOCUS_NOT_FOUND);
      case LIST_FAILED -> screen.addObject(FOCUS, FOCUS_LIST_FAILED);
      case DETAIL_FAILED -> screen.addObject(FOCUS, FOCUS_DETAIL_FAILED);
    };
  }

  /** 受注番号を読めない POST の答え（BR45.9、SD50）。受注番号は使わず、送られた選び方の一覧だけを示し、知らせに操作の場所を移す。送られた値は画面に出さない。 */
  ModelAndView unreadable(OffsetDateTime now, MultiValueMap<String, String> form) {
    MultiValueMap<String, String> withoutOrder = new LinkedMultiValueMap<>(form);
    withoutOrder.remove(PhoneOrderNotice.ORDER);
    ModelAndView screen = build(now, withoutOrder).screen();
    if (screen.getStatus() == null) {
      screen.setStatus(HttpStatus.NOT_FOUND);
    }
    return withCancelNotice(screen, CancelNotice.unreadableNumber());
  }

  /**
   * 取り消しが故障したときの答え（BR45.6、RD67）。500
   * で、送られた選び方の一覧と受注の内容を読み直し、故障の知らせに操作の場所を移す。内容を読めれば、今の状態のボタンか文が出る。窓は開かない。
   *
   * @param inquiryNumber 今の要求の問い合わせの番号。読み直しの故障の文と同じ番号になる
   */
  ModelAndView cancelFailed(
      OffsetDateTime now, MultiValueMap<String, String> form, String inquiryNumber) {
    ModelAndView screen = build(now, form).screen();
    screen.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    return withCancelNotice(screen, CancelNotice.fault(inquiryNumber));
  }

  /** 取り消せる受注なら窓を、取り消せなければ内容の文に操作の場所を移す（BR45.3、BR45.4）。 */
  private static ModelAndView openDialog(ModelAndView screen, OrderDetail detail) {
    if (detail.cancellation() != OrderCancellation.POSSIBLE) {
      return screen.addObject(FOCUS, FOCUS_CANCEL_STATE);
    }
    OrderSummary summary = detail.summary();
    return screen.addObject(
        "cancelDialog",
        summary.orderNumber()
            + "　"
            + summary.bouquetName()
            + "（出荷日 "
            + DateTexts.dateWithDay(summary.shippingDate())
            + "）");
  }

  /** 取り消しの知らせを付け、そこに操作の場所を移す（RD75 の表のいちばん上の行）。 */
  private static ModelAndView withCancelNotice(ModelAndView screen, CancelNotice notice) {
    return screen.addObject("cancelNotice", notice).addObject(FOCUS, FOCUS_CANCEL_NOTICE);
  }

  /**
   * 選び方の一覧と、受注番号があればその内容を読む。一覧を読めなければ、内容は読まない（BR32.1、OD12）。
   *
   * @return 組み立てた画面と、知らせを選ぶための読めたかどうか
   */
  private Built build(OffsetDateTime now, MultiValueMap<String, String> query) {
    OrderChoice choice = OrderChoice.of(query);
    OrderPage found;
    try {
      found = ordering.listOrders(choice.query(), now);
    } catch (RuntimeException fault) {
      operationLog.fault("listOrders", fault);
      ModelAndView failed =
          new ModelAndView(SCREEN)
              .addObject("listFailed", true)
              .addObject("inquiryNumber", operationLog.currentId());
      failed.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      return new Built(failed, DetailReading.LIST_FAILED);
    }
    Shown shown = Shown.of(choice, found);
    ModelAndView screen =
        new ModelAndView(SCREEN)
            .addObject("listFailed", false)
            .addObject("shown", shown)
            .addObject(
                "rows",
                found.orders().stream().map(order -> Row.of(order, shown, choice.order())).toList())
            .addObject(
                "deliveryOptions",
                options(
                    found.selectableDeliveryDates(), found.appliedDeliveryDate(), choice.past()))
            .addObject(
                "shippingOptions",
                options(
                    found.selectableShippingDates(), found.appliedShippingDate(), choice.past()))
            .addObject("pages", Pages.of(shown, found.totalCount()).orElse(null))
            .addObject("address", shown.address(choice.order()));
    DetailReading reading =
        choice
            .order()
            .map(number -> addDetail(screen, number, now))
            .orElse(DetailReading.NOT_FOUND);
    return new Built(screen, reading);
  }

  /** 組み立てた画面と、内容を読めたかどうか。 */
  private record Built(ModelAndView screen, DetailReading reading) {}

  /**
   * 受注 1 件の内容。見つからなければ 404、読めなければ 500 で、一覧はそのまま示す（BR31.4、BR32.1）。
   *
   * @return 知らせを選ぶための、読めたかどうかと読めた内容
   */
  private DetailReading addDetail(ModelAndView screen, String number, OffsetDateTime now) {
    try {
      Optional<OrderDetail> detail = ordering.getOrder(number, now);
      if (detail.isPresent()) {
        screen.addObject("detail", Detail.of(detail.get())).addObject("detailState", "shown");
        return DetailReading.read(detail.get());
      }
      screen.setStatus(HttpStatus.NOT_FOUND);
      screen.addObject("detailState", "notFound");
      return DetailReading.NOT_FOUND;
    } catch (RuntimeException fault) {
      operationLog.fault("getOrder", fault);
      screen.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      screen
          .addObject("detailState", "failed")
          .addObject("inquiryNumber", operationLog.currentId());
      return DetailReading.DETAIL_FAILED;
    }
  }

  /**
   * 電話の注文を受け付けたあとの知らせ（BR39.4）。受け付けの答えとして開いた S2
   * なので、答えの画面の印を付け、操作の場所を知らせに移す。受注番号と送り直しかどうかはアドレスから読み、保存先は読まない。
   */
  private static ModelAndView withNotice(
      ModelAndView screen, MultiValueMap<String, String> query, DetailReading reading) {
    PhoneOrderNotice.of(query, reading)
        .ifPresent(notice ->
            screen
                .addObject("phoneNotice", notice)
                .addObject("answerScreen", true)
                .addObject(FOCUS, FOCUS_PHONE_NOTICE));
    // 取り消しの知らせは電話の知らせの下に置き、操作の場所は取り消しの側に移す（RD75 の表の順）
    CancelNotice.of(query, reading).ifPresent(notice -> withCancelNotice(screen, notice));
    if (CancelNotice.pointsToMissing(query, reading)) {
      screen.addObject(FOCUS, FOCUS_CANCEL_NOT_FOUND);
    }
    return screen;
  }

  /** 目印の並び。電話の受注に「電話」、取り消した受注に「取り消し」を、この順に付ける（BR40.3、BR41.2、BR44.4、BR45.7）。受け付けた WEB の受注は空。 */
  private static List<Mark> marksOf(OrderSummary order) {
    List<Mark> marks = new ArrayList<>();
    if (order.channel() == OrderChannel.PHONE) {
      marks.add(new Mark("電話", "channel-mark"));
    }
    if (order.status() == OrderStatus.CANCELLED) {
      marks.add(new Mark("取り消し", "status-mark"));
    }
    return List.copyOf(marks);
  }

  /**
   * 目印 1 つ。色だけで見分けさせないよう、文字で示す（BR45.7）。
   *
   * @param kind 見た目の種類。class の値（channel-mark か status-mark）
   */
  record Mark(String text, String kind) {}

  /**
   * 選べる日の並び。選んだ日に受注がなければ、並びの向きに合う位置に足す（BR29.4）。
   *
   * @param newestFirst 過去の範囲なら新しい順
   */
  private static List<Option> options(
      List<LocalDate> selectable, Optional<LocalDate> applied, boolean newestFirst) {
    List<LocalDate> dates = new ArrayList<>(selectable);
    applied.filter(date -> !dates.contains(date)).ifPresent(dates::add);
    Comparator<LocalDate> direction = Comparator.naturalOrder();
    dates.sort(newestFirst ? direction.reversed() : direction);
    return dates.stream()
        .map(date ->
            new Option(
                date.toString(), DateTexts.dateWithDay(date), applied.equals(Optional.of(date))))
        .toList();
  }

  /**
   * 示している一覧の選び方。範囲に入らなかった日は「すべて」として、使った日だけを持つ（BR29.3）。
   *
   * @param page 示しているページ
   * @param totalCount 絞り込んだあとの全件数
   */
  record Shown(
      boolean past,
      Optional<LocalDate> deliveryDate,
      Optional<LocalDate> shippingDate,
      int page,
      int totalCount) {

    private static Shown of(OrderChoice choice, OrderPage found) {
      return new Shown(
          choice.past(),
          found.appliedDeliveryDate(),
          found.appliedShippingDate(),
          found.page().orElse(1),
          found.totalCount());
    }

    /** 届け日か出荷日で絞り込んでいるか。 */
    public boolean filtered() {
      return deliveryDate.isPresent() || shippingDate.isPresent();
    }

    /** 届け日の選択欄の値。「すべて」は空。 */
    public String deliveryValue() {
      return deliveryDate.map(LocalDate::toString).orElse("");
    }

    /** 出荷日の選択欄の値。「すべて」は空。 */
    public String shippingValue() {
      return shippingDate.map(LocalDate::toString).orElse("");
    }

    /** 同じ選び方の、決めたページと受注番号のアドレス。 */
    String address(int toPage, Optional<String> order) {
      return OrderChoice.address(past, deliveryDate, shippingDate, toPage, order);
    }

    private String address(Optional<String> order) {
      return address(page, order);
    }

    /** 「絞り込みを解く」のアドレス。同じ範囲の、絞り込みのない 1 ページ目（BR29.6）。 */
    public String clearAddress() {
      return OrderChoice.address(past, Optional.empty(), Optional.empty(), 1, Optional.empty());
    }

    /** 件数の文。51 件以上なら、示している件の範囲も足す（BR29.5）。 */
    public String statusText() {
      String count = "%s：%d 件".formatted(countLabel(), totalCount);
      return totalCount > OrderPage.PAGE_SIZE
          ? "%s。%d から %d 件を示しています".formatted(count, first(), last())
          : count;
    }

    /** 受注が 0 件のときの文（BR29.6）。 */
    public String emptyText() {
      if (filtered()) {
        return "条件に合う受注はありません";
      }
      return past ? "過去の受注はありません" : "今日以降の受注はありません";
    }

    private String countLabel() {
      if (filtered()) {
        return "条件に合う受注";
      }
      return past ? "過去に出荷した受注" : "今日以降に出荷する受注";
    }

    private int first() {
      return (page - 1) * OrderPage.PAGE_SIZE + 1;
    }

    private int last() {
      return Math.min(page * OrderPage.PAGE_SIZE, totalCount);
    }
  }

  /**
   * 選択欄の 1 つの日。
   *
   * @param value 送る値（2026-12-21）
   * @param text 示す文（12/21（月））
   */
  record Option(String value, String text, boolean selected) {}

  /**
   * ページの移動（BR29.5）。51 件以上のときだけ示す。
   *
   * @param previous 「前の 50 件」のアドレス。最初のページなら空
   * @param next 「次の 50 件」のアドレス。最後のページなら空
   * @param range 「51 から 100 件 / 全 230 件」
   */
  record Pages(String previous, String next, String range) {

    private static Optional<Pages> of(Shown shown, int totalCount) {
      if (totalCount <= OrderPage.PAGE_SIZE) {
        return Optional.empty();
      }
      boolean last = shown.page() * OrderPage.PAGE_SIZE >= totalCount;
      return Optional.of(
          new Pages(
              shown.page() > 1 ? shown.address(shown.page() - 1, Optional.empty()) : "",
              last ? "" : shown.address(shown.page() + 1, Optional.empty()),
              "%d から %d 件 / 全 %d 件".formatted(shown.first(), shown.last(), totalCount)));
    }
  }

  /**
   * 表の 1 行。届け先の名前を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
   *
   * @param address 受注番号のリンク。今の選び方に受注番号を足したもの（BR31.1）
   * @param current 内容を開いている受注か
   * @param marks 目印の並び（BR31.5、BR40.3、BR44.4）
   */
  record Row(
      String orderNumber,
      String orderedAt,
      String bouquetName,
      String shippingDate,
      String deliveryDate,
      String recipientName,
      List<Mark> marks,
      String address,
      boolean current) {

    private static Row of(OrderSummary order, Shown shown, Optional<String> opened) {
      return new Row(
          order.orderNumber(),
          DateTexts.time(order.orderedAt()),
          order.bouquetName(),
          DateTexts.dateWithDay(order.shippingDate()),
          DateTexts.dateWithDay(order.deliveryDate()),
          order.recipientName(),
          marksOf(order),
          shown.address(Optional.of(order.orderNumber())),
          opened.equals(Optional.of(order.orderNumber())));
    }

    @Override
    public String toString() {
      return "Row[" + orderNumber + "]";
    }
  }

  /**
   * 一覧の下に示す、受注 1 件の内容（W37）。個人情報を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
   *
   * @param message お届けメッセージ。空なら「なし」（BR31.2）
   * @param email ご注文者のメールアドレス。空なら「なし」（BR31.2）
   * @param price 「5,500 円」
   * @param materials 「バラ（赤） 5 本」。今の名前と注文時の本数（BR31.3）
   * @param cancellation 取り消せるか（BR45.1）
   * @param cancelledAt 取り消した日時の文（12/20 15:30）。取り消していなければ空
   */
  record Detail(
      String orderNumber,
      String bouquetName,
      String orderedAt,
      String deliveryDate,
      String shippingDate,
      List<Mark> marks,
      String recipientName,
      String recipientAddress,
      String recipientPhone,
      String message,
      String customerName,
      String customerPhone,
      String email,
      String price,
      List<String> materials,
      OrderCancellation cancellation,
      String cancelledAt) {

    private static final String NONE = "なし";

    /** 「この受注を取り消す」を置くか。 */
    public boolean cancellable() {
      return cancellation == OrderCancellation.POSSIBLE;
    }

    /** ボタンの代わりに示す文。取り消せるときは空（BR45.1）。 */
    public String cancelState() {
      return switch (cancellation) {
        case POSSIBLE -> "";
        case TOO_LATE -> "出荷日の前日を過ぎたため、取り消せません";
        case ALREADY_CANCELLED -> "この受注は取り消しました";
      };
    }

    private static Detail of(OrderDetail detail) {
      OrderSummary summary = detail.summary();
      return new Detail(
          summary.orderNumber(),
          summary.bouquetName(),
          DateTexts.time(summary.orderedAt()),
          DateTexts.dateWithDay(summary.deliveryDate()),
          DateTexts.dateWithDay(summary.shippingDate()),
          marksOf(summary),
          detail.recipient().name(),
          detail.recipient().address(),
          detail.recipient().phone(),
          orNone(detail.message()),
          detail.customer().name(),
          detail.customer().phone(),
          orNone(detail.customer().email()),
          String.format(Locale.ROOT, "%,d 円", detail.price()),
          detail.requiredMaterials().stream()
              .map(material -> material.materialName() + " " + material.quantity() + " 本")
              .toList(),
          detail.cancellation(),
          detail.cancelledAt().map(DateTexts::time).orElse(""));
    }

    private static String orNone(String value) {
      return value.isEmpty() ? NONE : value;
    }

    @Override
    public String toString() {
      return "Detail[" + orderNumber + "]";
    }
  }
}
