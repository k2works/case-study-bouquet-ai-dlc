package com.example.bouquet.ordering.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.domain.OrderInputRules;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("入力の決まりを渡す（getInputRules）")
class InputRulesTest {

  /** 保存先も商品の窓口も持たない。読めば落ちるので、読まないことが分かる。 */
  private final Ordering ordering = new Ordering(null, null);

  @Test
  @DisplayName("FieldRule を CT4 の 8 つの欄の順に並べ、必須、上限の文字数と符号の数、形の名前、改行を受け付けるかを渡す（CT4、BR28.1）")
  void listsRulesInFieldOrder() {
    assertThat(ordering.getInputRules().fields())
        .containsExactly(
            new FieldRule(
                "deliveryDate", true, OptionalInt.empty(), OptionalInt.empty(), "none", false),
            rule("recipient.name", true, 50, 200, "none", false),
            rule("recipient.address", true, 200, 800, "none", true),
            rule("recipient.phone", true, 20, 20, "phone", false),
            rule("message", false, 200, 800, "none", true),
            rule("customer.name", true, 50, 200, "none", false),
            rule("customer.phone", true, 20, 20, "phone", false),
            rule("customer.email", false, 254, 1016, "email", false));
  }

  @Test
  @DisplayName("phone の決まりは、数字の数が 10 と 11、全体の長さが 20（CT4、BR23.2）")
  void givesPhoneRule() {
    assertThat(ordering.getInputRules().phone()).isEqualTo(new PhoneRule(List.of(10, 11), 20));
  }

  @Test
  @DisplayName("渡す値は、受け取る側が確かめに使う OrderInputRules の値と同じ（SD23、PD18）")
  void copiesTheRulesOrderingUses() {
    assertThat(ordering.getInputRules().fields())
        .containsExactlyElementsOf(
            OrderInputRules.rules().stream()
                .map(rule ->
                    new FieldRule(
                        rule.field(),
                        rule.required(),
                        rule.maxLength(),
                        rule.maxCodePoints(),
                        rule.format().name().toLowerCase(Locale.ROOT),
                        rule.multiline()))
                .toList());
    assertThat(ordering.getInputRules().phone())
        .isEqualTo(new PhoneRule(OrderInputRules.PHONE_DIGITS, OrderInputRules.PHONE_MAX_LENGTH));
  }

  @Test
  @DisplayName("2 回呼んでも同じ答えで、保存先と商品の窓口を読まない（CT4、PD18）")
  void answersTheSameWithoutStorage() {
    assertThat(ordering.getInputRules()).isSameAs(ordering.getInputRules());
  }

  private static FieldRule rule(
      String field,
      boolean required,
      int maxLength,
      int maxCodePoints,
      String format,
      boolean multiline) {
    return new FieldRule(
        field,
        required,
        OptionalInt.of(maxLength),
        OptionalInt.of(maxCodePoints),
        format,
        multiline);
  }
}
