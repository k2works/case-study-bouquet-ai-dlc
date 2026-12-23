package bouquet.operationlog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.StaffMembers;
import bouquet.catalog.CatalogKind;
import bouquet.catalog.CatalogStatus;
import bouquet.catalog.ShopContactInput;
import bouquet.catalog.ShopContacts;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u2")
@DisplayName("U2 の操作の記録（BR12.5、AC2.4.4、NFR4.6）")
class RecordedOperationsTest {
  private static final Actor SATO = Actor.staff("sato", true);

  @Test
  @DisplayName("U2 のすべての操作が 1 件ずつ記録され、探せる。電話番号、氏名、パスワードの値は残らない")
  void recordsEveryOperation() {
    var database = TestDatabase.migrated();
    var owner = database.asOwner();
    Fixtures.staff(owner, "sato", "佐藤", true);
    Fixtures.item(owner, "BA001", 3);
    Fixtures.product(owner, "HT001", "BA001");
    Fixtures.supplier(owner, "S2", "青山生花");
    try (var app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-06T00:00:00Z"))) {
      var status = app.get(CatalogStatus.class);
      for (var kind : CatalogKind.values()) {
        var code =
            switch (kind) {
              case SUPPLIER -> "S2";
              case ITEM -> "BA001";
              case PRODUCT -> "HT001";
            };
        status.setActive(SATO, kind, code, 1, false).value();
        status.setActive(SATO, kind, code, 2, true).value();
      }
      status.delete(SATO, CatalogKind.PRODUCT, "HT001", 3).value();
      status.delete(SATO, CatalogKind.ITEM, "BA001", 3).value();
      status.delete(SATO, CatalogKind.SUPPLIER, "S2", 3).value();
      var contacts = app.get(ShopContacts.class);
      contacts.save(SATO, null, new ShopContactInput("03-9876-5432", "10:00〜18:00")).value();
      contacts.save(SATO, 1, new ShopContactInput("03-2345-6789", "10:00〜18:00")).value();
      var members = app.get(StaffMembers.class);
      var first = members.register(SATO, "suzuki", "鈴木 次郎", false).value();
      members.change(SATO, "suzuki", 1, "鈴木 三郎", false).value();
      members.stop(SATO, "suzuki", 2).value();
      var second = members.resume(SATO, "suzuki", 3).value();
      var third = members.issueTemporaryPassword(SATO, "suzuki", 5).value();

      var operations = LoggedOperation.readAll(owner);
      assertThat(operations)
          .extracting(LoggedOperation::operationKind)
          .containsExactly(
              "supplier.stopped",
              "supplier.resumed",
              "item.stopped",
              "item.resumed",
              "product.stopped",
              "product.resumed",
              "product.deleted",
              "item.deleted",
              "supplier.deleted",
              "shop-contact.saved",
              "shop-contact.saved",
              "staff.registered",
              "staff.changed",
              "staff.stopped",
              "staff.resumed",
              "temporary-password.issued");
      assertThat(operations.get(10).content()).isEqualTo("店の連絡先を変えた（電話番号を変えた）");

      var day = LocalDate.parse("2026-04-06");
      var found =
          app.get(OperationLog.class)
              .searchEntries(new EntrySearch(day, day, "sato", null, null), 0, 50);
      assertThat(found.total()).isEqualTo(16);
      var everything =
          owner
              .sql("SELECT operation_entry::text FROM operation_entry")
              .query()
              .listOfRows()
              .toString();
      assertThat(everything)
          .contains("花束 HT001", "花 BA001", "青山生花")
          .doesNotContain(
              "9876",
              "2345",
              "鈴木",
              "次郎",
              "三郎",
              "argon2",
              first.password().reveal(),
              second.password().reveal(),
              third.password().reveal());
    }
  }
}
