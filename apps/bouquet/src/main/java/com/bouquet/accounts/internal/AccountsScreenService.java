package com.bouquet.accounts.internal;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Service;

/** 会員登録、ログイン、ログアウトの入口です（BR2.1〜BR2.5、BR8.1、BR9.1〜BR9.6、BR11.1）。 */
@Service
class AccountsScreenService implements AccountsScreen {

  private final Entrance entrance;
  private final RegistrationSteps registrationSteps;
  private final LoginSteps loginSteps;
  private final SessionGuard guard;
  private final LoginSessionStore sessions;

  AccountsScreenService(
      Entrance entrance,
      RegistrationSteps registrationSteps,
      LoginSteps loginSteps,
      SessionGuard guard,
      LoginSessionStore sessions) {
    this.entrance = entrance;
    this.registrationSteps = registrationSteps;
    this.loginSteps = loginSteps;
    this.guard = guard;
    this.sessions = sessions;
  }

  @Override
  public Result<LoginTicket> registerCustomer(
      SessionToken current, CustomerRegistration registration) {
    return entrance.runInSteps(
        "accounts.registerCustomer",
        steps -> registrationSteps.register(steps, current, registration),
        RegistrationSteps::refusalOfSameEmail);
  }

  @Override
  public Result<LoginTicket> loginCustomer(SessionToken current, Credentials credentials) {
    return entrance.runInSteps(
        "accounts.loginCustomer",
        steps -> loginSteps.login(steps, OperatorKind.CUSTOMER, current, credentials),
        Entrance::alwaysFault);
  }

  @Override
  public Result<LoginTicket> loginStaff(SessionToken current, Credentials credentials) {
    return entrance.runInSteps(
        "accounts.loginStaff",
        steps -> loginSteps.login(steps, OperatorKind.STAFF, current, credentials),
        Entrance::alwaysFault);
  }

  @Override
  public Result<OperatorView> currentOperator(SessionToken token) {
    return entrance.run(
        "accounts.currentOperator",
        () -> guard.read(token).map(state -> LoginOpener.viewOf(state.operator())));
  }

  @Override
  public Result<Void> logout(SessionToken token) {
    return entrance.run(
        "accounts.logout",
        () -> {
          if (token.isPresent()) {
            sessions.remove(SessionTokens.idOf(token));
          }
          return Result.ok(null);
        });
  }
}
