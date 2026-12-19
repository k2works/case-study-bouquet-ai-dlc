package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("1 回の操作で、時計を 1 回だけ読む（BR9.3）")
class ClockReadingTest extends EntryTestApp {

  private EntryClient client;

  @BeforeEach
  void logIn(TestInfo test) {
    String name = "clock-" + Integer.toHexString(test.getDisplayName().hashCode());
    client = newClient();
    client.login(name, registerStaff(name));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/staff/orders", "/staff/projection", "/staff/stock", "/staff/materials"})
  @DisplayName("スタッフ用の画面を開く")
  void opensStaffScreen(String address) {
    registerMaterial("時計の花材 " + address);

    assertThat(readsDuring(() -> client.get(address), 200)).isEqualTo(1);
  }

  @Test
  @Tag("u2")
  @DisplayName("在庫を保存する")
  void savesStock() {
    String materialId = registerMaterial("時計の保存の花材");
    String csrf = client.csrf("/staff/stock");

    assertThat(
            readsDuring(
                () ->
                    client.post(
                        "/staff/stock",
                        Map.of(
                            "_csrf", csrf,
                            "materialId", materialId,
                            "version", "0",
                            "arrivedOn", "2026-12-01",
                            "quantity", "3")),
                200))
        .isEqualTo(1);
  }

  private static int readsDuring(Supplier<HttpResponse<String>> operation, int expectedStatus) {
    int before = CLOCK_READS.get();
    assertThat(operation.get().statusCode()).isEqualTo(expectedStatus);
    return CLOCK_READS.get() - before;
  }
}
