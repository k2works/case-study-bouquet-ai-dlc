package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.staffweb.StaffWebRegistry.BasicInfoTab;
import bouquet.staffweb.StaffWebRegistry.MenuItem;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

/** 社内の画面の組み立て。要求は、入口、合言葉、ログインの関門、画面の順に通る。 */
@Configuration
@EnableWebSecurity
class StaffWebConfiguration {

  @Bean
  StaffIdentifier staffIdentifier(Accounts accounts) {
    return accounts::identifyStaff;
  }

  /** Spring Security からは合言葉だけを使う。ログインの状態は accounts が持つ。 */
  @Bean
  @Order(2)
  SecurityFilterChain staffSecurity(
      HttpSecurity http,
      StaffIdentifier identifier,
      Accounts accounts,
      StaffCookies cookies,
      ReturnPath returnPath)
      throws Exception {
    return http.csrf(csrf -> csrf.csrfTokenRepository(cookies.csrfTokens()))
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        // 守りのヘッダーは、失敗の画面にも同じものを付けるため、入口で付ける。
        .headers(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .anonymous(AbstractHttpConfigurer::disable)
        .exceptionHandling(handling ->
            handling.accessDeniedHandler((request, response, denied) -> {
              RequestFacts.refuse(request, "wrong-csrf-token");
              var isLogin = request.getServletPath().equals(StaffGateFilter.LOGIN);
              if (!isLogin && cookies.readSession(request).isEmpty()) {
                // 別の画面でログアウトした後は、合言葉もない。操作は行わず、ログインを求める。
                StaffGateFilter.requireLogin(request, response);
              } else {
                Failure.REJECTED.send(request, response);
              }
            }))
        .addFilterAfter(
            new StaffGateFilter(identifier, accounts, cookies, returnPath), CsrfFilter.class)
        .build();
  }

  /** U1、U2、U3 が持つ画面と、操作の種類の名前を、共通の枠に登録する（K11）。 */
  @Bean
  StaffWebRegistry staffWebRegistry() {
    var registry = new StaffWebRegistry();
    registry.registerMenuItem(new MenuItem("今日の作業", TodayController.PATH, 10, false));
    registry.registerMenuItem(new MenuItem("在庫予定", ForecastListController.PATH, 20, false));
    registry.registerMenuItem(new MenuItem("基本情報", ReturnPath.HOME, 70, false));
    registry.registerMenuItem(new MenuItem("担当者", StaffGateFilter.STAFF_MEMBERS, 90, true));
    registry.registerMenuItem(new MenuItem("操作の記録", OperationLogController.PATH, 100, false));
    registry.registerBasicInfoTab(new BasicInfoTab("商品", "products", 10));
    registry.registerBasicInfoTab(new BasicInfoTab("単品", "items", 20));
    registry.registerBasicInfoTab(new BasicInfoTab("仕入先", "suppliers", 30));
    registry.registerBasicInfoTab(new BasicInfoTab("店の連絡先", "shop-contact", 40));
    registry.registerBasicInfoTab(new BasicInfoTab("手元の在庫", InitialStockController.TAB, 35));
    registerOperationKinds(registry);
    return registry;
  }

  private static void registerOperationKinds(StaffWebRegistry registry) {
    registry.registerOperationKind("supplier.registered", "仕入先を登録");
    registry.registerOperationKind("supplier.changed", "仕入先を変更");
    registry.registerOperationKind("supplier.stopped", "仕入先を停止");
    registry.registerOperationKind("supplier.resumed", "仕入先の停止を解除");
    registry.registerOperationKind("supplier.deleted", "仕入先を削除");
    registry.registerOperationKind("item.registered", "単品を登録");
    registry.registerOperationKind("item.changed", "単品を変更");
    registry.registerOperationKind("item.stopped", "単品を停止");
    registry.registerOperationKind("item.resumed", "単品の停止を解除");
    registry.registerOperationKind("item.deleted", "単品を削除");
    registry.registerOperationKind("product.registered", "商品を登録");
    registry.registerOperationKind("product.changed", "商品を変更");
    registry.registerOperationKind("product.stopped", "商品を停止");
    registry.registerOperationKind("product.resumed", "商品の停止を解除");
    registry.registerOperationKind("product.deleted", "商品を削除");
    registry.registerOperationKind("shop-contact.saved", "店の連絡先を保存");
    registry.registerOperationKind("admin.created", "最初の管理者を作成");
    registry.registerOperationKind("staff.registered", "担当者を登録");
    registry.registerOperationKind("staff.changed", "担当者を変更");
    registry.registerOperationKind("staff.stopped", "担当者を停止");
    registry.registerOperationKind("staff.resumed", "担当者の停止を解除");
    registry.registerOperationKind("temporary-password.issued", "仮のパスワードを発行");
    registry.registerOperationKind("password.decided", "パスワードを決定");
    registry.registerOperationKind("check-data.added", "確認用のデータを追加");
    registry.registerOperationKind("check-data.removed", "確認用のデータを削除");
    registry.registerOperationKind("stock.initial-registered", "使い始めの在庫を登録");
    registry.registerOperationKind("stock.disposed", "廃棄を記録");
    registry.registerOperationKind("stock.corrected", "在庫数を修正");
    registry.registerOperationKind("purchase.recorded", "発注の記録");
    registry.registerOperationKind("purchase.cancelled", "発注の取り消し");
    registry.registerOperationKind("purchase.received", "入荷の記録");
    registry.registerOperationKind("purchase.arrival-changed", "入荷予定日の変更");
    registry.registerOperationKind("customer.temporary-password-issued", "得意先の仮のパスワードを発行");
    registry.registerOperationKind("order.delivery-date-changed", "届け日を変更");
    registry.registerOperationKind("order.cancelled", "注文を取り消し");
    registry.registerOperationKind("order.bundled", "結束済みにした");
    registry.registerOperationKind("order.shipped", "出荷済みにした");
    registry.registerOperationKind("order.could-not-ship", "出荷できずにした");
    registry.registerOperationKind("customer.erasure-completed", "個人情報を消した");
    registry.registerOperationKind("customer.erasure-declined", "出荷前の受注があるため、個人情報を消さなかった");
    registry.registerOperationKind("system.daily-run", "1 日 1 回の処理");
    registry.registerOperationKind("system.restored", "控えから戻した");
    registry.registerOperationKind("system.service-suspended", "休止を始めた");
    registry.registerOperationKind("system.service-resumed", "休止を終えた");
  }
}
