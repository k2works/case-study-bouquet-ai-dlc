package com.bouquet.staffconsole;

import com.bouquet.shared.Role;
import com.bouquet.web.AllowedAddresses;
import com.bouquet.web.ReturnAddresses;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** メニューの行と、スタッフ向けの画面で使ってよいアドレス、ログインの後の戻り先です（BR6.1、BR10.6）。 */
@Configuration(proxyBeanMethods = false)
class StaffMenu {

  static final String ORDERS = "/staff/orders";
  static final String PHONE_ORDER = ORDERS + "/phone";
  static final String ITEMS = "/staff/items";
  static final String NEW_ITEM = "/staff/items/new";
  static final String BOUQUETS = "/staff/bouquets";
  static final String NEW_BOUQUET = "/staff/bouquets/new";

  static final String INVENTORY = "/staff/inventory";
  static final String PROJECTION = "/staff/projection";

  private static final String ORDER_DETAIL = ORDERS + "/{orderNumber}";
  private static final String STOCK = INVENTORY + "/{itemId}";
  private static final String EDIT_ITEM = "/staff/items/{itemId}/edit";
  private static final String EDIT_BOUQUET = "/staff/bouquets/{bouquetId}/edit";

  /** スタッフのログインの後に開ける画面です（BR10.6）。役割が足りなければ、開いた先で S-13 になります。 */
  static final ReturnAddresses RETURNS =
      ReturnAddresses.of(
          "/staff/login",
          new ReturnAddresses.Row("GET " + ORDERS, ORDERS),
          new ReturnAddresses.Row("GET " + ORDER_DETAIL, ORDER_DETAIL),
          new ReturnAddresses.Row("GET " + ORDER_DETAIL + "/cancel", ORDER_DETAIL),
          new ReturnAddresses.Row("POST " + ORDER_DETAIL + "/cancel", ORDER_DETAIL),
          new ReturnAddresses.Row("GET " + PHONE_ORDER, PHONE_ORDER),
          new ReturnAddresses.Row("POST " + PHONE_ORDER, PHONE_ORDER),
          new ReturnAddresses.Row("GET " + ITEMS, ITEMS),
          new ReturnAddresses.Row("GET " + NEW_ITEM, NEW_ITEM),
          new ReturnAddresses.Row("POST " + ITEMS, NEW_ITEM),
          new ReturnAddresses.Row("GET " + EDIT_ITEM, EDIT_ITEM),
          new ReturnAddresses.Row("POST /staff/items/{itemId}", EDIT_ITEM),
          new ReturnAddresses.Row("GET " + BOUQUETS, BOUQUETS),
          new ReturnAddresses.Row("GET " + NEW_BOUQUET, NEW_BOUQUET),
          new ReturnAddresses.Row("POST " + BOUQUETS, NEW_BOUQUET),
          new ReturnAddresses.Row("POST /staff/bouquets/rows", NEW_BOUQUET),
          new ReturnAddresses.Row("GET " + EDIT_BOUQUET, EDIT_BOUQUET),
          new ReturnAddresses.Row("POST /staff/bouquets/{bouquetId}", EDIT_BOUQUET),
          new ReturnAddresses.Row("POST /staff/bouquets/{bouquetId}/rows", EDIT_BOUQUET),
          new ReturnAddresses.Row("POST /staff/bouquets/{bouquetId}/sale-status", BOUQUETS),
          new ReturnAddresses.Row("GET " + INVENTORY, INVENTORY),
          new ReturnAddresses.Row("GET " + STOCK, STOCK),
          new ReturnAddresses.Row("POST " + STOCK, STOCK),
          new ReturnAddresses.Row("GET " + STOCK + "/usable-until", STOCK),
          new ReturnAddresses.Row("POST " + STOCK + "/latest", STOCK),
          new ReturnAddresses.Row("POST " + STOCK + "/rows", STOCK),
          new ReturnAddresses.Row("GET " + PROJECTION, PROJECTION));

  @Bean
  MenuItem ordersMenu() {
    return new MenuItem("受注", "S-03", ORDERS, Set.of(Role.ORDER_CLERK), 10);
  }

  @Bean
  MenuItem itemsMenu() {
    return new MenuItem("単品", "S-04", ITEMS, Set.of(Role.PURCHASER), 40);
  }

  @Bean
  MenuItem bouquetsMenu() {
    return new MenuItem("花束", "S-05", BOUQUETS, Set.of(Role.FLORIST), 50);
  }

  /** 並びは、使える最初の画面（BR6.2）を変えないように、いちばん後ろです。 */
  @Bean
  MenuItem inventoryMenu() {
    return new MenuItem("在庫と入荷予定", "S-06", INVENTORY, Set.of(Role.PURCHASER), 55);
  }

  /** 仕入スタッフと受注スタッフの両方が使える画面です。並びは、使える最初の画面を変えないように、いちばん後ろです。 */
  @Bean
  MenuItem projectionMenu() {
    return new MenuItem("在庫推移", "S-07", PROJECTION, Set.of(Role.PURCHASER, Role.ORDER_CLERK), 56);
  }

  @Bean
  AllowedAddresses staffAddresses() {
    return AllowedAddresses.of(
        "GET /staff/login",
        "POST /staff/login",
        "POST /staff/logout",
        "GET /staff/orders",
        "GET /staff/orders/phone",
        "POST /staff/orders/phone",
        "GET /staff/orders/{orderNumber}",
        "GET /staff/orders/{orderNumber}/cancel",
        "POST /staff/orders/{orderNumber}/cancel",
        "GET /staff/items",
        "POST /staff/items",
        "GET /staff/items/new",
        "GET /staff/items/{itemId}/edit",
        "POST /staff/items/{itemId}",
        "GET /staff/bouquets",
        "POST /staff/bouquets",
        "GET /staff/bouquets/new",
        "POST /staff/bouquets/rows",
        "GET /staff/bouquets/{bouquetId}/edit",
        "POST /staff/bouquets/{bouquetId}",
        "POST /staff/bouquets/{bouquetId}/rows",
        "POST /staff/bouquets/{bouquetId}/sale-status",
        "GET /staff/inventory",
        "GET /staff/inventory/{itemId}",
        "POST /staff/inventory/{itemId}",
        "GET /staff/inventory/{itemId}/usable-until",
        "POST /staff/inventory/{itemId}/latest",
        "POST /staff/inventory/{itemId}/rows",
        "GET /staff/projection");
  }
}
