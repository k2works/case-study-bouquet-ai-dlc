package com.bouquet.web;

import com.bouquet.shared.EventLog;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 使えるかどうかだけを答えます。データベースに短い問い合わせを 1 回送って確かめます（NFR10.4）。 */
@RestController
class HealthController {

  private static final MediaType PLAIN_TEXT =
      new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8);

  private final JdbcTemplate jdbc;

  HealthController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping("/health")
  ResponseEntity<String> check() {
    try {
      jdbc.execute("select 1");
      return answer(HttpStatus.OK, "使える");
    } catch (DataAccessException failure) {
      EventLog.fault("web.health", failure);
      return answer(HttpStatus.SERVICE_UNAVAILABLE, "使えない");
    }
  }

  private static ResponseEntity<String> answer(HttpStatus status, String text) {
    return ResponseEntity.status(status).contentType(PLAIN_TEXT).body(text);
  }
}
