package com.bouquet.web;

import com.bouquet.shared.SetupException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** 設定の誤りで止まるときに、長い足跡でなく、理由だけを出します。 */
class SetupFailureAnalyzer extends AbstractFailureAnalyzer<SetupException> {

  @Override
  protected FailureAnalysis analyze(Throwable rootFailure, SetupException cause) {
    return new FailureAnalysis(cause.getMessage(), "設定を直して、もう一度動かしてください。", cause);
  }
}
