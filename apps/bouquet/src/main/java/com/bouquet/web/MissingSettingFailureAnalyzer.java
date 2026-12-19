package com.bouquet.web;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.util.PlaceholderResolutionException;

/** 要る設定がなくて止まるときに、設定の名前だけを出します（BR7.2）。 */
@Order(Ordered.HIGHEST_PRECEDENCE)
class MissingSettingFailureAnalyzer
    extends AbstractFailureAnalyzer<PlaceholderResolutionException> {

  @Override
  protected FailureAnalysis analyze(Throwable rootFailure, PlaceholderResolutionException cause) {
    return new FailureAnalysis(
        "設定がありません：" + cause.getPlaceholder(),
        "開発者のパソコンでは、.env.local にこの名前の値があることを確かめてください。" + "ないときは、手順書の「準備」を行ってください。",
        cause);
  }
}
