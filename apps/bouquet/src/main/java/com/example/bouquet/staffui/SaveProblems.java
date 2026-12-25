package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.shared.operationlog.OperationLog;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** 保存できなかった理由を記録し、入力を残した画面に知らせを足す（BR1.4、BR9.2）。 */
@Component
class SaveProblems {

  private final OperationLog operationLog;

  SaveProblems(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  /** 混み合っていて保存できなかった（SC7、RD23）。理由だけを記録する（OD7）。 */
  ModelAndView busy(ModelAndView screen, String operation, CatalogSaveResult<?> result) {
    OperationLog.Reason reason =
        result instanceof CatalogSaveResult.Busy<?> busy
                && busy.reason() == CatalogSaveResult.BusyReason.PHOTO
            ? OperationLog.Reason.PHOTO_BUSY
            : OperationLog.Reason.ROW_BUSY;
    operationLog.busy(operation, reason);
    return refused(
        screen, HttpStatus.SERVICE_UNAVAILABLE, "混み合っているため、保存できませんでした。もう一度「保存する」を押してください");
  }

  /** 保存先などが故障した。 */
  ModelAndView fault(ModelAndView screen, String operation, RuntimeException fault) {
    return fault(screen, operation, fault, "保存できませんでした。もう一度お試しください");
  }

  /** 保存先などが故障した。何ができなかったかを、渡した文で示す。 */
  ModelAndView fault(
      ModelAndView screen, String operation, RuntimeException fault, String message) {
    operationLog.fault(operation, fault);
    return refused(screen, HttpStatus.INTERNAL_SERVER_ERROR, message)
        .addObject("inquiryNumber", operationLog.currentId());
  }

  /** 業務の決まりで断った。記録はしない。 */
  ModelAndView refused(ModelAndView screen, HttpStatus status, String message) {
    screen.setStatus(status);
    return screen.addObject("problem", message);
  }
}
