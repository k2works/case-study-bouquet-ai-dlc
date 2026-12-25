package com.example.bouquet.ordering.infrastructure;

import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.OrderState;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 試験のときだけ使う、壊せる受注の保存先（RD36、Q7）。ふつうに起動したアプリには入らない。本物の保存先と同じく、組み立ての仕組みが包むので、final にしない。 */
public class BreakableOrders extends JdbcOrderRepository {

  /** 立てている間は、受注を保存すると故障する。 */
  public static final AtomicBoolean BROKEN = new AtomicBoolean();

  /** 受注を保存する前に待つ時間。0 なら待たない。 */
  public static final AtomicReference<Duration> DELAY = new AtomicReference<>(Duration.ZERO);

  /** 立てている間は、一覧の 3 つの問い合わせ（件数、選べる日、1 ページ）が故障する（RD43）。 */
  public static final AtomicBoolean LIST_BROKEN = new AtomicBoolean();

  /** 立てている間は、受注 1 件と必要な花材の読み取りが故障する（RD43）。 */
  public static final AtomicBoolean FIND_BROKEN = new AtomicBoolean();

  /** 立てている間は、受注の取り消しが故障する（RD69）。一覧と内容の読み取りは壊さない。 */
  public static final AtomicBoolean CANCEL_BROKEN = new AtomicBoolean();

  /** 立てている間は、受注の状態の読み直しが故障する（RD69）。一覧と内容の読み取りは壊さない。 */
  public static final AtomicBoolean STATE_BROKEN = new AtomicBoolean();

  /** 本物の保存先と同じ相手に書く。 */
  public BreakableOrders(JdbcClient client) {
    super(client);
  }

  @Override
  public int cancel(OrderNumber number, LocalDate today, OffsetDateTime cancelledAt) {
    breakIf(CANCEL_BROKEN);
    return super.cancel(number, today, cancelledAt);
  }

  @Override
  public Optional<OrderState> findState(OrderNumber number) {
    breakIf(STATE_BROKEN);
    return super.findState(number);
  }

  @Override
  public int count(OrderSearch search) {
    breakIf(LIST_BROKEN);
    return super.count(search);
  }

  @Override
  public List<LocalDate> shippingDates(OrderSearch search) {
    breakIf(LIST_BROKEN);
    return super.shippingDates(search);
  }

  @Override
  public List<ListedOrder> findPage(OrderSearch search) {
    breakIf(LIST_BROKEN);
    return super.findPage(search);
  }

  @Override
  public Optional<FoundOrder> find(OrderNumber number) {
    breakIf(FIND_BROKEN);
    return super.find(number);
  }

  private static void breakIf(AtomicBoolean broken) {
    if (broken.get()) {
      throw new IllegalStateException("試験で起こした故障");
    }
  }

  @Override
  public void add(Order order) {
    if (BROKEN.get()) {
      throw new IllegalStateException("試験で起こした故障");
    }
    try {
      Thread.sleep(DELAY.get());
    } catch (InterruptedException stopped) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("待っている間に止められた", stopped);
    }
    super.add(order);
  }
}
