package bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("操作する人（K1。U5 が customer を足した）")
class ActorTest {

  @Test
  @DisplayName("得意先の操作する人は、種類が CUSTOMER で、担当者でも管理者でもない")
  void customerIsNotStaff() {
    var customer = Actor.customer("0123456789abcdef0123456789abcdef");

    assertThat(customer.kind()).isEqualTo(Actor.Kind.CUSTOMER);
    assertThat(customer.id()).isEqualTo("0123456789abcdef0123456789abcdef");
    assertThat(customer.isStaff()).isFalse();
    assertThat(customer.isAdmin()).isFalse();
  }

  @Test
  @DisplayName("担当者と命令の作り方は変わらない")
  void staffAndSystemUnchanged() {
    assertThat(Actor.staff("sato", true).isStaff()).isTrue();
    assertThat(Actor.staff("sato", true).isAdmin()).isTrue();
    assertThat(Actor.system("check-data").kind()).isEqualTo(Actor.Kind.SYSTEM);
    assertThat(Actor.system("check-data").isStaff()).isFalse();
  }
}
