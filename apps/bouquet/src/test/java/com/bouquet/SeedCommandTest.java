package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestPostgres;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.Environment;

/** 初期データを入れる操作（seedStaff）と同じように、画面を出さずに起動して確かめます（BR7.1）。 */
@Tag("u1")
class SeedCommandTest extends DatabaseTest {

  @Autowired private Environment environment;

  @Test
  void 画面を出さずに起動して_スタッフ_4_人を作り_2_回目は増えない() {
    seed();
    assertThat(countOf("accounts.staff_member")).isEqualTo(4);

    seed();
    assertThat(countOf("accounts.staff_member")).isEqualTo(4);
  }

  private void seed() {
    Map<String, Object> settings = new TreeMap<>();
    for (String name : new String[] {"url", "username", "password"}) {
      settings.put(
          "spring.datasource." + name,
          environment.getRequiredProperty("spring.datasource." + name));
    }
    for (String role : new String[] {"ALL", "ORDER_CLERK", "PURCHASER", "FLORIST"}) {
      settings.put("BOUQUET_STAFF_" + role + "_PASSWORD", UUID.randomUUID().toString());
    }
    settings.put(TestPostgres.LOGIN_FAILURE_KEY_SETTING, TestPostgres.LOGIN_FAILURE_KEY);
    settings.put("bouquet.seed-staff", "true");
    // 引数で渡すと、失敗したときに値が記録に出ることがあるので、設定として渡します
    new SpringApplicationBuilder(BouquetApplication.class)
        .web(WebApplicationType.NONE)
        .profiles("test")
        .properties(settings)
        .run()
        .close();
  }
}
