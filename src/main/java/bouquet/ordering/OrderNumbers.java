package bouquet.ordering;

import bouquet.ordering.calculation.OrderNumberForm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 注文番号の連番（BR31.3）。データベースの連番を使い、押さえを持たない。取った番号は、取引が戻っても戻らない。
 *
 * <p>最大（999999）を超えたら断る。警告の境目（899999）を超えたら、取るたびに警告を残す。
 */
@Component
class OrderNumbers {
  private static final Logger LOG = LoggerFactory.getLogger(OrderNumbers.class);

  /** 連番の最大を超えて、取れなかった。 */
  static final class ExhaustedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    ExhaustedException(Throwable cause) {
      super("注文番号の連番が上限に達しました。", cause);
    }
  }

  private final JdbcClient jdbc;
  private final OrderStore store;

  OrderNumbers(JdbcClient jdbc, OrderStore store) {
    this.jdbc = jdbc;
    this.store = store;
  }

  /** 次の注文番号を取る。 */
  String next() {
    long sequence;
    try {
      sequence =
          jdbc.sql("/* ordering.nextOrderNumber */ SELECT nextval('order_number_seq')")
              .query(Long.class)
              .single();
    } catch (DataAccessException e) {
      // 連番が最大を超えるときだけ、データベースは 2200H（sequence_generator_limit_exceeded）で断る。
      if (isLimitExceeded(e)) {
        LOG.atError().addKeyValue("event", "order.number-exhausted").log("注文番号の連番が上限に達しました。");
        throw new ExhaustedException(e);
      }
      throw e;
    }
    if (OrderNumberForm.isNearLimit(sequence)) {
      LOG.atWarn()
          .addKeyValue("event", "order.number-nearly-exhausted")
          .addKeyValue("sequence", sequence)
          .log("注文番号の連番が上限に近づいています。");
    }
    return OrderNumberForm.format(sequence);
  }

  /**
   * 連番の値を、今の値と受注の表の最大の番号の、大きい方に進める。何度呼んでも結果は同じ。控えから戻した後に、U8 が呼ぶ（BR31.3）。
   *
   * @return 進めた後の値
   */
  long advanceOrderNumberTo() {
    return advanceOrderNumberTo(0);
  }

  /**
   * 連番の値を、今の値、受注の表の最大の番号、atLeast のいちばん大きいものに進める。何度呼んでも結果は同じ。
   *
   * <p>控えから戻した後に、控えを取った後に取った番号（求めの記録が覚えている）まで進めるために、atLeast を使う。
   */
  long advanceOrderNumberTo(long atLeast) {
    // まだ 1 度も取っていない連番は、last_value が 1 でも、取った番号は 0 とみなす。
    var current =
        jdbc.sql(
                "/* ordering.sequenceValue */ SELECT CASE WHEN is_called THEN last_value ELSE 0 END"
                    + " FROM order_number_seq")
            .query(Long.class)
            .single();
    var target = Math.max(Math.max(current, store.maxOrderNumber()), atLeast);
    if (target > current) {
      jdbc.sql("/* ordering.advanceSequence */ SELECT setval('order_number_seq', :value, true)")
          .param("value", target)
          .query(Long.class)
          .single();
    }
    return target;
  }

  private static boolean isLimitExceeded(Throwable error) {
    for (var cause = error; cause != null; cause = cause.getCause()) {
      if (cause instanceof java.sql.SQLException sql && "2200H".equals(sql.getSQLState())) {
        return true;
      }
    }
    return false;
  }
}
