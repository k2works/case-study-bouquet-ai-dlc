package com.bouquet.tool;

import com.bouquet.ordering.parts.ErasureTarget;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 個人情報が消えたかを確かめます（BR35.1）。残っている場所と項目の名前だけを返し、値は返しません。何も変えません。標準入力は読みません。
 *
 * <p>会員の番号と注文番号は、どちらも省けますが、両方とも無いときは誤りです。
 */
@ToolBean
class CheckErasedOperation implements ToolOperation {

  private final PersonalDataErasure erasure;

  CheckErasedOperation(PersonalDataErasure erasure) {
    this.erasure = erasure;
  }

  @Override
  public String name() {
    return "checkErased";
  }

  @Override
  public List<String> parameters() {
    return List.of("customerId", "orders", "target");
  }

  @Override
  public Outcome execute(ToolArguments arguments, ToolInput input) {
    InputCheck check = new InputCheck();
    Long customerId =
        arguments.value("customerId").isBlank()
            ? null
            : check.id("customerId", arguments.value("customerId"));
    List<Long> orders = orderNumbers(arguments.value("orders"), check);
    Optional<ErasureTarget> target = Targets.optional("target", arguments.value("target"), check);
    if (customerId == null && orders.isEmpty() && check.errorCount() == 0) {
      check.reject("orders", FieldReason.EMPTY);
    }
    return Outcomes.unlessInvalid(
        check,
        () ->
            Outcomes.of(
                erasure.remaining(orders, customerId, target.orElse(null)),
                CheckErasedOperation::reported));
  }

  private static List<Long> orderNumbers(String text, InputCheck check) {
    List<Long> numbers = new ArrayList<>();
    if (text.isBlank()) {
      return numbers;
    }
    for (String part : text.split(",", -1)) {
      numbers.add(check.id("orders", part));
    }
    return numbers;
  }

  private static Outcome reported(List<String> places) {
    if (places.isEmpty()) {
      return Outcome.done("remaining=0", "残り: なし");
    }
    List<String> lines = places.stream().map(place -> "残っている: " + place).toList();
    return new Outcome.Done(lines, "remaining=" + places.size());
  }
}
