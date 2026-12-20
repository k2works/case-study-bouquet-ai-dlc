package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.ReceiptInput;
import com.example.bouquet.inventory.application.ReceiveArrivalResult;
import com.example.bouquet.shared.operationlog.OperationLog;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * S4 の「入荷した」（W13）。
 *
 * <p>保存と同じく、2 つの枠の入力もまとめて受け取り、保存前の入力を残した画面を返す（RD12）。
 */
@Controller
class ReceiptController {

  private static final String OPERATION = "receiveArrival";

  private final Inventory inventory;
  private final StockScreen screen;
  private final SaveProblems problems;
  private final OperationLog operationLog;

  ReceiptController(
      Inventory inventory, StockScreen screen, SaveProblems problems, OperationLog operationLog) {
    this.inventory = inventory;
    this.screen = screen;
    this.problems = problems;
    this.operationLog = operationLog;
  }

  @PostMapping(StaffAddresses.RECEIVE)
  ModelAndView receiveArrival(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam(defaultValue = "") String materialId,
      @RequestParam MultiValueMap<String, String> sent) {
    Sent input =
        new Sent(
            materialId, StockPane.read(sent), ArrivalPane.read(sent), ReceiptPane.read(sent), now);
    ReceiveArrivalResult result;
    try {
      result = inventory.receiveArrival(input.toReceipt(), now);
    } catch (RuntimeException fault) {
      return problems.fault(
          reopened(input, input.receipt()), OPERATION, fault, "移せませんでした。もう一度お試しください");
    }
    return switch (result) {
      case ReceiveArrivalResult.Received received -> received(input, received);
      case ReceiveArrivalResult.CountedAnswerRequired _ ->
          reopened(input, input.receipt().asking());
      case ReceiveArrivalResult.InvalidInput invalid ->
          reopened(input, input.receipt())
              .addObject("errors", StockMessages.ofReceipt(invalid.errors()));
      case ReceiveArrivalResult.StockNotEntered _ -> refused(input, "先に、現在の在庫を入力してください");
      case ReceiveArrivalResult.ArrivalGone _ -> changedEarlier(input, "この予定は、もう在庫に移されたか、消されています");
      case ReceiveArrivalResult.Conflict _ -> changedEarlier(input, "ほかの人が先に直していました。在庫に移していません");
      case ReceiveArrivalResult.MaterialNotFound _ -> screen.materialNotFound();
    };
  }

  /** 在庫の枠は新しい内容にし、入荷予定の枠は、受けた行だけを外してほかの入力を残す（BR13.2）。 */
  private ModelAndView received(Sent input, ReceiveArrivalResult.Received received) {
    boolean added =
        received.stock().version() != StockController.versionOf(input.stock().version());
    operationLog.received(OPERATION, input.materialId(), added);
    return screen
        .show(
            input.materialId(),
            StockPane.of(Optional.of(received.stock())),
            input.arrivals().without(input.receipt().arrivalId(), received.plan()),
            input.now())
        .addObject(StockController.OPERATED, StockController.ARRIVALS)
        .addObject("saved", true)
        .addObject(
            "receivedText",
            added ? input.receipt().quantity().strip() + " 本を在庫に移しました" : "予定だけを消しました");
  }

  /** 窓を開き直す画面。2 つの枠の入力は、送られたまま返す。 */
  private ModelAndView reopened(Sent input, ReceiptPane receipt) {
    return screen
        .show(input.materialId(), input.stock(), input.arrivals(), input.now())
        .addObject("receipt", receipt)
        .addObject(StockController.OPERATED, "receipt");
  }

  private ModelAndView changedEarlier(Sent input, String message) {
    operationLog.conflict(OPERATION, input.materialId());
    return refused(input, message);
  }

  /**
   * 窓を閉じて、今の内容を読み直す。
   *
   * <p>在庫の枠に保存前の入力があれば「入荷した」は押せないので、在庫はそのまま置き換える（BR13.4）。
   */
  private ModelAndView refused(Sent input, String message) {
    String materialId = input.materialId();
    ModelAndView shown =
        screen
            .show(
                materialId,
                StockPane.of(inventory.getStock(materialId)),
                input.arrivals().reread(inventory.getArrivalPlan(materialId)),
                input.now())
            .addObject(StockController.OPERATED, StockController.ARRIVALS);
    return problems.refused(shown, HttpStatus.CONFLICT, message);
  }

  /** 画面から届いた入力。 */
  private record Sent(
      String materialId,
      StockPane stock,
      ArrivalPane arrivals,
      ReceiptPane receipt,
      OffsetDateTime now) {

    ReceiptInput toReceipt() {
      return new ReceiptInput(
          materialId,
          receipt.arrivalId(),
          receipt.arrivedOn(),
          receipt.quantity(),
          receipt.alreadyCounted(),
          StockController.versionOf(stock.version()),
          StockController.versionOf(arrivals.version()));
    }
  }
}
