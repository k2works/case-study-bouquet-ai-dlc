package bouquet.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 「進んでよい画面」の印。社内の画面の印（Screen）と、得意先の画面の印（CustomerScreen）が、この印を付けて使う。
 *
 * <p>ログインの後に進めるのは、この印のある GET の入口だけとする（NFR3.6）。
 */
@Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ScreenMark {}
