package com.bouquet.tool;

import com.bouquet.ordering.parts.ErasureTarget;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.InputCheck;
import java.util.List;

/** 受注 1 件の個人情報を、対象（届け先、注文した人、両方）に応じて消します（BR34）。戻せません。標準入力は読みません。 */
@ToolBean
class EraseOrderOperation implements ToolOperation {

  private final PersonalDataErasure erasure;

  EraseOrderOperation(PersonalDataErasure erasure) {
    this.erasure = erasure;
  }

  @Override
  public String name() {
    return "eraseOrder";
  }

  @Override
  public List<String> parameters() {
    return List.of("order", "target");
  }

  @Override
  public Outcome execute(ToolArguments arguments, ToolInput input) {
    InputCheck check = new InputCheck();
    long order = check.id("order", arguments.value("order"));
    ErasureTarget target = Targets.required("target", arguments.value("target"), check);
    return Outcomes.unlessInvalid(
        check,
        () ->
            Outcomes.of(
                erasure.eraseOrder(order, target),
                number -> Outcome.done("order=" + number, "注文番号: " + number)));
  }
}
