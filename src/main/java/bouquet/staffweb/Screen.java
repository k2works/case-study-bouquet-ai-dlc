package bouquet.staffweb;

import bouquet.web.ScreenMark;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 社内の画面として登録する。ログインの後に進めるのは、この印のある GET の入口だけとする（NFR3.6）。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@ScreenMark
@interface Screen {}
