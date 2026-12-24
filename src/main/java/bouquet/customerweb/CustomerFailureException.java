package bouquet.customerweb;

import bouquet.web.FailureSignal;

/** 画面の処理をやめて、決まった失敗の画面を返す。仕組みの失敗ではないため、エラーとして記録しない。 */
class CustomerFailureException extends FailureSignal {
  CustomerFailureException(CustomerFailure failure) {
    super(failure);
  }
}
