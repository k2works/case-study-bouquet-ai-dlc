package bouquet.demo;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** デモ起動のときだけ、画面に架空の担当者のログインの値を渡す。業務用ログインの画面が、初めの入力に使う。 */
@ControllerAdvice
@Profile("demo")
@ConditionalOnWebApplication
class DemoLoginAdvice {
  private final DemoLogin login;

  DemoLoginAdvice(DemoLogin login) {
    this.login = login;
  }

  @ModelAttribute("demoLogin")
  DemoLogin demoLogin() {
    return login;
  }
}
