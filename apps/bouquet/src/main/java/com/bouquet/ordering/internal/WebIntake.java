package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.CustomerContacts;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.shared.Result;

/** WEB の注文の入口です。注文した人の情報は、会員の情報から写します（BR4.5）。 */
final class WebIntake implements OrderIntake {

  private final CustomerContacts customerContacts;

  WebIntake(CustomerContacts customerContacts) {
    this.customerContacts = customerContacts;
  }

  @Override
  public OrderChannel channel() {
    return OrderChannel.WEB;
  }

  @Override
  public Result<Checked> check(OrderEntry entry) {
    return OrderInputCheck.draft(entry).map(draft -> new Checked(draft, null));
  }

  @Override
  public Result<Orderer> ordererOf(Operator operator, Checked checked) {
    return customerContacts
        .contactOf(operator)
        .map(contact -> new Orderer(contact.name(), contact.phone()));
  }

  @Override
  public Long customerIdOf(Operator operator) {
    return operator.id();
  }

  /** 本人の WEB の受注だけを返します。 */
  @Override
  public boolean mayReplay(OrderWrites.SubmittedOrder existing, Operator operator) {
    return OrderReads.isOwn(existing.customerId(), existing.channel(), operator);
  }
}
