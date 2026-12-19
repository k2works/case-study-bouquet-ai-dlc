package com.bouquet.shared;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 画面用の入口を、外側と内側の 2 段で動かします（reliability-design.md）。
 *
 * <p>内側は、許可の確認、入力の確認、読み書きを 1 つの保存のまとまりで行います。外側は、まとまりを取り消した後に、故障を結果に変え、ログを 1 回だけ残します。
 */
@Component
public class Entrance {

  private final TransactionTemplate transaction;

  public Entrance(TransactionTemplate transaction) {
    this.transaction = transaction;
  }

  public <T> Result<T> run(String operation, Supplier<Result<T>> inner) {
    return run(operation, inner, failure -> Optional.empty());
  }

  /**
   * 決まりの重なりのように、断りに変えられる例外があるときに使います。
   *
   * @param operation ログに残す操作の名前
   * @param toRefusal 例外を断りに変える。故障なら空を返す
   */
  public <T> Result<T> run(
      String operation,
      Supplier<Result<T>> inner,
      Function<RuntimeException, Optional<Result<T>>> toRefusal) {
    Result<T> result;
    try {
      result = runInTransaction(inner);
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

  private <T> Result<T> runInTransaction(Supplier<Result<T>> inner) {
    return transaction.execute(status -> {
      Result<T> result = inner.get();
      if (!(result instanceof Result.Ok<T>)) {
        status.setRollbackOnly();
      }
      return result;
    });
  }
}
