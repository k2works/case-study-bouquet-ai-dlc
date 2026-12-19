package com.example.bouquet.storefrontui;

import com.example.bouquet.shared.operationlog.OperationLog;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** 画面が作った形でない印を断る。値は記録せず、欄の名前だけを書く。 */
@Component
class SubmissionKeyCheck {

  private final OperationLog operationLog;

  SubmissionKeyCheck(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  void require(OrderForm form, String operation) {
    if (!SubmissionKeys.isWellFormed(form.submissionKey())) {
      operationLog.malformed(operation, List.of("submissionKey"));
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
  }
}
