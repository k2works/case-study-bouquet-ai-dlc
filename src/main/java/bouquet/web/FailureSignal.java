package bouquet.web;

/** 画面の処理をやめて、決まった失敗の画面を返す。仕組みの失敗ではないため、エラーとして記録しない。 */
public class FailureSignal extends RuntimeException {
  private final transient FailureKind kind;

  public FailureSignal(FailureKind kind) {
    super(kind.name());
    this.kind = kind;
  }

  public FailureKind kind() {
    return kind;
  }
}
