package com.example.bouquet.staffui;

import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.LotFigure;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.UnconfirmedArrival;
import com.example.bouquet.inventoryprojection.application.ProjectionResult;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.util.UriComponentsBuilder;

/** S3 在庫推移（W16、W18、W19）。返ってきた本数を文にするだけで、足し引きはしない（RD17）。 */
@Controller
class ProjectionController {

  private final InventoryProjection projection;

  ProjectionController(InventoryProjection projection) {
    this.projection = projection;
  }

  /** 見出しの日付と計算で、同じ「今日」を使う。入り口が読んだ日時を受け取る（BR9.3）。アドレスの値は、文字のまま受け取り、決めた値と同じときだけ使う（SD13）。 */
  @GetMapping(StaffAddresses.PROJECTION)
  ModelAndView getProjection(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam MultiValueMap<String, String> query) {
    Choice choice = Choice.of(query);
    LocalDate today = now.toLocalDate();
    ProjectionResult result = projection.getProjection(choice.days(), choice.onlyProblems(), now);
    List<Row> rows = result.materials().stream().map(Row::of).toList();
    Optional<Detail> detail =
        choice
            .materialId()
            .flatMap(id ->
                result.materials().stream()
                    .filter(material -> material.materialId().equals(id))
                    .findFirst())
            .map(material -> Detail.of(material, today));
    return new ModelAndView("staffui/projection")
        .addObject("choice", choice)
        .addObject("anyMaterial", result.anyMaterial())
        .addObject(
            "dates",
            today.datesUntil(today.plusDays(choice.days())).map(DateTexts::dateWithDay).toList())
        .addObject("rows", rows)
        .addObject("unentered", choice.onlyProblems() ? result.unenteredWithDemand() : 0)
        .addObject("detail", detail.orElse(null))
        .addObject("openId", detail.map(Detail::materialId).orElse(""))
        .addObject("address", address(choice, detail.map(Detail::materialId)));
  }

  /** 示している選び方のアドレス。決めた値と、一覧にある花材の番号だけを入れ、初めの値は入れない（BR17.3、SD14）。 */
  private static String address(Choice choice, Optional<String> openId) {
    return UriComponentsBuilder.fromPath(StaffAddresses.PROJECTION)
        .queryParamIfPresent("days", Optional.of(Choice.MONTH).filter(month -> choice.month()))
        .queryParamIfPresent(
            "only", Optional.of(Choice.PROBLEMS).filter(problems -> choice.onlyProblems()))
        .queryParamIfPresent("material", openId)
        .encode()
        .toUriString();
  }

  /**
   * アドレスで選んだ期間、絞り込み、花材（BR16.4、BR16.2、BR17.2）。
   *
   * @param days 7 か 30
   * @param onlyProblems 不足か廃棄のある花材だけにするか
   * @param materialId 内訳を見る花材の番号。一覧にあるかは、計算のあとで探す
   */
  record Choice(int days, boolean onlyProblems, Optional<String> materialId) {

    private static final String MONTH = "30";
    private static final String PROBLEMS = "problems";

    static Choice of(MultiValueMap<String, String> query) {
      return new Choice(
          single(query, "days").filter(MONTH::equals).isPresent() ? 30 : 7,
          single(query, "only").filter(PROBLEMS::equals).isPresent(),
          single(query, "material").filter(id -> !id.isEmpty()));
    }

    /** 同じ名前の値が 1 つだけ届いたときの値。2 つ以上なら使わない（SD13）。 */
    private static Optional<String> single(MultiValueMap<String, String> query, String name) {
      List<String> values = query.getOrDefault(name, List.of());
      return values.size() == 1 ? Optional.of(values.getFirst()) : Optional.empty();
    }

    /** 30 日間を選んでいるか。 */
    public boolean month() {
      return days == 30;
    }
  }

  /**
   * 表の 1 行。
   *
   * @param unconfirmed 花材名の下に示す「入荷の確認待ち 15 本（12/18）」。早い日から 1 件ずつ（BR15.2）
   * @param expired 花材名の下に示す「期限切れ 8 本」。期限切れがなければ空（BR15.1）
   * @param figures 日ごとの見込み。在庫が未入力なら空
   * @param demand 在庫が未入力のときに示す、日ごとの出庫予定
   * @param countedAt 最後の入力。在庫が未入力なら「なし」
   * @param stale 最後の入力の下に「入力が古い」を示すか（BR15.3）
   */
  record Row(
      String materialId,
      String name,
      List<String> unconfirmed,
      Optional<String> expired,
      boolean stockEntered,
      List<Figure> figures,
      String demand,
      String countedAt,
      boolean stale) {

    private static Row of(MaterialProjection material) {
      return new Row(
          material.materialId(),
          material.name(),
          material.unconfirmedArrivals().stream().map(Row::unconfirmedText).toList(),
          expiredText(material.expired()),
          material.stockEntered(),
          material.stockEntered() ? material.days().stream().map(Figure::of).toList() : List.of(),
          demandText(material.days()),
          material.countedAt().map(DateTexts::time).orElse("なし"),
          material.stale());
    }

    private static String unconfirmedText(UnconfirmedArrival arrival) {
      return "入荷の確認待ち %d 本（%s）".formatted(arrival.quantity(), DateTexts.date(arrival.expectedOn()));
    }

    private static String demandText(List<DayFigure> days) {
      String demand =
          days.stream()
              .filter(day -> day.demand() > 0)
              .map(day -> DateTexts.date(day.date()) + " に " + day.demand() + " 本")
              .collect(Collectors.joining("、"));
      return demand.isEmpty() ? "なし" : demand;
    }
  }

  /** 「期限切れ 8 本」。期限切れがなければ空（BR15.1）。 */
  private static Optional<String> expiredText(OptionalLong expired) {
    return expired.isPresent() && expired.getAsLong() > 0
        ? Optional.of("期限切れ " + expired.getAsLong() + " 本")
        : Optional.empty();
  }

  /**
   * 1 日の見込み。足りない日は、足りない本数を示す（BR17.1）。
   *
   * @param discard その日の廃棄予定。0 なら示さない
   */
  record Figure(boolean lacking, long quantity, long discard) {

    private static Figure of(DayFigure day) {
      long shortage = day.shortage().orElseThrow();
      long discard = day.discard().orElseThrow();
      return shortage > 0
          ? new Figure(true, shortage, discard)
          : new Figure(false, day.available().orElseThrow(), discard);
    }

    /** 見込みの欄の文字。「30」か「不足 4」。 */
    String text() {
      return lacking ? "不足 " + quantity : Long.toString(quantity);
    }
  }

  /**
   * 表の下に示す、1 つの花材の内訳（W19）。
   *
   * @param days 日ごとの廃棄予定、入荷予定、出庫予定、見込み
   * @param lots 入荷分ごとの行。在庫が未入力なら空
   * @param expired 「期限切れ 8 本」
   */
  record Detail(
      String materialId,
      String name,
      boolean stockEntered,
      List<DetailDay> days,
      List<DetailLot> lots,
      Optional<String> expired) {

    private static Detail of(MaterialProjection material, LocalDate today) {
      return new Detail(
          material.materialId(),
          material.name(),
          material.stockEntered(),
          material.days().stream().map(DetailDay::of).toList(),
          material.lots().stream().map(lot -> DetailLot.of(lot, today)).toList(),
          expiredText(material.expired()));
    }
  }

  /** 内訳の 1 日。在庫が未入力なら、出庫予定のほかは「計算できません」（BR15.6）。 */
  record DetailDay(String date, String discard, String arrival, String demand, String available) {

    private static final String UNKNOWN = "計算できません";

    private static DetailDay of(DayFigure day) {
      return new DetailDay(
          DateTexts.dateWithDay(day.date()),
          number(day.discard()),
          number(day.arrival()),
          Long.toString(day.demand()),
          day.available().isPresent() ? Figure.of(day).text() : UNKNOWN);
    }

    private static String number(OptionalLong value) {
      return value.isPresent() ? Long.toString(value.getAsLong()) : UNKNOWN;
    }
  }

  /**
   * 内訳の、入荷分ごとの 1 行。
   *
   * @param kind 「現在の在庫」か「入荷予定」
   * @param lastUsable 「12/22 まで」
   * @param discardToday 今日廃棄になる分か
   */
  record DetailLot(
      String arrivedOn, String kind, long quantity, String lastUsable, boolean discardToday) {

    private static DetailLot of(LotFigure lot, LocalDate today) {
      return new DetailLot(
          DateTexts.date(lot.arrivedOn()),
          lot.source() == LotFigure.Source.STOCK ? "現在の在庫" : "入荷予定",
          lot.quantity(),
          DateTexts.date(lot.lastUsableDate()) + " まで",
          lot.lastUsableDate().isBefore(today));
    }
  }
}
