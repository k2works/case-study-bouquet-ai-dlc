package com.bouquet.tool;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 道具の入口の部品の印です。{@code bouquet.tool.enabled=true} のときだけ動きます。
 *
 * <p>画面のアプリは、この設定を付けないので、{@code com.bouquet} の走査に入っても、道具の部品を 1 つも作りません（NFR5.39）。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
@ConditionalOnProperty(name = ToolBean.SETTING, havingValue = "true")
@interface ToolBean {

  /** 道具の入口を動かす設定の名前です。 */
  String SETTING = "bouquet.tool.enabled";
}
