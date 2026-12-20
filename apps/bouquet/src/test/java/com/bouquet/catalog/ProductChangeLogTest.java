package com.bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 商品を変えたことのログを確かめます（NFR10.9、NFR10.10、NFR6.10）。 */
@Tag("u3")
@ExtendWith(OutputCaptureExtension.class)
class ProductChangeLogTest extends DatabaseTest {

  @Autowired private CatalogScreen catalog;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private SessionToken staff;

  @BeforeEach
  void すべての役割のスタッフがログインする() {
    staff = testAccounts.loggedInStaff(Role.values());
  }

  @Test
  void 五つの操作は_それぞれ_1_行だけ残り_名前と価格とスタッフの情報は出ない(CapturedOutput output) {
    assertOk(catalog.registerItem(staff, item("himitsu 赤バラ")));
    assertOk(catalog.changeItem(staff, "1", "1", item("himitsu 白バラ")));
    assertOk(catalog.registerBouquet(staff, bouquet("himitsu 春", "ON_SALE")));
    assertOk(catalog.changeBouquet(staff, "1", "1", bouquet("himitsu 夏", "STOPPED")));
    assertOk(catalog.changeSaleStatus(staff, "1", "ON_SALE"));

    assertThat(changeLines(output))
        .containsExactly(
            "kind=change operation=catalog.registerItem target=ITEM:1 staff=1",
            "kind=change operation=catalog.changeItem target=ITEM:1 staff=1",
            "kind=change operation=catalog.registerBouquet target=BOUQUET:1 staff=1"
                + " saleStatus=ON_SALE",
            "kind=change operation=catalog.changeBouquet target=BOUQUET:1 staff=1"
                + " saleStatus=STOPPED",
            "kind=change operation=catalog.changeSaleStatus target=BOUQUET:1 staff=1"
                + " saleStatus=ON_SALE");
    assertThat(output).doesNotContain("himitsu", "7654321", "例 花子", "@example.com");
  }

  @Test
  void 断りと故障と_変わらない切り替えでは_残らない(CapturedOutput output) {
    shop.bouquet("春の花束", 3000);

    assertThat(catalog.registerItem(staff, item(""))).isInstanceOf(Result.Refused.class);
    assertThat(catalog.changeItem(staff, "1", "2", item("赤バラ"))).isInstanceOf(Result.Refused.class);
    assertOk(catalog.changeSaleStatus(staff, "1", "ON_SALE"));
    try (var _ = new BrokenInsert(jdbc, "catalog.bouquet_component", "true")) {
      assertThat(catalog.changeBouquet(staff, "1", "1", bouquet("夏の花束", "STOPPED")))
          .isInstanceOf(Result.Failed.class);
    }

    assertThat(changeLines(output)).isEmpty();
    assertThat(output).containsOnlyOnce("kind=fault");
  }

  private static List<String> changeLines(CapturedOutput output) {
    return output
        .getAll()
        .lines()
        .filter(line -> line.contains("kind=change"))
        .map(line -> line.substring(line.indexOf("kind=change")))
        .toList();
  }

  private static void assertOk(Result<?> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
  }

  private static ItemRegistration item(String name) {
    return new ItemRegistration(name, "5", "10", "2", "A 生花");
  }

  private static BouquetRegistration bouquet(String name, String saleStatus) {
    return new BouquetRegistration(
        name, "7654321", saleStatus, List.of(new BouquetRegistration.Line("1", "3")));
  }
}
