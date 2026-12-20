package com.bouquet.catalog.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 商品を変える 5 つの操作に共通の、操作者の確認、待つ長さの上限、同じ名前の断り、変更のログです。 */
final class ProductChanges {

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final ProductLock lock;

  ProductChanges(Entrance entrance, OperatorCheck operatorCheck, ProductLock lock) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.lock = lock;
  }

  /** 操作を動かし、保存が終わった後に、変えたことをログに 1 行残します（NFR10.9、NFR10.10）。 */
  <T> Result<T> run(
      String operation, SessionToken token, Role role, Supplier<Result<Change<T>>> work) {
    Result<Saved<T>> result =
        entrance.run(
            operation,
            () -> operatorCheck.check(token, Requirement.staff(role)),
            (Operator operator) -> {
              lock.limitWaiting();
              return work.get().map(change -> new Saved<>(change, operator.id()));
            },
            ProductCheck::refusalOfSameName);
    return result.map(saved -> {
      saved.change().log().accept(new Source(operation, saved.staffId()));
      return saved.change().value();
    });
  }

  /**
   * 業務の処理の結果と、ログに残す「何をどう変えたか」です。
   *
   * @param log 変えたことを残す。何も変えなかったときは、何もしない
   */
  record Change<T>(T value, Consumer<Source> log) {

    static <T> Change<T> ofItem(T value, long itemId) {
      return new Change<>(
          value, source -> EventLog.change(source.operation(), "ITEM:" + itemId, source.staffId()));
    }

    static <T> Change<T> ofBouquet(T value, long bouquetId, SaleStatus saleStatus) {
      return new Change<>(
          value,
          source ->
              EventLog.change(
                  source.operation(), "BOUQUET:" + bouquetId, source.staffId(), saleStatus));
    }

    static <T> Change<T> nothing(T value) {
      return new Change<>(value, source -> {});
    }
  }

  /** どの操作で、どのスタッフが変えたかです。 */
  record Source(String operation, long staffId) {}

  private record Saved<T>(Change<T> change, long staffId) {}
}
