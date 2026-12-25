package com.example.bouquet.inventory.infrastructure;

import com.example.bouquet.inventory.domain.ArrivalPlan;
import com.example.bouquet.inventory.domain.ArrivalPlanRepository;
import com.example.bouquet.inventory.domain.PlannedArrival;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 入荷予定を H2 の表に保存する。 */
@Repository
public class JdbcArrivalPlanRepository implements ArrivalPlanRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcArrivalPlanRepository(JdbcClient client) {
    this.client = client;
  }

  /** 版の番号と行が別の時点のものにならないように、1 回で読む（RD12）。 */
  @Override
  public Optional<ArrivalPlan> find(String materialId) {
    return client
        .sql(
            """
            SELECT p.material_id, p.changed_at, p.version, a.arrival_id, a.expected_on, a.quantity
              FROM arrival_plan p
              LEFT JOIN planned_arrival a ON a.material_id = p.material_id
             WHERE p.material_id = :materialId
             ORDER BY a.added_order
            """)
        .param("materialId", materialId)
        .query(JdbcArrivalPlanRepository::toPlans)
        .stream()
        .findFirst();
  }

  @Override
  public List<ArrivalPlan> findAll() {
    return client
        .sql(
            """
            SELECT p.material_id, p.changed_at, p.version, a.arrival_id, a.expected_on, a.quantity
              FROM arrival_plan p
              LEFT JOIN planned_arrival a ON a.material_id = p.material_id
             ORDER BY a.added_order
            """)
        .query(JdbcArrivalPlanRepository::toPlans);
  }

  /** 待つのは約 1 秒まで。つなぎの決まりの 3 秒を待つと、画面が待つ 10 秒に近づくため（RD9）。 */
  @Override
  public Optional<ArrivalPlan> findForUpdate(String materialId) {
    client
        .sql("SELECT version FROM arrival_plan WHERE material_id = :materialId FOR UPDATE WAIT 1")
        .param("materialId", materialId)
        .query(Integer.class)
        .optional();
    return find(materialId);
  }

  /** 予定ごとの行を、花材ごとの入荷予定にまとめる。 */
  private static List<ArrivalPlan> toPlans(ResultSet rows) throws SQLException {
    Map<String, ArrivalPlan> plans = new LinkedHashMap<>();
    while (rows.next()) {
      plans.merge(
          rows.getString("material_id"), toPlan(rows), JdbcArrivalPlanRepository::joinArrivals);
    }
    return List.copyOf(plans.values());
  }

  /** 1 つの行から読む。予定が 1 つもなければ、予定の番号が空になる。 */
  private static ArrivalPlan toPlan(ResultSet row) throws SQLException {
    String arrivalId = row.getString("arrival_id");
    return new ArrivalPlan(
        row.getString("material_id"),
        arrivalId == null
            ? List.of()
            : List.of(
                new PlannedArrival(
                    arrivalId,
                    row.getObject("expected_on", LocalDate.class),
                    row.getInt("quantity"))),
        row.getObject("changed_at", OffsetDateTime.class),
        row.getInt("version"));
  }

  private static ArrivalPlan joinArrivals(ArrivalPlan first, ArrivalPlan next) {
    return new ArrivalPlan(
        first.materialId(),
        Stream.concat(first.arrivals().stream(), next.arrivals().stream()).toList(),
        first.changedAt(),
        first.version());
  }

  @Override
  public boolean replace(ArrivalPlan next) {
    boolean replaced = next.version() == 1 ? addFirst(next) : updatePrevious(next);
    if (replaced) {
      replaceArrivals(next);
    }
    return replaced;
  }

  @Override
  public void remove(String materialId) {
    client
        .sql("DELETE FROM planned_arrival WHERE material_id = :materialId")
        .param("materialId", materialId)
        .update();
    client
        .sql("DELETE FROM arrival_plan WHERE material_id = :materialId")
        .param("materialId", materialId)
        .update();
  }

  /** 初めての記録を足す。ほかの人が先に足していれば、重なりの誤りになる。 */
  private boolean addFirst(ArrivalPlan first) {
    try {
      client
          .sql(
              """
              INSERT INTO arrival_plan (material_id, changed_at, version)
              VALUES (:materialId, :changedAt, :version)
              """)
          .param("materialId", first.materialId())
          .param("changedAt", first.changedAt())
          .param("version", first.version())
          .update();
      return true;
    } catch (DuplicateKeyException alreadyAdded) {
      return false;
    }
  }

  /** 1 つ前の版のときだけ書き換える。ほかの人が先に変えていれば、合う行がない。 */
  private boolean updatePrevious(ArrivalPlan next) {
    return client
            .sql(
                """
                UPDATE arrival_plan
                   SET changed_at = :changedAt, version = :version
                 WHERE material_id = :materialId AND version = :previousVersion
                """)
            .param("changedAt", next.changedAt())
            .param("version", next.version())
            .param("materialId", next.materialId())
            .param("previousVersion", next.version() - 1)
            .update()
        == 1;
  }

  /** なくなった行を消し、残る行を直し、新しい行を足す。 */
  private void replaceArrivals(ArrivalPlan next) {
    Set<String> kept =
        next.arrivals().stream().map(PlannedArrival::arrivalId).collect(Collectors.toSet());
    Set<String> saved = savedIds(next.materialId());
    saved.stream().filter(arrivalId -> !kept.contains(arrivalId)).forEach(this::delete);
    for (PlannedArrival arrival : next.arrivals()) {
      if (saved.contains(arrival.arrivalId())) {
        update(arrival);
      } else {
        add(next.materialId(), arrival);
      }
    }
  }

  private Set<String> savedIds(String materialId) {
    return client
        .sql("SELECT arrival_id FROM planned_arrival WHERE material_id = :materialId")
        .param("materialId", materialId)
        .query(String.class)
        .set();
  }

  private void delete(String arrivalId) {
    client
        .sql("DELETE FROM planned_arrival WHERE arrival_id = :arrivalId")
        .param("arrivalId", arrivalId)
        .update();
  }

  private void update(PlannedArrival arrival) {
    client
        .sql(
            """
            UPDATE planned_arrival
               SET expected_on = :expectedOn, quantity = :quantity
             WHERE arrival_id = :arrivalId
            """)
        .param("expectedOn", arrival.expectedOn())
        .param("quantity", arrival.quantity())
        .param("arrivalId", arrival.arrivalId())
        .update();
  }

  private void add(String materialId, PlannedArrival arrival) {
    client
        .sql(
            """
            INSERT INTO planned_arrival (arrival_id, material_id, expected_on, quantity)
            VALUES (:arrivalId, :materialId, :expectedOn, :quantity)
            """)
        .param("arrivalId", arrival.arrivalId())
        .param("materialId", materialId)
        .param("expectedOn", arrival.expectedOn())
        .param("quantity", arrival.quantity())
        .update();
  }
}
