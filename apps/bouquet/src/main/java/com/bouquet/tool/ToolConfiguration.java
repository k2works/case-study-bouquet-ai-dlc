package com.bouquet.tool;

import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;

/**
 * 道具の入口の Spring の設定です（NFR5.39）。画面の側（{@code web}、{@code staffconsole}、{@code storefront}）は走査に入れず、Web
 * のサーバーも、セキュリティの画面側の設定も、Thymeleaf も組み立てません。
 *
 * <p>データソース、JDBC、取引は、自動設定のまま使います。Flyway は動かしません（ToolMain が設定で止めます）。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = ToolBean.SETTING, havingValue = "true")
@EnableAutoConfiguration(
    excludeName = {
      "org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration",
      "org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration",
      "org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration",
      "org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration",
      "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
      "org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration",
      "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
      "org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration"
    })
@AutoConfigurationPackage(
    basePackages = {
      "com.bouquet.accounts",
      "com.bouquet.ordering",
      "com.bouquet.catalog",
      "com.bouquet.shared",
      "com.bouquet.tool"
    })
@ComponentScan(
    basePackages = {
      "com.bouquet.accounts",
      "com.bouquet.ordering",
      "com.bouquet.catalog",
      "com.bouquet.shared",
      "com.bouquet.tool"
    },
    excludeFilters =
        @Filter(
            type = FilterType.ANNOTATION,
            classes = {Controller.class, ControllerAdvice.class}))
class ToolConfiguration {}
