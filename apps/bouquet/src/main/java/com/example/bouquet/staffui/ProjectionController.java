package com.example.bouquet.staffui;

import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.servlet.ModelAndView;

/** S3 在庫推移（W8）。 */
@Controller
class ProjectionController {

  private static final int DAYS = 7;

  private final InventoryProjection projection;

  ProjectionController(InventoryProjection projection) {
    this.projection = projection;
  }

  /** 見出しの日付と計算で、同じ「今日」を使う。入り口が読んだ日時を受け取る（BR9.3）。 */
  @GetMapping(StaffAddresses.PROJECTION)
  ModelAndView getProjection(@RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    LocalDate today = now.toLocalDate();
    return new ModelAndView("staffui/projection")
        .addObject(
            "dates", today.datesUntil(today.plusDays(DAYS)).map(DateTexts::dateWithDay).toList())
        .addObject("rows", projection.getProjection(DAYS, now).stream().map(Row::of).toList());
  }

  /**
   * 表の 1 行。
   *
   * @param figures 日ごとの見込み。在庫が未入力なら空
   * @param demand 在庫が未入力のときに示す、日ごとの出庫予定
   * @param countedAt 最後の入力。在庫が未入力なら「なし」
   */
  record Row(
      String materialId,
      String name,
      boolean stockEntered,
      List<Figure> figures,
      String demand,
      String countedAt) {

    private static Row of(MaterialProjection material) {
      return new Row(
          material.materialId(),
          material.name(),
          material.stockEntered(),
          material.stockEntered() ? material.days().stream().map(Figure::of).toList() : List.of(),
          demandText(material.days()),
          material.countedAt().map(DateTexts::time).orElse("なし"));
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

  /** 1 日の見込み。足りない日は、足りない本数を示す。 */
  record Figure(boolean lacking, long quantity) {

    private static Figure of(DayFigure day) {
      long shortage = day.shortage().orElseThrow();
      return shortage > 0
          ? new Figure(true, shortage)
          : new Figure(false, day.available().orElseThrow());
    }
  }
}
