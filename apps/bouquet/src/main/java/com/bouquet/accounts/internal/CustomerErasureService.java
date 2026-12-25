package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.CustomerErasing;
import com.bouquet.shared.OperatorKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 会員の個人情報を消す、アカウント側の部分です（BR33.2）。取引は、呼ぶ側が張ります。 */
@Service
class CustomerErasureService implements CustomerErasing {

  private final AccountEdits edits;
  private final LoginFailures failures;
  private final LoginSessionStore sessions;

  CustomerErasureService(AccountEdits edits, LoginFailures failures, LoginSessionStore sessions) {
    this.edits = edits;
    this.failures = failures;
    this.sessions = sessions;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<Long> lock(String email) {
    String normalized = EmailAddress.normalize(email);
    if (EmailAddress.isErased(normalized)) {
      return Optional.empty();
    }
    return edits.lockByEmail(OperatorKind.CUSTOMER, normalized);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void erase(long customerId) {
    edits
        .customerById(customerId)
        .ifPresent(customer -> {
          edits.eraseCustomer(customerId);
          // 互いを待って止まらないように、いつも、失敗の記録、ログインの状態の順に触る
          failures.forget(OperatorKind.CUSTOMER, customer.email());
          sessions.removeAllOf(OperatorKind.CUSTOMER, customerId);
        });
  }

  @Override
  public List<String> remaining(long customerId) {
    String label = "会員 " + customerId;
    return edits
        .customerById(customerId)
        .map(customer ->
            remainingOf(label, customer, edits.hasSession(OperatorKind.CUSTOMER, customerId)))
        .orElseGet(() -> List.of(label + " がない"));
  }

  private static List<String> remainingOf(
      String label, AccountEdits.CustomerRow customer, boolean hasSession) {
    List<String> places = new ArrayList<>();
    if (!ErasedValues.TEXT.equals(customer.name())) {
      places.add(label + " の氏名");
    }
    if (!EmailAddress.isErased(customer.email())) {
      places.add(label + " のメールアドレス");
    }
    if (!ErasedValues.TEXT.equals(customer.phone())) {
      places.add(label + " の電話番号");
    }
    if (!ErasedValues.PASSWORD_HASH.equals(customer.passwordHash())) {
      places.add(label + " のパスワードの保存用の値");
    }
    if (hasSession) {
      places.add(label + " のログインの状態");
    }
    return places;
  }
}
