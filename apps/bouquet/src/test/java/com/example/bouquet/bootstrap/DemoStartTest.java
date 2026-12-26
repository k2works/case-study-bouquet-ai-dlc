package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.shared.DemoMode;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.LoginResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.net.InetAddress;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

@Tag("u7")
@DisplayName("デモ起動")
class DemoStartTest {

  @TempDir Path varDir;

  @AfterEach
  void endDemo() {
    DemoMode.end();
  }

  @Test
  @DisplayName("デモのスタッフを登録すると、デモの ID とパスワードでログインできる")
  void registersTheDemoStaff() {
    try (AnnotationConfigApplicationContext context = StaffSeed.open(varDir)) {
      StaffAccess staffAccess = context.getBean(StaffAccess.class);
      JapanClock clock = context.getBean(JapanClock.class);

      DemoMode.start(false);
      DemoStart.registerStaff(staffAccess, clock);

      DemoMode.Login login = DemoMode.login().orElseThrow();
      assertThat(staffAccess.login(login.name(), SecretText.of(login.secret()), clock.now()))
          .isInstanceOf(LoginResult.LoggedIn.class);
    }
  }

  @Test
  @DisplayName("ふだんは PC の中だけで待ち受け、デモを外に開いたときだけ、どこからでも受ける（NFR6.1）")
  void listensOutsideOnlyWhenTheDemoIsOpen() throws Exception {
    assertThat(addressWhenStarted()).isEqualTo(InetAddress.getByName("127.0.0.1"));

    DemoMode.start(true);

    assertThat(addressWhenStarted()).isEqualTo(InetAddress.getByName("0.0.0.0"));
  }

  @Test
  @DisplayName("デモが外に開いていなければ、デモでも PC の中だけで待ち受ける")
  void staysInsideThePcWhenTheDemoIsNotOpen() throws Exception {
    DemoMode.start(false);

    assertThat(addressWhenStarted()).isEqualTo(InetAddress.getByName("127.0.0.1"));
  }

  @Test
  @DisplayName("Heroku が決めた番号があれば、その番号で待ち受ける。なければ指定しない")
  void usesThePortTheHostingGives() {
    assertThat(DemoStart.portFrom("34567")).contains("34567");
    assertThat(DemoStart.portFrom(null)).isEmpty();
    assertThat(DemoStart.portFrom(" ")).isEmpty();
    assertThat(DemoStart.portFrom("abc")).isEmpty();
  }

  private static InetAddress addressWhenStarted() throws Exception {
    TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory();
    @SuppressWarnings("unchecked")
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> customizer =
        (WebServerFactoryCustomizer<TomcatServletWebServerFactory>)
            (WebServerFactoryCustomizer<?>) new StartupConfiguration().listenOnlyInsideThePc();
    customizer.customize(factory);
    return factory.getAddress();
  }
}
