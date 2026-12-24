package com.bouquet.projection.internal;

import com.bouquet.catalog.parts.OrderingTerms;
import com.bouquet.projection.screen.ProjectionView;
import java.time.LocalDate;
import java.util.List;

/** 計算の結果と、発注の条件から、画面に出す形を作ります（BR28.7、BR28.9、BR28.10）。 */
final class ProjectionViews {

  private ProjectionViews() {}

  /** 一度も数えていない単品の内容です。表はなく、発注の条件だけを持ちます（BR28.6）。 */
  static ProjectionView notCounted(long itemId, OrderingTerms terms) {
    return new ProjectionView(
        itemId,
        terms.itemName(),
        terms.purchaseUnit(),
        terms.leadTimeDays(),
        terms.arrivesOn(),
        null,
        false,
        0,
        List.of(),
        List.of(),
        List.of());
  }

  static ProjectionView of(
      long itemId,
      OrderingTerms terms,
      LocalDate today,
      LocalDate countedOn,
      Projection projection) {
    List<ProjectionView.Day> days = projection.days().stream().map(ProjectionViews::dayOf).toList();
    return new ProjectionView(
        itemId,
        terms.itemName(),
        terms.purchaseUnit(),
        terms.leadTimeDays(),
        terms.arrivesOn(),
        countedOn,
        !countedOn.equals(today),
        projection.openingBalance(),
        days,
        days.stream().filter(day -> day.shortage() > 0).map(ProjectionView.Day::date).toList(),
        days.stream().filter(day -> day.waste() > 0).map(ProjectionView.Day::date).toList());
  }

  private static ProjectionView.Day dayOf(ProjectionDay day) {
    return new ProjectionView.Day(
        day.date(), day.inbound(), day.outbound(), day.waste(), day.balance(), day.shortage());
  }
}
