package com.example.bouquet.staffui;

import com.example.bouquet.staffaccess.application.Session;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestAttribute;

/** スタッフ用のどの画面にも渡す値。 */
@ControllerAdvice(basePackageClasses = StaffScreenAdvice.class)
public class StaffScreenAdvice {

  /** 入り口が、確かめたスタッフを渡すときの名前。 */
  public static final String SESSION = "com.example.bouquet.staffSession";

  /** 入り口が、ログインを確かめたときに読んだ日時を渡すときの名前。画面は時計を読み直さない（BR9.3）。 */
  public static final String NOW = "com.example.bouquet.staffNow";

  /** 入り口が、残りの時間（ミリ秒）を渡すときの名前（SD38）。 */
  public static final String REMAINING = "com.example.bouquet.staffRemaining";

  /** 共通の head に入れる残りの時間（ミリ秒）。ログインの画面では null で、入れない。 */
  @ModelAttribute("sessionRemaining")
  Long sessionRemaining(@RequestAttribute(name = REMAINING, required = false) Long remaining) {
    return remaining;
  }

  /** 上のメニューに示す名前。ログインの画面では空。 */
  @ModelAttribute("staffName")
  String staffName(@RequestAttribute(name = SESSION, required = false) Session session) {
    return session == null ? "" : session.displayName();
  }
}
