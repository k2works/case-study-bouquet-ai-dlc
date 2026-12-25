package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.Result;
import java.util.ArrayList;
import java.util.List;

/**
 * 電話注文の入口です。注文した人の情報は、画面で入れた値を使います（BR38.6）。
 *
 * <p>注文した人の氏名と電話番号だけを、ここで調べます。届け先、メッセージ、届け日、花束の検査は、WEB の注文と同じ {@link OrderInputCheck}
 * を通します（BR38.2、NFR5.46）。
 */
final class PhoneIntake implements OrderIntake {

  private final String ordererName;
  private final String ordererPhone;

  PhoneIntake(String ordererName, String ordererPhone) {
    this.ordererName = ordererName;
    this.ordererPhone = ordererPhone;
  }

  @Override
  public OrderChannel channel() {
    return OrderChannel.PHONE;
  }

  /** 注文した人の誤りを先に、続けて、そのほかの誤りを、すべて返します。 */
  @Override
  public Result<Checked> check(OrderEntry entry) {
    InputCheck check = new InputCheck();
    String name = check.text("orderer.name", ordererName, Limits.NAME_LENGTH);
    String phone = check.text("orderer.phone", ordererPhone, Limits.PHONE_LENGTH);
    Result<OrderDraft> draft = OrderInputCheck.draft(entry);
    if (draft instanceof Result.Ok<OrderDraft>(OrderDraft checked)) {
      return check.resultOf(() -> new Checked(checked, new Orderer(name, phone)));
    }
    List<FieldError> errors = new ArrayList<>(check.errors());
    errors.addAll(((Result.Refused<OrderDraft>) draft).errors());
    return Result.invalid(errors);
  }

  @Override
  public Result<Orderer> ordererOf(Operator operator, Checked checked) {
    return Result.ok(checked.typed());
  }

  /** 電話の受注は、会員の番号を持ちません（BR38.6）。 */
  @Override
  public Long customerIdOf(Operator operator) {
    return null;
  }

  /** 電話の受注なら、受注スタッフの誰にでも最初の注文番号を返します。WEB の受注は返しません（BR38.5）。 */
  @Override
  public boolean mayReplay(OrderWrites.SubmittedOrder existing, Operator operator) {
    return existing.channel() == OrderChannel.PHONE;
  }
}
