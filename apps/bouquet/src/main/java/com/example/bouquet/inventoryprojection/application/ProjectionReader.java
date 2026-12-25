package com.example.bouquet.inventoryprojection.application;

import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.domain.Period;
import com.example.bouquet.ordering.application.Demand;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 計算のもとを、同じ時点の内容で読む（RD18）。
 *
 * <p>同じ部品の中の呼び出しではひとまとまりが始まらないので、計算と別の部品にする。読み終えたら、保存先とのつなぎをすぐに返す（SC6）。
 */
@Component
class ProjectionReader {

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;

  ProjectionReader(ProductCatalog catalog, Inventory inventory, Ordering ordering) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
  }

  /** 途中でほかの人の保存が入っても、前と後の値を混ぜない（PD2）。 */
  @Transactional(isolation = Isolation.SERIALIZABLE, readOnly = true)
  public Sources read(Period period) {
    List<MaterialView> materials = catalog.listMaterials();
    List<StockView> stocks = inventory.listStocks();
    List<ArrivalPlanView> arrivalPlans = inventory.listArrivalPlans();
    List<Demand> demand =
        ordering.getDemand(firstDateToRead(period.today(), stocks), period.lastDate());
    return new Sources(materials, stocks, arrivalPlans, demand);
  }

  /** 今日と、在庫の入力日のうち一番早い日（W8）。 */
  private static LocalDate firstDateToRead(LocalDate today, List<StockView> stocks) {
    return Stream.concat(
            Stream.of(today), stocks.stream().map(stock -> stock.countedAt().toLocalDate()))
        .min(LocalDate::compareTo)
        .orElseThrow();
  }

  /**
   * 読んだ内容。
   *
   * @param materials 花材。登録した順
   * @param stocks 入力してある在庫
   * @param arrivalPlans まだ「入荷した」を押していない入荷予定
   * @param demand 日ごとの出庫予定
   */
  record Sources(
      List<MaterialView> materials,
      List<StockView> stocks,
      List<ArrivalPlanView> arrivalPlans,
      List<Demand> demand) {}
}
