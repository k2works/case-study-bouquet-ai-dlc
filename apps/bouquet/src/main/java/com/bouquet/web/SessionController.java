package com.bouquet.web;

import com.bouquet.accounts.screen.SessionScreen;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 画面の JavaScript が、ログインの期限を読み、延ばすためのアドレスです。氏名や役割は返しません（security-design.md）。 */
@RestController
class SessionController {

  private final SessionScreen sessions;

  SessionController(SessionScreen sessions) {
    this.sessions = sessions;
  }

  /** 残りの秒の数と、今の CSRF の印です。期限は延ばしません（BR11.2）。 */
  @GetMapping("/session")
  ResponseEntity<Object> read(SessionToken token, CsrfToken csrf) {
    return answer(
        sessions
            .readExpiry(token)
            .map(expiry ->
                new Current(
                    expiry.secondsUntilWarning(), expiry.secondsUntilExpiry(), csrf.getToken())));
  }

  /** 本人が「ログインを延ばす」を押したときに、延ばします（BR10.4）。 */
  @PostMapping("/session/extend")
  ResponseEntity<Object> extend(SessionToken token) {
    return answer(
        sessions
            .extend(token)
            .map(
                expiry -> new Extended(expiry.secondsUntilWarning(), expiry.secondsUntilExpiry())));
  }

  private static ResponseEntity<Object> answer(Result<?> result) {
    return switch (result) {
      case Result.Ok<?>(Object value) ->
          ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(value);
      case Result.Refused<?> _ ->
          text(
              HttpStatus.UNAUTHORIZED,
              result.refusedFor(RefusalReason.SESSION_EXPIRED) ? "expired" : "none");
      case Result.Failed<?> _ -> text(HttpStatus.INTERNAL_SERVER_ERROR, "unreadable");
    };
  }

  private static ResponseEntity<Object> text(HttpStatus status, String text) {
    return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(text);
  }

  /** 期限を読んだ答えです。 */
  private record Current(long secondsUntilWarning, long secondsUntilExpiry, String csrf) {}

  /** 延ばした答えです。 */
  private record Extended(long secondsUntilWarning, long secondsUntilExpiry) {}
}
