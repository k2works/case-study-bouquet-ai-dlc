package com.bouquet.staffconsole;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;

/** 画面の枠のない、短い文字だけの応答です。JavaScript が画面の一部を埋めるために読みます。 */
final class PlainText implements View {

  private static final String TYPE = "text/plain;charset=UTF-8";

  private final String text;

  private PlainText(String text) {
    this.text = text;
  }

  /** 文字だけを返す画面です。 */
  static ModelAndView of(HttpStatus status, String text) {
    ModelAndView page = new ModelAndView(new PlainText(text));
    page.setStatus(status);
    return page;
  }

  @Override
  public String getContentType() {
    return TYPE;
  }

  @Override
  public void render(Map<String, ?> model, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    response.setContentType(TYPE);
    response.getOutputStream().write(text.getBytes(StandardCharsets.UTF_8));
  }
}
