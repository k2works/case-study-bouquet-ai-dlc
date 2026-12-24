package com.bouquet.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import java.util.Arrays;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Controller;
import org.springframework.web.context.WebApplicationContext;

/** 画面のアプリと道具の入口が、混ざらないことを確かめます（NFR5.39、BR30.1）。 */
@Tag("u7")
class ToolStructureTest extends DatabaseTest {

  @Autowired private ApplicationContext application;
  @Autowired private Environment environment;

  @Test
  void 画面のアプリを_Web_つきで起動しても_道具の_Bean_は_1_つもない() {
    assertThat(application).isInstanceOf(WebApplicationContext.class);
    assertThat(toolBeanNames(application)).isEmpty();
  }

  @Test
  void 道具の入口には_Web_のサーバーも_コントローラーもない() {
    ConfigurableApplicationContext tool = ToolSession.of(environment).context();

    assertThat(tool).isNotInstanceOf(WebApplicationContext.class);
    assertThat(tool.getBeansWithAnnotation(Controller.class)).isEmpty();
    assertThat(tool.getBeanNamesForType(org.springframework.boot.web.server.WebServer.class))
        .isEmpty();
    assertThat(tool.containsBean("dispatcherServlet")).isFalse();
    assertThat(tool.containsBean("springSecurityFilterChain")).isFalse();
    assertThat(webSideBeans(tool)).isEmpty();
  }

  @Test
  void 道具の入口は_表の変更を動かさず_道具のプロファイルで起動する() {
    ConfigurableApplicationContext tool = ToolSession.of(environment).context();

    assertThat(
            tool.getEnvironment().acceptsProfiles(org.springframework.core.env.Profiles.of("tool")))
        .isTrue();
    assertThat(tool.getBeanNamesForType(org.flywaydb.core.Flyway.class)).isEmpty();
    assertThat(
            tool.getEnvironment()
                .getProperty("spring.datasource.hikari.data-source-properties.options"))
        .contains("lock_timeout=4000");
  }

  private static String[] toolBeanNames(ApplicationContext context) {
    return Arrays.stream(context.getBeanDefinitionNames())
        .filter(name -> typeNameOf(context, name).startsWith("com.bouquet.tool."))
        .toArray(String[]::new);
  }

  /** 画面の側（web、staffconsole、storefront）の部品の名前です。 */
  private static String[] webSideBeans(ApplicationContext context) {
    return Arrays.stream(context.getBeanDefinitionNames())
        .filter(name -> {
          String type = typeNameOf(context, name);
          return type.startsWith("com.bouquet.web.")
              || type.startsWith("com.bouquet.staffconsole.")
              || type.startsWith("com.bouquet.storefront.");
        })
        .toArray(String[]::new);
  }

  private static String typeNameOf(ApplicationContext context, String beanName) {
    Class<?> type = context.getType(beanName);
    return type == null ? "" : type.getName();
  }
}
