package com.example.bouquet.bootstrap;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.OrderInput.CustomerInput;
import com.example.bouquet.ordering.application.OrderInput.RecipientInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetInput.Line;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.PhotoInput;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** 作り直したときに入れる、架空の花材、花束、在庫、入荷予定、受注（W9）。画面からの保存と同じ検査を通す。 */
final class SampleData {

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;

  SampleData(ProductCatalog catalog, Inventory inventory, Ordering ordering) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
  }

  /**
   * 架空のデータを入れる。入荷日は、動かした日を基準にする。
   *
   * <p>動かした日がいつでも、7 日間の在庫推移に次の目印が見える（RD22）。カスミソウの不足、バラとチューリップの廃棄、
   * チューリップの入荷の確認待ち、ガーベラの在庫が未入力と出庫予定、ユリの期限切れと「入力が古い」。
   */
  void insert(OffsetDateTime now) {
    String gypsophila = addMaterial("カスミソウ", "7");
    String rose = addMaterial("バラ（赤）", "5");
    String tulip = addMaterial("チューリップ", "5");
    String gerbera = addMaterial("ガーベラ", "6");
    String lily = addMaterial("ユリ（白）", "10");
    // どの花束にも、在庫にも、入荷予定にも使わないので、消せる（BR21.1）
    addMaterial("スイートピー", "4");

    // ガーベラは在庫が未入力のまま、この花束の受注で出庫予定ができる
    // 写真のある花束と、ない花束を入れる。写真はコードで色と図形から作る（SD22）
    String roses =
        addBouquet(
            new BouquetInput(
                "春のバラの花束",
                "5500",
                List.of(new Line(rose, "5"), new Line(gypsophila, "3"), new Line(gerbera, "2")),
                true,
                PhotoInput.replace(SamplePhotos.roses(), "赤いバラとカスミソウの花束", false),
                ""));
    String tulips =
        addBouquet(
            new BouquetInput(
                "チューリップの花束",
                "3800",
                List.of(new Line(tulip, "5")),
                true,
                PhotoInput.replace(SamplePhotos.tulips(), "黄色いチューリップの花束", false),
                ""));
    addBouquet("赤いバラの花束", "8800", false, new Line(rose, "10"), new Line(gypsophila, "2"));
    addBouquet("ガーベラの花束", "3200", false, new Line(gerbera, "5"));

    // カスミソウは、今日の出荷で足りなくなり、3 日後の入荷で埋まる
    addStock(gypsophila, now, lot(now, 1, "2"));
    addStock(rose, now, lot(now, 1, "40"), lot(now, 0, "20"));
    addStock(tulip, now, lot(now, 1, "30"));
    // ユリは 2 日前に数えたことにする。13 日前に入荷した分は、数えた日にもう使えず、期限切れになる
    addStock(lily, now.minusDays(2), lot(now, 13, "8"), lot(now, 3, "20"));

    addAwaitingArrival(tulip, now, arrival(now, -1, "15"));
    addArrivals(gypsophila, now, arrival(now, 3, "20"), arrival(now, 3, "5"));
    addArrivals(rose, now, arrival(now, 0, "10"), arrival(now, 2, "30"), arrival(now, 4, "20"));
    addArrivals(tulip, now, arrival(now, 1, "20"));

    // 出荷日は、順に今日、明日、あさって、4 日後になる
    LocalDate today = now.toLocalDate();
    addOrder(now.minusDays(2), roses, today.plusDays(1), "例 一郎");
    addOrder(now.minusDays(1), tulips, today.plusDays(2), "例 良子");
    addOrder(now, roses, today.plusDays(3), "例 次郎");
    addOrder(now, tulips, today.plusDays(5), "例 五郎");

    // 過去に出荷した受注。S2 の「過去」に、新しい順に 2 日分が並ぶ。1 件はメールアドレスもメッセージもない（RD46）
    addOrder(
        now.minusDays(10), roses, today.minusDays(4), "例 六郎", "お誕生日\nおめでとう", "mihon@example.com");
    addOrder(now.minusDays(9), tulips, today.minusDays(4), "例 七子", "いつもありがとう", "mihon@example.com");
    addOrder(now.minusDays(10), tulips, today.minusDays(5), "例 八郎", "", "");
  }

  private String addMaterial(String name, String shelfLifeDays) {
    return saved(catalog.registerMaterial(name, shelfLifeDays)).materialId();
  }

  private String addBouquet(String name, String price, boolean listed, Line... recipe) {
    return addBouquet(new BouquetInput(name, price, List.of(recipe), listed));
  }

  private String addBouquet(BouquetInput input) {
    return saved(catalog.registerBouquet(input)).bouquetId();
  }

  private void addOrder(
      OffsetDateTime orderedAt, String bouquetId, LocalDate deliveryDate, String recipientName) {
    addOrder(orderedAt, bouquetId, deliveryDate, recipientName, "", "mihon@example.com");
  }

  /** 得意先の画面と同じように、受け付けた日時で確かめてから確定する。 */
  private void addOrder(
      OffsetDateTime orderedAt,
      String bouquetId,
      LocalDate deliveryDate,
      String recipientName,
      String message,
      String email) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            deliveryDate.toString(),
            new RecipientInput(recipientName, "架空県見本市見本町 1-2-3", "000-0000-0000"),
            message,
            new CustomerInput("見本 太郎", "000-0000-0000", email));
    if (ordering.checkOrder(input, orderedAt) instanceof OrderCheckResult.Ok checked
        && ordering.placeOrder(
                input, checked.quote(), UUID.randomUUID().toString(), OrderChannel.WEB, orderedAt)
            instanceof PlacementResult.Placed) {
      return;
    }
    throw new IllegalStateException("架空の受注が、注文の決まりに合いません");
  }

  private void addStock(String materialId, OffsetDateTime countedAt, LotInput... lots) {
    StockSaveResult result = inventory.replaceStock(materialId, List.of(lots), 0, countedAt);
    if (!(result instanceof StockSaveResult.Saved)) {
      throw new IllegalStateException("架空の在庫が、在庫の決まりに合いません");
    }
  }

  /** 日を過ぎた予定は新しく足せないので、過ぎる前に保存したことにする。 */
  private void addAwaitingArrival(String materialId, OffsetDateTime now, ArrivalInput arrival) {
    addArrivals(materialId, now.minusDays(2), arrival);
  }

  /** 今の予定を残して足す。 */
  private void addArrivals(String materialId, OffsetDateTime now, ArrivalInput... added) {
    ArrivalPlanView plan = inventory.getArrivalPlan(materialId);
    Stream<ArrivalInput> kept =
        plan.arrivals().stream()
            .map(row ->
                new ArrivalInput(
                    row.arrivalId(), row.expectedOn().toString(), String.valueOf(row.quantity())));
    List<ArrivalInput> rows = Stream.concat(kept, Stream.of(added)).toList();
    ArrivalPlanSaveResult result =
        inventory.replaceArrivalPlan(materialId, rows, plan.version(), now);
    if (!(result instanceof ArrivalPlanSaveResult.Saved)) {
      throw new IllegalStateException("架空の入荷予定が、入荷予定の決まりに合いません");
    }
  }

  private static ArrivalInput arrival(OffsetDateTime now, int daysLater, String quantity) {
    return new ArrivalInput("", now.toLocalDate().plusDays(daysLater).toString(), quantity);
  }

  private static LotInput lot(OffsetDateTime now, int daysAgo, String quantity) {
    return new LotInput(now.toLocalDate().minusDays(daysAgo).toString(), quantity);
  }

  private static <T> T saved(CatalogSaveResult<T> result) {
    if (result instanceof CatalogSaveResult.Saved<T> saved) {
      return saved.item();
    }
    throw new IllegalStateException("架空の花材か花束が、登録の決まりに合いません");
  }
}
