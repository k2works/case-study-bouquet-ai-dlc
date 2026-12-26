package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.DemoMode;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffui.StaffAddresses;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Path;
import java.util.Objects;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.server.ConfigurableWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** 画面のアプリを起動するときと止めるときに行うこと（RD6）。 */
@Configuration
class StartupConfiguration {

  /** 待ち受ける場所を 127.0.0.1 に決める。環境変数で広げられないように、ほかの設定のあとに上書きする（NFR6.1）。デモ起動を外に開いたときだけ、どこからでも受ける。 */
  @Bean
  @Order(Ordered.LOWEST_PRECEDENCE)
  WebServerFactoryCustomizer<ConfigurableWebServerFactory> listenOnlyInsideThePc()
      throws UnknownHostException {
    InetAddress insideThePc = InetAddress.getByName("127.0.0.1");
    InetAddress anywhere = InetAddress.getByName("0.0.0.0");
    return factory -> factory.setAddress(DemoMode.isOpen() ? anywhere : insideThePc);
  }

  /** 受け付けを始める前に、店の連絡先があることを確かめる。 */
  @Bean
  SmartInitializingSingleton requireShopContact(
      @Value("${bouquet.shop-contact}") String shopContact) {
    return () -> {
      if (shopContact.isBlank()) {
        throw new StartupProblem("店の連絡先が空です。環境変数 BOUQUET_SHOP_CONTACT に、画面に示す連絡先を入れてください。");
      }
    };
  }

  /** 受け付けを始める前に、全員のログインを終わらせる（SD3）。 */
  @Bean
  SmartInitializingSingleton endSessionsBeforeAccepting(StaffAccess staffAccess) {
    return staffAccess::endAllSessions;
  }

  @Bean
  ApplicationListener<ApplicationReadyEvent> announceStart(
      OperationLog operationLog, @Value("${bouquet.var-dir}") Path varDir) {
    return event -> {
      String port = event.getApplicationContext().getEnvironment().getProperty("local.server.port");
      operationLog.started(version(), DatabaseFile.location(varDir).toString(), port);
      System.out.println(
          "起動しました。開くアドレス: http://127.0.0.1:" + port + StaffAddresses.LOGIN + " （止めるときは Ctrl+C）");
    };
  }

  @Bean
  ApplicationListener<ContextClosedEvent> recordStop(OperationLog operationLog) {
    return event -> operationLog.stopped(version());
  }

  /** 組み立てた jar に書いてある版。組み立てる前に動かしたときは、ない。 */
  private static String version() {
    return Objects.requireNonNullElse(
        BouquetApplication.class.getPackage().getImplementationVersion(), "-");
  }
}
