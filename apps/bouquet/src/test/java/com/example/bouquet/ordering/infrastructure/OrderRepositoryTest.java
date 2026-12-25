package com.example.bouquet.ordering.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.MaterialDemand;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.OrderState;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedCaseInsensitiveMap;

@Tag("u1")
@DisplayName("受注の保存")
class OrderRepositoryTest {

  private static final RequiredMaterial ROSE = new RequiredMaterial("m-rose", 5);
  private static final RequiredMaterial GYPSOPHILA = new RequiredMaterial("m-gypsophila", 3);
  private static final OfferedBouquet SPRING =
      new OfferedBouquet("b-spring", "春のバラの花束", 5500, List.of(GYPSOPHILA, ROSE));

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private JdbcClient client;
  private OrderRepository orders;
  private TransactionTemplate unit;

  @BeforeEach
  void open() {
    reopen();
    new DatabaseSchema(client).prepare();
  }

  @AfterEach
  void close() {
    dataSource.close();
  }

  @Test
  @DisplayName("受注を足すと、ファイルを開き直しても、同じ内容と、最後に配った番号を読める（BR4.5）")
  void keepsOrderAfterReopen() {
    Order order = order(1, "key-1", "お誕生日\nおめでとう", "mihon@example.com", SPRING);

    unit.executeWithoutResult(_ -> orders.add(order));

    dataSource.close();
    reopen();
    assertThat(orders.findBySubmissionKey("key-1")).contains(order);
    assertThat(orders.findBySubmissionKey("key-2")).isEmpty();
    assertThat(lastNumber()).isEqualTo(new OrderNumber(1));
  }

  @Test
  @DisplayName("受け付けたばかりの受注は、状態が accepted で、出荷日は届け日の前日、空の任意の欄は入れない")
  void writesPlannedColumns() {
    Order order = order(1, "key-1", "", "", SPRING);
    unit.executeWithoutResult(_ -> orders.add(order));

    Map<String, Object> row = client.sql("SELECT * FROM orders").query().singleRow();

    assertThat(row)
        .containsEntry("order_number", "A-0001")
        .containsEntry("channel", "web")
        .containsEntry("status", "accepted")
        .containsEntry("cancelled_at", null)
        .containsEntry("message", null)
        .containsEntry("customer_email", null);
    assertThat(row.get("shipping_date")).hasToString("2026-12-21");
    assertThat(orders.findBySubmissionKey("key-1")).contains(order);
  }

  @Test
  @DisplayName("欄の上限を足すまでは、1 回に届く量いっぱいの文字も受け取れる（SD4）")
  void keepsLongText() {
    Order order = order(1, "key-1", "長".repeat(100 * 1024), "", SPRING);

    unit.executeWithoutResult(_ -> orders.add(order));

    assertThat(orders.findBySubmissionKey("key-1")).contains(order);
  }

  @Test
  @DisplayName("途中で失敗したら、受注も番号も残らない（BR4.6、NFR3.1）")
  void leavesNothingWhenFailed() {
    OfferedBouquet broken =
        new OfferedBouquet("b-spring", "春のバラの花束", 5500, List.of(GYPSOPHILA, ROSE, ROSE));

    assertThatThrownBy(
            () -> unit.executeWithoutResult(_ -> orders.add(order(1, "key-1", "", "", broken))))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThat(count("orders")).isZero();
    assertThat(count("required_material")).isZero();
    assertThat(lastNumber()).isEqualTo(new OrderNumber(0));
  }

  @Test
  @DisplayName("同じ値の受注も、同じ番号の受注も、2 件めは保存先が断る（RD2）")
  void refusesDuplicates() {
    unit.executeWithoutResult(_ -> orders.add(order(1, "key-1", "", "", SPRING)));

    for (Order duplicate :
        List.of(order(2, "key-1", "", "", SPRING), order(1, "key-2", "", "", SPRING))) {
      assertThatThrownBy(() -> unit.executeWithoutResult(_ -> orders.add(duplicate)))
          .isInstanceOf(DuplicateKeyException.class);
    }
    assertThat(count("orders")).isEqualTo(1);
  }

  @Test
  @DisplayName("同じ値を同時に 2 回送っても、受注は 1 件で、どちらも同じ番号を受け取る（BR4.1、NFR3.4）")
  void keepsOneOrderForSameKey() throws Exception {
    for (int time = 1; time <= 20; time++) {
      String key = "key-" + time;

      List<OrderNumber> numbers = placeTogether(key, key);

      assertThat(numbers).containsOnly(new OrderNumber(time));
      assertThat(count("orders")).isEqualTo(time);
    }
  }

  @Test
  @DisplayName("5 人が同時に確定しても、番号は重ならず、飛ばない（BR4.4、NFR2.2）")
  void givesDistinctNumbers() throws Exception {
    for (int time = 0; time < 5; time++) {
      int before = 5 * time;
      String group = "key-" + time + "-";

      List<OrderNumber> numbers =
          placeTogether(group + "a", group + "b", group + "c", group + "d", group + "e");

      assertThat(numbers)
          .extracting(OrderNumber::value)
          .containsExactlyInAnyOrder(before + 1, before + 2, before + 3, before + 4, before + 5);
    }
    assertThat(count("orders")).isEqualTo(25);
  }

  @Test
  @DisplayName("番号の行が空かなければ、3 秒で待つのをやめて故障にする（RD2）")
  void stopsWaitingForNumber() throws Exception {
    try (ExecutorService other = Executors.newSingleThreadExecutor()) {
      unit.executeWithoutResult(_ -> {
        orders.lockLastNumber();
        Instant start = Instant.now();
        Future<OrderNumber> waiting =
            other.submit(() -> unit.execute(_ -> orders.lockLastNumber()));
        assertThatThrownBy(waiting::get).hasCauseInstanceOf(QueryTimeoutException.class);
        assertThat(Duration.between(start, Instant.now()))
            .isBetween(Duration.ofSeconds(2), Duration.ofSeconds(5));
      });
    }
  }

  @Test
  @DisplayName("決めた日から先に出荷する受注だけを、出荷日、受注日時、受注番号の順に読む。9999 の次の番号も、数の順に並べる（BR5.1）")
  void listsOrdersByShippingDate() {
    addShipping(1, "2026-12-20", "2026-12-18T10:00:00+09:00");
    addShipping(2, "2026-12-19", "2026-12-18T11:00:00+09:00");
    addShipping(3, "2026-12-18", "2026-12-15T11:00:00+09:00");
    addShipping(10_000, "2026-12-19", "2026-12-17T11:00:00+09:00");
    addShipping(9_999, "2026-12-19", "2026-12-17T11:00:00+09:00");
    addShipping(4, "2027-01-02", "2026-12-17T11:00:00+09:00");

    List<ListedOrder> found = orders.findPage(upcomingOn("2026-12-19"));

    assertThat(found)
        .extracting(order -> order.number().text())
        .containsExactly("A-9999", "A-10000", "A-0002", "A-0001", "A-0004");
    assertThat(found.get(2))
        .isEqualTo(
            new ListedOrder(
                new OrderNumber(2),
                OffsetDateTime.parse("2026-12-18T11:00:00+09:00"),
                "春のバラの花束",
                LocalDate.parse("2026-12-19"),
                LocalDate.parse("2026-12-20"),
                "見本 一郎",
                "web",
                "accepted"));
    assertThat(found.toString()).doesNotContain("見本");
  }

  @Test
  @DisplayName("取り消した受注も一覧に残し、状態で見分けられるようにする（CT5）")
  void listsCancelledOrders() {
    addShipping(1, "2026-12-20", "2026-12-18T10:00:00+09:00");
    cancel("A-0001");

    assertThat(orders.findPage(upcomingOn("2026-12-19")))
        .extracting(ListedOrder::status)
        .containsExactly("cancelled");
  }

  @Test
  @DisplayName("出庫予定は、両端の日を含めて、花材と出荷日ごとに 1 つに足し合わせる。取り消した受注は除く（BR5.2、CT6）")
  void sumsDemand() {
    addShipping(1, "2026-12-18", "2026-12-15T10:00:00+09:00");
    addShipping(2, "2026-12-19", "2026-12-15T10:00:00+09:00");
    addShipping(3, "2026-12-21", "2026-12-15T10:00:00+09:00");
    addShipping(4, "2026-12-21", "2026-12-16T10:00:00+09:00");
    addShipping(5, "2026-12-22", "2026-12-15T10:00:00+09:00");
    addShipping(6, "2026-12-20", "2026-12-15T10:00:00+09:00");
    addShipping(7, "2026-12-21", "2026-12-15T10:00:00+09:00");
    cancel("A-0006");
    cancel("A-0007");

    List<MaterialDemand> demand =
        orders.sumDemand(LocalDate.parse("2026-12-19"), LocalDate.parse("2026-12-21"));

    assertThat(demand)
        .containsExactlyInAnyOrder(
            new MaterialDemand("m-rose", LocalDate.parse("2026-12-19"), 5),
            new MaterialDemand("m-gypsophila", LocalDate.parse("2026-12-19"), 3),
            new MaterialDemand("m-rose", LocalDate.parse("2026-12-21"), 10),
            new MaterialDemand("m-gypsophila", LocalDate.parse("2026-12-21"), 6));
  }

  /** 取り消した日時。秒に切り捨てた値（12/20 15:30:12）。 */
  private static final OffsetDateTime CANCELLED_AT =
      OffsetDateTime.parse("2026-12-20T15:30:12+09:00");

  @Test
  @Tag("u9")
  @DisplayName(
      "受け付けた受注で出荷日が今日より後なら、1 を返し、状態を cancelled に、取り消した日時を時差付きで入れる。ほかの列は変わらない（BR43.2、BR43.4）")
  void cancelsAcceptedOrder() {
    addShipping(1, "2026-12-21", "2026-12-18T10:00:00+09:00");
    Map<String, Object> before = orderRow("A-0001");
    List<Map<String, Object>> materialsBefore = materialRows("A-0001");

    int cancelled =
        unit.execute(_ -> orders.cancel(new OrderNumber(1), date("2026-12-20"), CANCELLED_AT));

    assertThat(cancelled).isEqualTo(1);
    Map<String, Object> after = orderRow("A-0001");
    assertThat(after.get("status")).isEqualTo("cancelled");
    assertThat(cancelledAt("A-0001")).isEqualTo(CANCELLED_AT);
    after.remove("status");
    after.remove("cancelled_at");
    before.remove("status");
    before.remove("cancelled_at");
    assertThat(after).isEqualTo(before);
    assertThat(materialRows("A-0001")).isEqualTo(materialsBefore);
  }

  @Test
  @Tag("u9")
  @DisplayName("取り消した受注、出荷日が今日の受注、出荷日を過ぎた受注、ない受注番号では 0 を返し、どの行も変わらない（BR43.2、RD65）")
  void refusesOrdersThatCannotBeCancelled() {
    addShipping(1, "2026-12-20", "2026-12-18T10:00:00+09:00");
    addShipping(2, "2026-12-19", "2026-12-18T10:00:00+09:00");
    addShipping(3, "2026-12-21", "2026-12-18T10:00:00+09:00");
    unit.execute(_ -> orders.cancel(new OrderNumber(3), date("2026-12-20"), CANCELLED_AT));
    List<Map<String, Object>> before = allOrderRows();

    LocalDate today = date("2026-12-20");
    OffsetDateTime later = CANCELLED_AT.plusHours(1);
    for (int number : new int[] {1, 2, 3, 9}) {
      Integer cancelled = unit.execute(_ -> orders.cancel(new OrderNumber(number), today, later));
      assertThat(cancelled).as("A-%04d", number).isZero();
    }

    assertThat(allOrderRows()).isEqualTo(before);
    assertThat(cancelledAt("A-0003")).isEqualTo(CANCELLED_AT);
  }

  @Test
  @Tag("u9")
  @DisplayName("状態の読み直しは、状態と出荷日だけを返し、ない受注番号では空（LC27、PD38）")
  void findsStateOnly() {
    addShipping(1, "2026-12-21", "2026-12-18T10:00:00+09:00");
    addShipping(2, "2026-12-22", "2026-12-18T10:00:00+09:00");
    unit.execute(_ -> orders.cancel(new OrderNumber(2), date("2026-12-20"), CANCELLED_AT));

    assertThat(orders.findState(new OrderNumber(1)))
        .contains(new OrderState("accepted", date("2026-12-21")));
    assertThat(orders.findState(new OrderNumber(2)))
        .contains(new OrderState("cancelled", date("2026-12-22")));
    assertThat(orders.findState(new OrderNumber(9))).isEmpty();
  }

  @Test
  @Tag("u9")
  @DisplayName("受注 1 件を読むと、取り消した受注には取り消した日時が、受け付けた受注には空が入る（LC27）")
  void findsCancelledAt() {
    addShipping(1, "2026-12-21", "2026-12-18T10:00:00+09:00");
    addShipping(2, "2026-12-22", "2026-12-18T10:00:00+09:00");
    unit.execute(_ -> orders.cancel(new OrderNumber(2), date("2026-12-20"), CANCELLED_AT));

    assertThat(orders.find(new OrderNumber(1)).orElseThrow().cancelledAt()).isEmpty();
    FoundOrder cancelled = orders.find(new OrderNumber(2)).orElseThrow();
    assertThat(cancelled.status()).isEqualTo("cancelled");
    assertThat(cancelled.cancelledAt()).contains(CANCELLED_AT);
  }

  private static LocalDate date(String text) {
    return LocalDate.parse(text);
  }

  private Map<String, Object> orderRow(String orderNumber) {
    Map<String, Object> row = new LinkedCaseInsensitiveMap<>();
    row.putAll(
        client
            .sql("SELECT * FROM orders WHERE order_number = :orderNumber")
            .param("orderNumber", orderNumber)
            .query()
            .singleRow());
    return row;
  }

  private List<Map<String, Object>> allOrderRows() {
    return client.sql("SELECT * FROM orders ORDER BY order_number").query().listOfRows();
  }

  private List<Map<String, Object>> materialRows(String orderNumber) {
    return client
        .sql(
            "SELECT * FROM required_material WHERE order_number = :orderNumber ORDER BY material_id")
        .param("orderNumber", orderNumber)
        .query()
        .listOfRows();
  }

  private OffsetDateTime cancelledAt(String orderNumber) {
    return client
        .sql("SELECT cancelled_at FROM orders WHERE order_number = :orderNumber")
        .param("orderNumber", orderNumber)
        .query(OffsetDateTime.class)
        .single();
  }

  private void addShipping(int number, String shippingDate, String orderedAt) {
    Order order =
        new Order(
            new OrderNumber(number),
            "key-" + number,
            "web",
            OffsetDateTime.parse(orderedAt),
            LocalDate.parse(shippingDate).plusDays(1),
            SPRING,
            new Recipient("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new Customer("見本 花子", "000-0000-0001", ""));
    unit.executeWithoutResult(_ -> orders.add(order));
  }

  /** 決めた日を今日として、今日以降のすべての受注を探す条件。 */
  private static OrderSearch upcomingOn(String today) {
    return OrderSearch.upcoming(
        LocalDate.parse(today).atTime(9, 40).atOffset(ZoneOffset.ofHours(9)),
        Optional.empty(),
        Optional.empty(),
        OptionalInt.empty());
  }

  /** 取り消しの操作はまだないので、保存した状態だけを変える。 */
  private void cancel(String orderNumber) {
    client
        .sql("UPDATE orders SET status = 'cancelled' WHERE order_number = :orderNumber")
        .param("orderNumber", orderNumber)
        .update();
  }

  /** 確定の手順のとおりに、番号の行を押さえてから探し、なければ足す。 */
  private OrderNumber place(String submissionKey) {
    OrderNumber last = orders.lockLastNumber();
    return orders
        .findBySubmissionKey(submissionKey)
        .map(Order::number)
        .orElseGet(() -> {
          Order order = order(last.next().value(), submissionKey, "", "", SPRING);
          orders.add(order);
          return order.number();
        });
  }

  private List<OrderNumber> placeTogether(String... submissionKeys) throws Exception {
    CyclicBarrier start = new CyclicBarrier(submissionKeys.length);
    List<Callable<OrderNumber>> people = new ArrayList<>();
    for (String submissionKey : submissionKeys) {
      people.add(() -> {
        start.await();
        return unit.execute(_ -> place(submissionKey));
      });
    }
    List<OrderNumber> numbers = new ArrayList<>();
    try (ExecutorService threads = Executors.newFixedThreadPool(submissionKeys.length)) {
      for (Future<OrderNumber> number : threads.invokeAll(people)) {
        numbers.add(number.get());
      }
    }
    return numbers;
  }

  private static Order order(
      int number, String submissionKey, String message, String email, OfferedBouquet bouquet) {
    return new Order(
        new OrderNumber(number),
        submissionKey,
        "web",
        OffsetDateTime.parse("2026-12-19T09:40:00+09:00"),
        LocalDate.parse("2026-12-22"),
        bouquet,
        new Recipient("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
        message,
        new Customer("見本 花子", "000-0000-0001", email));
  }

  private OrderNumber lastNumber() {
    return unit.execute(_ -> orders.lockLastNumber());
  }

  private long count(String table) {
    return client.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
  }

  private void reopen() {
    dataSource = DatabaseFile.dataSource(varDir);
    client = JdbcClient.create(dataSource);
    orders = new JdbcOrderRepository(client);
    unit = new TransactionTemplate(new JdbcTransactionManager(dataSource));
  }
}
