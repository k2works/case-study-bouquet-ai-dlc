package com.example.bouquet.storefrontui;

import com.example.bouquet.shared.SubmissionKeys;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** 画面が作った形でない印を断る。値は記録せず、欄の名前だけを書く。 */
@Component
class SubmissionKeyCheck {

  private static final String FIELD = "submissionKey";

  private final OperationLog operationLog;

  SubmissionKeyCheck(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  /** 確認と戻る操作の確かめ。記録の行に経路を書かない。 */
  void require(OrderForm form, String operation) {
    if (!SubmissionKeys.isWellFormed(form.submissionKey())) {
      operationLog.malformed(operation, List.of(FIELD));
      throw badRequest();
    }
  }

  /** 確定の操作の確かめ。記録の行の最後に、受注の経路を書く（BR42.1、OD17）。 */
  void requireToPlace(OrderForm form, String channel) {
    if (!SubmissionKeys.isWellFormed(form.submissionKey())) {
      operationLog.malformed(OrderPlacementController.OPERATION, List.of(FIELD), channel);
      throw badRequest();
    }
  }

  private static ResponseStatusException badRequest() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }
}
