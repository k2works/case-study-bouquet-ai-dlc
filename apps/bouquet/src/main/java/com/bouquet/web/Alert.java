package com.bouquet.web;

import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;

/**
 * 入力の画面の上に出す、誤りの知らせです。
 *
 * @param requestId 問い合わせ番号。故障のときだけ入れ、ほかでは null
 */
public record Alert(String text, String requestId, HttpStatus status) {

  /** 入力を直して、もう一度送ってもらうときの知らせです（BR1.1、BR2.4）。 */
  static Alert ofInput(String text) {
    return new Alert(text, null, HttpStatus.UNPROCESSABLE_CONTENT);
  }

  /** 断りか故障から、知らせの文章を作ります。 */
  public static Alert of(Result<?> result) {
    if (result.refusedFor(RefusalReason.INVALID_INPUT)) {
      return ofInput("入力を確かめてください。");
    }
    if (result.refusedFor(RefusalReason.CREDENTIALS_MISMATCH)) {
      return ofInput("メールアドレスまたはパスワードが違います。");
    }
    if (result.refusedFor(RefusalReason.LOGIN_STOPPED)) {
      return ofInput("続けて失敗したため、ログインを止めています。15 分ほどたってから、もう一度お試しください。");
    }
    if (result.refusedFor(RefusalReason.ALREADY_UPDATED)) {
      return ofInput("ほかの人が先に更新しました。入力した内容は、この画面に残っています。");
    }
    if (result.refusedFor(RefusalReason.BOUQUET_STOPPED)) {
      return ofInput("この花束は、販売を停止しました。");
    }
    return new Alert(
        "保存できませんでした。もう一度お試しください。", Pages.currentRequestId(), HttpStatus.INTERNAL_SERVER_ERROR);
  }

  /** 画面に知らせを加えます。 */
  public ModelAndView addTo(ModelAndView page) {
    page.setStatus(status);
    return page.addObject("alert", this);
  }
}
