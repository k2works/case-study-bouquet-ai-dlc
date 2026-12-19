package bouquet.staffweb;

/** 画面の処理をやめて、決まった失敗の画面を返す。仕組みの失敗ではないため、エラーとして記録しない。 */
class FailureException extends RuntimeException {
  private final transient Failure failure;

  FailureException(Failure failure) {
    super(failure.name());
    this.failure = failure;
  }

  Failure failure() {
    return failure;
  }
}
