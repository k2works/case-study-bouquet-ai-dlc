package com.bouquet.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.testing.DatabaseTest;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 単品と花束の保存と読み出し、一覧の並びと問い合わせの回数を確かめます（BR3.1、BR3.3、NFR1.4）。 */
@Tag("u1")
class CatalogStoreTest extends DatabaseTest {

  @Autowired private ItemRepository items;
  @Autowired private BouquetRepository bouquets;
  @Autowired private CatalogReader reader;

  @Test
  void 単品を保存し_登録した順に読み出せる() {
    Item rose = saveItem("赤バラ", 2);
    Item babysBreath = saveItem("カスミソウ", 3);

    assertThat(rose.itemId()).isLessThan(babysBreath.itemId());
    assertThat(items.findAllByOrderByItemId()).containsExactly(rose, babysBreath);
  }

  @Test
  void 花束を構成の順番のまま保存し_販売中のものを登録した順に読み出せる() {
    Item rose = saveItem("赤バラ", 2);
    Item babysBreath = saveItem("カスミソウ", 3);
    Bouquet anniversary =
        saveBouquet(
            "記念日のバラ",
            new BouquetComponent(babysBreath.itemId(), 3),
            new BouquetComponent(rose.itemId(), 10));
    Bouquet seasonal = saveBouquet("季節のブーケ", new BouquetComponent(babysBreath.itemId(), 5));

    assertThat(reader.onSaleBouquets())
        .containsExactly(
            new BouquetSnapshot(
                anniversary.bouquetId(),
                "記念日のバラ",
                5000,
                SaleStatus.ON_SALE,
                List.of(
                    new BouquetSnapshot.Component(babysBreath.itemId(), "カスミソウ", 3),
                    new BouquetSnapshot.Component(rose.itemId(), "赤バラ", 10))),
            new BouquetSnapshot(
                seasonal.bouquetId(),
                "季節のブーケ",
                5000,
                SaleStatus.ON_SALE,
                List.of(new BouquetSnapshot.Component(babysBreath.itemId(), "カスミソウ", 5))));
  }

  @Test
  void 販売停止の花束は_一覧に出ないが_ID_では読める() {
    Item rose = saveItem("赤バラ", 2);
    Bouquet stopped = saveBouquet("夏のひまわり", new BouquetComponent(rose.itemId(), 1));
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    assertThat(reader.onSaleBouquets()).isEmpty();
    assertThat(reader.findBouquet(stopped.bouquetId()))
        .hasValueSatisfying(found -> assertThat(found.saleStatus()).isEqualTo(SaleStatus.STOPPED));
    assertThat(reader.findBouquet(999)).isEmpty();
  }

  @Test
  void 花束に使う単品のうち_最も長いリードタイムを読める() {
    Item rose = saveItem("赤バラ", 2);
    Item babysBreath = saveItem("カスミソウ", 3);
    Bouquet bouquet =
        saveBouquet(
            "記念日のバラ",
            new BouquetComponent(babysBreath.itemId(), 3),
            new BouquetComponent(rose.itemId(), 10));

    assertThat(items.findAllByItemIdIn(Set.of(rose.itemId(), babysBreath.itemId(), 999L)))
        .containsExactlyInAnyOrder(rose, babysBreath);
    assertThat(reader.longestLeadTimeDays(bouquet.bouquetId())).isEqualTo(3);
  }

  @Test
  void 一覧の問い合わせは_1_件でも_20_件でも_1_回である() {
    Item rose = saveItem("赤バラ", 2);
    saveBouquet("花束 1", new BouquetComponent(rose.itemId(), 1));
    assertListsTakeOneQueryEach();

    IntStream.rangeClosed(2, 20)
        .forEach(i -> {
          Item item = saveItem("単品 " + i, 1);
          saveBouquet("花束 " + i, new BouquetComponent(item.itemId(), 1));
        });
    assertListsTakeOneQueryEach();
    assertThat(reader.onSaleBouquets()).hasSize(20);
  }

  private void assertListsTakeOneQueryEach() {
    assertThat(queryCounter.countDuring(reader::onSaleBouquets)).isEqualTo(1);
    assertThat(queryCounter.countDuring(items::findAllByOrderByItemId)).isEqualTo(1);
  }

  private Item saveItem(String name, int leadTimeDays) {
    return items.save(Item.unsaved(name, 5, 10, leadTimeDays, "A 生花"));
  }

  private Bouquet saveBouquet(String name, BouquetComponent... composition) {
    return bouquets.save(Bouquet.unsaved(name, 5000, SaleStatus.ON_SALE, List.of(composition)));
  }
}
