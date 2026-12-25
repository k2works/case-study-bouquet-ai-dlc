package com.example.bouquet.staffui;

import com.example.bouquet.shared.SubmissionKeys;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * S7 が作った形でない送り直しの印を断る（BR39.2、SD44）。Ordering を呼ぶ前に確かめる。値は記録せず、欄の名前だけを書く。StorefrontUI の {@code
 * SubmissionKeyCheck} と同じ扱いにする。
 */
@Component
class PhoneOrderKeyCheck {

  private static final String FIELD = "submissionKey";

  private final OperationLog operationLog;

  PhoneOrderKeyCheck(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  /** 確認と戻る操作の確かめ。記録の行に経路を書かない。 */
  void require(PhoneOrderForm form, String operation) {
    if (!SubmissionKeys.isWellFormed(form.submissionKey())) {
      operationLog.malformed(operation, List.of(FIELD));
      throw badRequest();
    }
  }

  /** 受け付けの操作の確かめ。記録の行の最後に、受注の経路を書く（BR42.1、OD17）。 */
  void requireToPlace(PhoneOrderForm form, String operation, String channel) {
    if (!SubmissionKeys.isWellFormed(form.submissionKey())) {
      operationLog.malformed(operation, List.of(FIELD), channel);
      throw badRequest();
    }
  }

  private static ResponseStatusException badRequest() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }
}
