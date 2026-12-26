package com.bouquet.staffconsole;

import com.bouquet.shared.Role;
import com.bouquet.web.AllowedAddresses;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** U1 のメニューの行と、スタッフ向けの画面で使ってよいアドレスです（BR6.1）。 */
@Configuration(proxyBeanMethods = false)
class StaffMenu {

  static final String ORDERS = "/staff/orders";
  static final String ITEMS = "/staff/items";
  static final String NEW_BOUQUET = "/staff/bouquets/new";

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
        "GET /staff/orders",
        "GET /staff/items",
        "POST /staff/items",
        "GET /staff/items/new",
        "GET /staff/bouquets/new",
        "POST /staff/bouquets",
        "POST /staff/bouquets/rows");
  }
}
