package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 画面から形の違う花材の番号を送っても、その文字が記録のファイルに出ないこと（NFR11.31、NFR8.16、OD18）。 */
@Tag("u8")
@DisplayName("花材の番号の記録の見張り")
class MaterialRecordsTest extends EntryTestApp {

  /** 記録に出てはならない、目印の文字。 */
  private static final String MARK = "mejirushi-material";

  private static final List<String> SENT =
      List.of(MARK, MARK + "\nop=fake kind=done", "見本 " + MARK, " " + MARK + " ");

  private EntryClient client;

  @BeforeEach
  void logIn() {
    client = newClient();
    String name = "material-records-" + UUID.randomUUID().toString().substring(0, 8);
    client.login(name, registerStaff(name));
  }

  @Test
  @DisplayName("S4 の在庫と入荷予定の保存、「入荷した」、S5 の変更と削除に形の違う番号を送っても、記録のファイルに目印がない")
  void keepsUnreadableMaterialIdsOutOfLog() {
    String removable = registerMaterial("記録を確かめて消す花材 " + UUID.randomUUID());
    int before = log().length();

    // 決まった形の番号の行が残ることで、この間の記録を読めていることを確かめる
    post("/staff/materials", "/staff/materials/remove", Map.of("materialId", removable));
    for (String sent : SENT) {
      post("/staff/stock", "/staff/stock", Map.of("materialId", sent));
      post("/staff/stock", "/staff/stock/arrivals", Map.of("materialId", sent));
      post("/staff/stock", "/staff/stock/arrivals/receive", Map.of("materialId", sent));
      post(
          "/staff/materials",
          "/staff/materials",
          Map.of("materialId", sent, "name", "変える花材", "shelfLifeDays", "5", "version", "1"));
      post("/staff/materials", "/staff/materials/remove", Map.of("materialId", sent));
    }

    assertThat(log().substring(before))
        .contains("op=removeMaterial kind=done material=" + removable)
        .doesNotContain(MARK);
  }

  /** 送って、操作の確かめと形の確かめで断られずに、画面まで届いたことを確かめる。 */
  private void post(String screen, String address, Map<String, String> fields) {
    String[] namesAndValues =
        fields.entrySet().stream()
            .flatMap(field -> Stream.of(field.getKey(), field.getValue()))
            .toArray(String[]::new);
    assertThat(client.submit(screen, address, namesAndValues).statusCode())
        .as(address)
        .isNotIn(400, 403, 500);
  }
}
