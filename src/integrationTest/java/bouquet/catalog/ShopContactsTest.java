package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.FieldError;
import bouquet.shared.Refusal;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("店の連絡先（US1.6、BR10）")
class ShopContactsTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final Actor ITO = Actor.staff("ito", false);
  private static final ShopContactInput INPUT = new ShopContactInput("03-0000-0000", "10:00〜18:00");

  private static JdbcClient owner;
  private static TestApp app;
  private static ShopContacts contacts;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-06T00:20:00Z"));
    contacts = app.get(ShopContacts.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    Fixtures.clearBusinessData(owner);
  }

  @Test
  @DisplayName("まだなければ空で、登録するとすぐに読め、電話番号の値を除いて記録に残る")
  void registersFirstContact() {
    assertThat(contacts.getShopContact()).isEmpty();

    var saved = contacts.save(SATO, null, INPUT).value();

    assertThat(saved.isChanged()).isTrue();
    assertThat(contacts.getShopContact()).contains(saved.value());
    assertThat(saved.value().version()).isEqualTo(1);
    assertThat(LoggedOperation.readAll(owner))
        .containsExactly(
            new LoggedOperation(
                "staff", "sato", "shop-contact.saved", "shop", "店の連絡先を登録した（受付時間: 10:00〜18:00）"));
  }

  @Test
  @DisplayName("変えると版が進む。電話番号は変えたことだけ、受付時間は前と後の値を残す。同じ値なら何もしない")
  void changesContact() {
    contacts.save(SATO, null, INPUT).value();

    var changed = contacts.save(ITO, 1, new ShopContactInput("0120-000-000", "9:00〜17:00")).value();
    var same = contacts.save(SATO, 2, new ShopContactInput("0120-000-000", "9:00〜17:00")).value();

    assertThat(changed.value().version()).isEqualTo(2);
    assertThat(changed.value().updatedBy()).isEqualTo("ito");
    assertThat(same.isChanged()).isFalse();
    assertThat(LoggedOperation.readAll(owner))
        .hasSize(2)
        .last()
        .extracting(LoggedOperation::content)
        .isEqualTo("店の連絡先を変えた（受付時間: 10:00〜18:00 → 9:00〜17:00、電話番号を変えた）");
  }

  @Test
  @DisplayName("先に変えられていたら、変えた人と今の値を返して断る")
  void refusesOldVersion() {
    contacts.save(SATO, null, INPUT).value();
    var second = contacts.save(ITO, 1, new ShopContactInput("0312345678", "終日")).value().value();

    for (var version : new Integer[] {1, null}) {
      var refusal = contacts.save(SATO, version, INPUT).refusal();
      assertThat(refusal.reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
      assertThat(refusal.details()).isEqualTo(new Conflict("ito", second.updatedAt(), second));
    }
  }

  @Test
  @DisplayName("入力の誤りはまとめて返す")
  void checksInput() {
    assertThat(contacts.save(SATO, null, new ShopContactInput("03", "")).refusal().fieldErrors())
        .extracting(FieldError::field)
        .containsExactly("phoneNumber", "receptionHours");
    assertThat(contacts.getShopContact()).isEmpty();
  }

  @Test
  @DisplayName("記録を残せなければ、登録も変更も行わない（NFR7.3）")
  void changesNothingWithoutEntry() {
    owner.sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
    try {
      assertThatThrownBy(() -> contacts.save(SATO, null, INPUT))
          .isInstanceOf(DataAccessException.class);
      assertThat(contacts.getShopContact()).isEmpty();

      owner.sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
      var saved = contacts.save(SATO, null, INPUT).value().value();
      owner.sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
      assertThatThrownBy(() -> contacts.save(ITO, 1, new ShopContactInput("0312345678", "終日")))
          .isInstanceOf(DataAccessException.class);
      assertThat(contacts.getShopContact()).contains(saved);
    } finally {
      owner.sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
    }
  }

  @Test
  @DisplayName("2 人が同時に初めて登録しても 1 件だけで、もう 1 人は先に変えられたとして断る")
  void registersOnce() {
    for (var i = 0; i < 20; i++) {
      Fixtures.clearBusinessData(owner);
      var results = Together.run(2, n -> contacts.save(SATO, null, INPUT).isDone());

      assertThat(results).containsExactlyInAnyOrder(true, false);
      assertThat(LoggedOperation.readAll(owner)).hasSize(1);
    }
  }
}
