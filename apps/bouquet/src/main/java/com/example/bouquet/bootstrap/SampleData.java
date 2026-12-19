package com.example.bouquet.bootstrap;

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
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** 作り直したときに入れる、架空の花材、花束、在庫、受注（W9）。画面からの保存と同じ検査を通す。 */
final class SampleData {

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;

  SampleData(ProductCatalog catalog, Inventory inventory, Ordering ordering) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
  }

  /** 架空のデータを入れる。入荷日は、動かした日を基準にする。 */
  void insert(OffsetDateTime now) {
    String gypsophila = addMaterial("カスミソウ", "7");
    String rose = addMaterial("バラ（赤）", "5");
    String tulip = addMaterial("チューリップ", "5");
    String gerbera = addMaterial("ガーベラ", "6");
    String lily = addMaterial("ユリ（白）", "10");

    String roses =
        addBouquet("春のバラの花束", "5500", true, new Line(rose, "5"), new Line(gypsophila, "3"));
    String tulips = addBouquet("チューリップの花束", "3800", true, new Line(tulip, "5"));
    addBouquet("赤いバラの花束", "8800", false, new Line(rose, "10"), new Line(gypsophila, "2"));
    addBouquet("ガーベラの花束", "3200", false, new Line(gerbera, "5"));

    addStock(gypsophila, now, lot(now, 2, "12"), lot(now, 0, "20"));
    addStock(rose, now, lot(now, 1, "40"), lot(now, 0, "20"));
    addStock(tulip, now, lot(now, 1, "30"));
    addStock(gerbera, now, lot(now, 3, "15"));
    addStock(lily, now, lot(now, 4, "10"));

    // 出荷日は、順に今日、明日、あさって、4 日後になる
    LocalDate today = now.toLocalDate();
    addOrder(now.minusDays(2), roses, today.plusDays(1), "例 一郎");
    addOrder(now.minusDays(1), tulips, today.plusDays(2), "例 良子");
    addOrder(now, roses, today.plusDays(3), "例 次郎");
    addOrder(now, tulips, today.plusDays(5), "例 五郎");
  }

  private String addMaterial(String name, String shelfLifeDays) {
    return saved(catalog.registerMaterial(name, shelfLifeDays)).materialId();
  }

  private String addBouquet(String name, String price, boolean listed, Line... recipe) {
    return saved(catalog.registerBouquet(new BouquetInput(name, price, List.of(recipe), listed)))
        .bouquetId();
  }

  /** 得意先の画面と同じように、確かめてから確定する。 */
  private void addOrder(
      OffsetDateTime orderedAt, String bouquetId, LocalDate deliveryDate, String recipientName) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            deliveryDate.toString(),
            new RecipientInput(recipientName, "架空県見本市見本町 1-2-3", "000-0000-0000"),
            "",
            new CustomerInput("見本 太郎", "000-0000-0000", "mihon@example.com"));
    if (ordering.checkOrder(input, orderedAt) instanceof OrderCheckResult.Ok checked
        && ordering.placeOrder(
                input, checked.quote(), UUID.randomUUID().toString(), OrderChannel.WEB, orderedAt)
            instanceof PlacementResult.Placed) {
      return;
    }
    throw new IllegalStateException("架空の受注が、注文の決まりに合いません");
  }

  private void addStock(String materialId, OffsetDateTime now, LotInput... lots) {
    StockSaveResult result = inventory.replaceStock(materialId, List.of(lots), 0, now);
    if (!(result instanceof StockSaveResult.Saved)) {
      throw new IllegalStateException("架空の在庫が、在庫の決まりに合いません");
    }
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
