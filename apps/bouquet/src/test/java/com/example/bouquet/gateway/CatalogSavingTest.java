package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.ListedBouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.PhotoCheckAnswer;
import com.example.bouquet.productcatalog.application.PhotoContent;
import com.example.bouquet.productcatalog.application.PhotoInput;
import com.example.bouquet.productcatalog.application.PhotoSeats;
import com.example.bouquet.shared.FieldError;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 本物の保存先で、花材と花束の保存（RD23、RD24、RD26、RD27、SC7）を確かめる。 */
@Tag("u3")
@DisplayName("花材と花束の保存")
class CatalogSavingTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-23T23:59:30+09:00");
  private static final OffsetDateTime LATER = OffsetDateTime.parse("2026-12-24T00:00:10+09:00");

  @Autowired Inventory inventory;
  @Autowired PhotoSeats photoSeats;
  @Autowired PlatformTransactionManager transactions;

  @Test
  @DisplayName("花材を直すと、版の番号が 1 増え、最後に変えた日時が残る。在庫のデータは変わらない（BR18.5、BR18.6、RD31）")
  void updatesMaterial() {
    String materialId = registerMaterial(unique("直す花材"));
    StockSaveResult stock =
        inventory.replaceStock(materialId, List.of(new LotInput("2026-12-22", "8")), 0, NOW);
    assertThat(stock).isInstanceOf(StockSaveResult.Saved.class);

    MaterialView updated =
        saved(catalog.updateMaterial(materialId, " 直した花材 " + materialId, "4", "1", LATER));

    assertThat(updated.name()).isEqualTo("直した花材 " + materialId);
    assertThat(updated.shelfLifeDays()).isEqualTo(4);
    assertThat(updated.version()).isEqualTo(2);
    assertThat(updated.changedAt()).contains(LATER);
    assertThat(catalog.listMaterials()).contains(updated);
    assertThat(inventory.getStock(materialId))
        .hasValueSatisfying(view -> {
          assertThat(view.version()).isEqualTo(1);
          assertThat(view.lots()).extracting(StockView.Lot::quantity).containsExactly(8);
        });
  }

  @Test
  @DisplayName("花材を直すときは、notFound、invalidInput、conflict の順に確かめ、何も変えない（BR18.6）")
  void checksMaterialUpdateInOrder() {
    String materialId = registerMaterial(unique("順に確かめる花材"));

    assertThat(catalog.updateMaterial("m-none", "", "0", "1", NOW))
        .isInstanceOf(CatalogSaveResult.NotFound.class);
    assertThat(errors(catalog.updateMaterial(materialId, "", "0", "9", NOW)))
        .containsExactly(
            FieldError.required("name"), FieldError.notPositiveInteger("shelfLifeDays"));
    assertThat(catalog.updateMaterial(materialId, "別の名前 " + materialId, "5", "9", NOW))
        .isInstanceOfSatisfying(
            CatalogSaveResult.Conflict.class,
            conflict -> assertThat(((MaterialView) conflict.current()).version()).isEqualTo(1));
    assertThat(catalog.updateMaterial(materialId, "別の名前 " + materialId, "5", "一", NOW))
        .isInstanceOf(CatalogSaveResult.Conflict.class);
    assertThat(material(materialId).version()).isEqualTo(1);
  }

  @Test
  @DisplayName("ほかの花材と同じ名前は、登録でも変更でも duplicateName にし、ほかの欄の誤りと一緒に返す（BR18.2、AC1.1.2）")
  void refusesDuplicateNames() {
    String name = unique("バラ（赤）");
    String materialId = registerMaterial(name);
    String other = registerMaterial(unique("ほかの花材"));

    assertThat(errors(catalog.registerMaterial(" " + name + " ", "0")))
        .containsExactly(
            FieldError.duplicateName("name"), FieldError.notPositiveInteger("shelfLifeDays"));
    assertThat(errors(catalog.updateMaterial(other, name, "5", "1", NOW)))
        .containsExactly(FieldError.duplicateName("name"));
    assertThat(saved(catalog.updateMaterial(materialId, name, "6", "1", NOW)).shelfLifeDays())
        .isEqualTo(6);
  }

  @Test
  @DisplayName("同じ名前の花材を同時に登録すると、保存されるのは 1 件だけで、もう 1 件は duplicateName になる（RD26）")
  void savesOneOfSimultaneousNames() throws Exception {
    for (int round = 0; round < 5; round++) {
      String name = unique("同時の花材");
      List<CatalogSaveResult<MaterialView>> results =
          simultaneously(() -> catalog.registerMaterial(name, "5"));

      assertThat(results).filteredOn(CatalogSaveResult.Saved.class::isInstance).hasSize(1);
      assertThat(results)
          .filteredOn(CatalogSaveResult.InvalidInput.class::isInstance)
          .singleElement()
          .satisfies(result ->
              assertThat(errors(result)).containsExactly(FieldError.duplicateName("name")));
    }
  }

  @Test
  @DisplayName("同じ版の番号から同時に直すと、1 件だけが通り、もう 1 件は conflict になる（RD26）")
  void savesOneOfSimultaneousUpdates() throws Exception {
    String materialId = registerMaterial(unique("同時に直す花材"));

    List<CatalogSaveResult<MaterialView>> results =
        simultaneously(() -> catalog.updateMaterial(materialId, unique("直した"), "5", "1", NOW));

    assertThat(results).filteredOn(CatalogSaveResult.Saved.class::isInstance).hasSize(1);
    assertThat(results).filteredOn(CatalogSaveResult.Conflict.class::isInstance).hasSize(1);
  }

  @Test
  @DisplayName("花束を直しても受注は変わらず、次の見積もりから新しい内容になる。「出さない」は商品一覧から外れる（BR19.4、BR19.6、AC1.3.1、AC1.3.2）")
  void updatesBouquetWithoutChangingOrders() {
    String bouquetId = registerBouquet(unique("春のバラの花束"), "5");
    String orderNumber = placeOrder(bouquetId, LocalDate.parse("2026-12-30"), NOW);
    BouquetView before = catalog.getBouquet(bouquetId).orElseThrow();
    String material = before.recipe().getFirst().materialId();

    BouquetView updated =
        saved(
            catalog.updateBouquet(
                bouquetId,
                new BouquetInput(
                    before.name(), "6000", List.of(new BouquetInput.Line(material, "7")), false),
                "1",
                LATER));

    assertThat(updated.price()).isEqualTo(6000);
    assertThat(updated.recipe()).containsExactly(new BouquetView.Line(material, 7));
    assertThat(updated.version()).isEqualTo(2);
    assertThat(updated.changedAt()).contains(LATER);
    assertThat(ordered(orderNumber)).isEqualTo("5500 5");
    assertThat(catalog.listListedBouquets())
        .extracting(ListedBouquetView::bouquetId)
        .doesNotContain(bouquetId);
    assertThat(catalog.listBouquets()).contains(updated);
  }

  @Test
  @DisplayName("写真を付けて登録し、そのまま、取り替える、除くで直せる。一覧には説明だけが入る（BR20.3、BR20.4、AC1.2.4）")
  void keepsReplacesAndRemovesPhotos() {
    String material = registerMaterial(unique("写真の花束の花材"));
    byte[] jpeg = TestPhotos.jpeg(64, 48);
    BouquetView registered =
        saved(
            catalog.registerBouquet(
                withPhoto(unique("写真の花束"), material, PhotoInput.replace(jpeg, " 赤い花束 ", false))));
    String bouquetId = registered.bouquetId();

    assertThat(registered.photo())
        .hasValueSatisfying(photo -> {
          assertThat(photo.format()).isEqualTo("jpeg");
          assertThat(photo.width()).isEqualTo(64);
          assertThat(photo.description()).isEqualTo("赤い花束");
        });
    assertThat(catalog.getPhoto(bouquetId))
        .hasValueSatisfying(photo -> {
          assertThat(photo.mediaType()).isEqualTo("image/jpeg");
          assertThat(photo.bytes()).isEqualTo(jpeg);
        });
    assertThat(catalog.listListedBouquets())
        .filteredOn(listed -> listed.bouquetId().equals(bouquetId))
        .singleElement()
        .satisfies(listed -> assertThat(listed.photoDescription()).contains("赤い花束"));

    BouquetView kept = update(bouquetId, material, PhotoInput.keep(), "1");
    assertThat(kept.photo()).isEqualTo(registered.photo());
    byte[] png = TestPhotos.png(40, 30);
    update(bouquetId, material, PhotoInput.replace(png, "青い花束", false), "2");
    assertThat(catalog.getPhoto(bouquetId).map(PhotoContent::bytes)).contains(png);
    BouquetView removed = update(bouquetId, material, PhotoInput.remove(), "3");
    assertThat(removed.photo()).isEmpty();
    assertThat(catalog.getPhoto(bouquetId)).isEmpty();
    assertThat(removed.version()).isEqualTo(4);
  }

  @Test
  @DisplayName("使えない写真や、預かりのない取り替えは、ほかの欄の誤りと一緒に返し、何も保存しない（BR20.2、BR20.5）")
  void refusesUnusablePhotos() {
    String material = registerMaterial(unique("使えない写真の花材"));
    String name = unique("使えない写真の花束");
    byte[] pdf = "%PDF-1.4 架空".getBytes(StandardCharsets.UTF_8);

    assertThat(
            errors(
                catalog.registerBouquet(
                    new BouquetInput(
                        name,
                        "0",
                        List.of(new BouquetInput.Line(material, "1")),
                        true,
                        PhotoInput.replace(pdf, "説明", false),
                        ""))))
        .containsExactly(FieldError.notPositiveInteger("price"), FieldError.photoFormat());
    assertThat(
            errors(
                catalog.registerBouquet(
                    withPhoto(name, material, PhotoInput.replace(null, "説明", false)))))
        .containsExactly(FieldError.required(FieldError.PHOTO));
    assertThat(
            errors(
                catalog.registerBouquet(
                    withPhoto(name, material, PhotoInput.replace(TestPhotos.png(8, 8), "", true)))))
        .containsExactly(FieldError.photoUnreadable(), FieldError.required("photo.description"));
    assertThat(catalog.listBouquets()).extracting(BouquetView::name).doesNotContain(name);
  }

  @Test
  @DisplayName("同じ送り直しの印の花束が 2 件できない。1 回目のあとの押し直しは、写真なしでも同じ花束を返す（RD27）")
  void returnsSameBouquetForResentKey() {
    String material = registerMaterial(unique("押し直しの花材"));
    String key = UUID.randomUUID().toString();
    String name = unique("押し直しの花束");
    BouquetView first =
        saved(
            catalog.registerBouquet(
                keyed(
                    name,
                    material,
                    PhotoInput.replace(TestPhotos.jpeg(32, 32), "説明", false),
                    key)));

    BouquetView again =
        saved(
            catalog.registerBouquet(
                keyed(name, material, PhotoInput.replace(null, "", false), key)));

    assertThat(again).isEqualTo(first);
    assertThat(catalog.listBouquets()).extracting(BouquetView::name).containsOnlyOnce(name);
  }

  @Test
  @DisplayName("1 回目が処理中の押し直しでも、花束は 1 件だけで、2 つとも同じ花束を返す（RD27）")
  void returnsSameBouquetForSimultaneousKey() throws Exception {
    for (int round = 0; round < 3; round++) {
      String material = registerMaterial(unique("同時の押し直しの花材"));
      String key = UUID.randomUUID().toString();
      String name = unique("同時の押し直しの花束");
      byte[] photo = TestPhotos.png(120, 90);

      List<CatalogSaveResult<BouquetView>> results =
          simultaneously(() ->
              catalog.registerBouquet(
                  keyed(name, material, PhotoInput.replace(photo, "説明", false), key)));

      assertThat(results)
          .allSatisfy(result -> assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class));
      assertThat(results.stream().map(result -> saved(result).bouquetId()).distinct()).hasSize(1);
      assertThat(catalog.listBouquets()).extracting(BouquetView::name).containsOnlyOnce(name);
    }
  }

  @Test
  @DisplayName("写真を取り替える変更の押し直しは、写真の誤りより先に conflict を返す（RD27）")
  void returnsConflictForResentPhotoUpdate() {
    String material = registerMaterial(unique("取り替えの押し直しの花材"));
    String bouquetId =
        saved(catalog.registerBouquet(withPhoto(unique("取り替えの押し直し"), material, PhotoInput.keep())))
            .bouquetId();
    update(bouquetId, material, PhotoInput.replace(TestPhotos.jpeg(16, 16), "説明", false), "1");

    assertThat(
            catalog.updateBouquet(
                bouquetId,
                withPhoto("取り替えの押し直し", material, PhotoInput.replace(null, "", false)),
                "1",
                NOW))
        .isInstanceOf(CatalogSaveResult.Conflict.class);
  }

  @Test
  @DisplayName("行を押さえる操作は、ひとまとまりの外では誤りになり、消えた行は空で返す（RD24、NFR3.14）")
  void locksOnlyInsideTransaction() {
    String materialId = registerMaterial(unique("押さえる花材"));
    String bouquetId = registerBouquet(unique("押さえる花束"), "3");

    assertThatThrownBy(() -> catalog.lockMaterials(List.of(materialId)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> catalog.lockBouquet(bouquetId))
        .isInstanceOf(IllegalStateException.class);
    TransactionTemplate template = new TransactionTemplate(transactions);
    Set<String> locked =
        template.execute(_ -> catalog.lockMaterials(List.of("m-none", materialId)));
    Optional<BouquetView> missing = template.execute(_ -> catalog.lockBouquet("b-none"));
    Optional<BouquetView> found = template.execute(_ -> catalog.lockBouquet(bouquetId));

    assertThat(locked).containsExactly(materialId);
    assertThat(missing).isEmpty();
    assertThat(found.map(BouquetView::bouquetId)).contains(bouquetId);
  }

  @Test
  @DisplayName("花束の保存で、行を 2 秒待っても押さえられなければ、何も保存せずに busy を返す（RD23、RD27）")
  void returnsBusyWhenRowStaysLocked() throws Exception {
    String material = registerMaterial(unique("押さえられた花材"));
    String name = unique("待ちきれない花束");
    CountDownLatch locked = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService executor = Executors.newSingleThreadExecutor();
    try {
      Future<?> holder =
          executor.submit(() ->
              new TransactionTemplate(transactions)
                  .executeWithoutResult(_ -> {
                    catalog.lockMaterials(List.of(material));
                    locked.countDown();
                    await(release);
                  }));
      locked.await(5, TimeUnit.SECONDS);
      long started = System.nanoTime();

      CatalogSaveResult<BouquetView> result =
          catalog.registerBouquet(withPhoto(name, material, PhotoInput.keep()));

      Duration waited = Duration.ofNanos(System.nanoTime() - started);
      assertThat(result).isEqualTo(new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.ROW));
      assertThat(waited).isBetween(Duration.ofMillis(1500), Duration.ofMillis(2900));
      release.countDown();
      holder.get(5, TimeUnit.SECONDS);
    } finally {
      release.countDown();
      executor.shutdownNow();
    }
    assertThat(catalog.listBouquets()).extracting(BouquetView::name).doesNotContain(name);
  }

  @Test
  @DisplayName("読み解きの席が埋まっていれば、預けるときは 5 秒、保存のときは 1.5 秒で busy を返す。写真を取り替えない保存は待たない（SC7）")
  void returnsBusyWhenSeatsAreTaken() {
    String material = registerMaterial(unique("席の花材"));
    byte[] jpeg = TestPhotos.jpeg(32, 32);
    assertThat(photoSeats.tryTake(Duration.ZERO)).isTrue();
    assertThat(photoSeats.tryTake(Duration.ZERO)).isTrue();
    try {
      long started = System.nanoTime();
      assertThat(catalog.checkPhoto(jpeg, false)).isInstanceOf(PhotoCheckAnswer.Busy.class);
      assertThat(Duration.ofNanos(System.nanoTime() - started))
          .isBetween(Duration.ofMillis(4900), Duration.ofMillis(6500));

      started = System.nanoTime();
      assertThat(
              catalog.registerBouquet(
                  withPhoto(unique("席の花束"), material, PhotoInput.replace(jpeg, "説明", false))))
          .isEqualTo(new CatalogSaveResult.Busy<>(CatalogSaveResult.BusyReason.PHOTO));
      assertThat(Duration.ofNanos(System.nanoTime() - started))
          .isBetween(Duration.ofMillis(1400), Duration.ofMillis(2500));

      assertThat(catalog.registerBouquet(withPhoto(unique("席なしの花束"), material, PhotoInput.keep())))
          .isInstanceOf(CatalogSaveResult.Saved.class);
    } finally {
      photoSeats.give();
      photoSeats.give();
    }
    assertThat(catalog.checkPhoto(jpeg, false)).isEqualTo(new PhotoCheckAnswer.Ok("jpeg", 32, 32));
  }

  @Test
  @DisplayName("写真の行や構成の行を書く途中で失敗すると、花束は何も変わらない（RD27）")
  void leavesBouquetUnchangedOnFault() {
    String material = registerMaterial(unique("途中で失敗する写真の花材"));
    String name = unique("途中で失敗する写真の花束");
    BouquetInput thirteenWide =
        withPhoto(name, material, PhotoInput.replace(TestPhotos.png(13, 10), "説明", false));

    whileRejecting13(
        "bouquet_photo",
        "width",
        () ->
            assertThatThrownBy(() -> catalog.registerBouquet(thirteenWide))
                .isInstanceOf(DataIntegrityViolationException.class));
    assertThat(catalog.listBouquets()).extracting(BouquetView::name).doesNotContain(name);

    BouquetView registered =
        saved(catalog.registerBouquet(withPhoto(name, material, PhotoInput.keep())));
    whileRejecting13(
        "recipe_line",
        "quantity",
        () ->
            assertThatThrownBy(() ->
                    catalog.updateBouquet(
                        registered.bouquetId(),
                        new BouquetInput(
                            name,
                            "100",
                            List.of(new BouquetInput.Line(material, "13")),
                            true,
                            PhotoInput.replace(TestPhotos.png(20, 10), "説明", false),
                            ""),
                        "1",
                        NOW))
                .isInstanceOf(DataIntegrityViolationException.class));
    assertThat(catalog.getBouquet(registered.bouquetId())).contains(registered);
    assertThat(catalog.getPhoto(registered.bouquetId())).isEmpty();
  }

  private BouquetView update(String bouquetId, String material, PhotoInput photo, String version) {
    return saved(
        catalog.updateBouquet(bouquetId, withPhoto("写真の花束を直す", material, photo), version, NOW));
  }

  private static BouquetInput withPhoto(String name, String material, PhotoInput photo) {
    return keyed(name, material, photo, "");
  }

  private static BouquetInput keyed(String name, String material, PhotoInput photo, String key) {
    return new BouquetInput(
        name, "5500", List.of(new BouquetInput.Line(material, "3")), true, photo, key);
  }

  private MaterialView material(String materialId) {
    return catalog.listMaterials().stream()
        .filter(material -> material.materialId().equals(materialId))
        .findFirst()
        .orElseThrow();
  }

  /** 受注の価格と、花材の本数。 */
  private String ordered(String orderNumber) {
    return database
        .sql(
            """
            SELECT o.price || ' ' || r.quantity
              FROM orders o JOIN required_material r ON r.order_number = o.order_number
             WHERE o.order_number = :number
            """)
        .param("number", orderNumber)
        .query(String.class)
        .single();
  }

  private static <T> List<T> simultaneously(Callable<T> operation) throws Exception {
    CyclicBarrier start = new CyclicBarrier(2);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      List<Future<T>> futures = new ArrayList<>();
      for (int person = 0; person < 2; person++) {
        futures.add(
            executor.submit(() -> {
              start.await();
              return operation.call();
            }));
      }
      List<T> results = new ArrayList<>();
      for (Future<T> future : futures) {
        results.add(future.get(20, TimeUnit.SECONDS));
      }
      return results;
    } finally {
      executor.shutdownNow();
    }
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static String unique(String name) {
    return name + " " + UUID.randomUUID().toString().substring(0, 8);
  }

  @SuppressWarnings("unchecked")
  private static <T> T saved(CatalogSaveResult<T> result) {
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<T>) result).item();
  }

  private static List<FieldError> errors(CatalogSaveResult<?> result) {
    assertThat(result).isInstanceOf(CatalogSaveResult.InvalidInput.class);
    return ((CatalogSaveResult.InvalidInput<?>) result).errors();
  }
}
