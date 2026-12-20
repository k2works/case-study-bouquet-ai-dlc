package com.bouquet.shared;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 画面用の入口を、外側と内側の 2 段で動かします（reliability-design.md）。
 *
 * <p>内側は、許可の確認、入力の確認、読み書きを行います。外側は、内側の保存のまとまりを終えた後に、故障を結果に変え、ログを 1 回だけ残します。
 *
 * <p>1 回の呼び出しで同時に使うデータベースの接続は、どの形でも 1 本までです。
 */
@Component
public class Entrance {

  private final TransactionTemplate transaction;

  public Entrance(TransactionTemplate transaction) {
    this.transaction = transaction;
  }

  /** 1 つの保存のまとまりで動かします。断りと故障では、何も残しません。 */
  public <T> Result<T> run(String operation, Supplier<Result<T>> inner) {
    return reporting(
        operation,
        () ->
            transaction.execute(status -> {
              Result<T> result = inner.get();
              if (!(result instanceof Result.Ok<T>)) {
                status.setRollbackOnly();
              }
              return result;
            }),
        Entrance::alwaysFault);
  }

  /**
   * 操作者が決まっている操作を動かします。業務の処理が断っても、操作者の確認が書いたもの（最後の操作の日時）は残します（NFR8.7）。
   *
   * @param gate 操作者の確認。断る前に書いたものは、そのまま残る
   * @param inner 業務の処理。断ると、書いたものをすべて取り消す
   */
  public <G, T> Result<T> run(
      String operation, Supplier<Result<G>> gate, Function<G, Result<T>> inner) {
    return run(operation, gate, inner, Entrance::alwaysFault);
  }

  /**
   * 操作者が決まっている操作を動かし、業務の処理で出た、見分けられる例外を断りに変えます（NFR8.17）。
   *
   * @param toRefusal 決まりの重なりのような例外を断りに変える。故障なら空を返す。操作者の確認の例外は渡さない
   */
  public <G, T> Result<T> run(
      String operation,
      Supplier<Result<G>> gate,
      Function<G, Result<T>> inner,
      Function<RuntimeException, Optional<Result<T>>> toRefusal) {
    return reporting(
        operation,
        () ->
            transaction.execute(status ->
                gate.get()
                    .then(operator -> keepingGate(status, () -> inner.apply(operator), toRefusal))),
        Entrance::alwaysFault);
  }

  /**
   * 段ごとに別々に保存しながら動かします。パスワードの計算のように、接続を持たずに行う処理をはさめます。
   *
   * @param toRefusal 決まりの重なりのような例外を断りに変える。故障なら空を返す
   */
  public <T> Result<T> runInSteps(
      String operation,
      Function<EntranceSteps, Result<T>> steps,
      Function<RuntimeException, Optional<Result<T>>> toRefusal) {
    EntranceSteps separately =
        new EntranceSteps() {
          @Override
          public <S> S save(Supplier<S> step) {
            return transaction.execute(status -> step.get());
          }
        };
    return reporting(operation, () -> steps.apply(separately), toRefusal);
  }

  /** どの例外も故障として扱うときに、断りに変える処理として渡します。 */
  public static <T> Optional<Result<T>> alwaysFault(RuntimeException failure) {
    return Optional.empty();
  }

  /** 業務の処理が断るか、例外が断りに変わったら、操作者の確認の直後まで取り消します。 */
  private static <T> Result<T> keepingGate(
      TransactionStatus status,
      Supplier<Result<T>> inner,
      Function<RuntimeException, Optional<Result<T>>> toRefusal) {
    Object afterGate = status.createSavepoint();
    Result<T> result;
    try {
      result = inner.get();
    } catch (RuntimeException failure) {
      result = toRefusal.apply(failure).orElseThrow(() -> failure);
    }
    if (!(result instanceof Result.Ok<T>)) {
      status.rollbackToSavepoint(afterGate);
    }
    return result;
  }

  private static <T> Result<T> reporting(
      String operation,
      Supplier<Result<T>> work,
      Function<RuntimeException, Optional<Result<T>>> toRefusal) {
    Result<T> result;
    try {
      result = work.get();
    } catch (RuntimeException failure) {
      Optional<Result<T>> refusal = toRefusal.apply(failure);
      if (refusal.isEmpty()) {
        EventLog.fault(operation, failure);
        return Result.failed();
      }
      result = refusal.get();
    }
    if (result instanceof Result.Refused<T> refused) {
      EventLog.refusal(operation, refused);
    }
    return result;
  }
}
