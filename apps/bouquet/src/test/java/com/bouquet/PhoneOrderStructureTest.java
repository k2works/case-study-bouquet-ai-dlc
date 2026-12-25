package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** U8 は、新しい表を足さない（V8 を作らない）ことと、受注の表が電話の受付を持てることを確かめます（NFR11.x、BR38）。 */
@Tag("u8")
class PhoneOrderStructureTest extends DatabaseTest {

  @Test
  void データベースの移行は_V7_までで_U8_は足していない() throws Exception {
    try (Stream<Path> files = Files.list(Path.of("src/main/resources/db/migration"))) {
      assertThat(files.map(path -> path.getFileName().toString()))
          .noneMatch(name -> name.startsWith("V8"))
          .anyMatch(name -> name.startsWith("V7"));
    }
  }

  @Test
  void 受注の表は_電話の受付で得意先の番号が空の行を持てる() {
    assertThat(
            jdbc.queryForObject(
                "select pg_get_constraintdef(oid) from pg_constraint"
                    + " where conname = 'customer_order_customer_by_channel'",
                String.class))
        .contains("WEB", "customer_id IS NOT NULL");
  }
}
