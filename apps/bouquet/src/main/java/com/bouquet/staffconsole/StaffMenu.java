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
  static final String ITEMS = "/staff/items";
  static final String NEW_BOUQUET = "/staff/bouquets/new";
  static final String NEW_ITEM = "/staff/items/new";

  /** スタッフのログインの後に開ける画面です（BR10.6）。役割が足りなければ、開いた先で S-13 になります。 */
  static final ReturnAddresses RETURNS =
      ReturnAddresses.of(
          "/staff/login",
          new ReturnAddresses.Row("GET " + ORDERS, ORDERS),
          new ReturnAddresses.Row("GET " + ITEMS, ITEMS),
          new ReturnAddresses.Row("GET " + NEW_ITEM, NEW_ITEM),
          new ReturnAddresses.Row("POST " + ITEMS, NEW_ITEM),
          new ReturnAddresses.Row("GET " + NEW_BOUQUET, NEW_BOUQUET),
          new ReturnAddresses.Row("POST /staff/bouquets", NEW_BOUQUET),
          new ReturnAddresses.Row("POST /staff/bouquets/rows", NEW_BOUQUET));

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
    return new MenuItem("花束", "S-05b", NEW_BOUQUET, Set.of(Role.FLORIST), 50);
  }

  @Bean
  AllowedAddresses staffAddresses() {
    return AllowedAddresses.of(
        "GET /staff/login",
        "POST /staff/login",
        "POST /staff/logout",
        "GET /staff/orders",
        "GET /staff/items",
        "POST /staff/items",
        "GET /staff/items/new",
        "GET /staff/bouquets/new",
        "POST /staff/bouquets",
        "POST /staff/bouquets/rows");
  }
}
