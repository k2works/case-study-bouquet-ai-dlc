package bouquet.staffweb;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.ModelAndView;

/**
 * 戻しにくい操作の前の確かめ。
 *
 * <p>JavaScript が動けば、押した画面の上に小窓で示す。動かなければ、同じ内容を 1 つの画面で示す。
 *
 * @param heading 「BA001 を停止しますか」のような見出し
 * @param facts 対象と影響
 * @param refusal 進めない理由。進めるなら null
 * @param reloadPath 影響を読めなかったとき、もう一度読み込む場所。なければ null
 * @param execution 実行の送り方。進めないなら null
 * @param back やめたときに戻る場所
 */
public record Confirmation(
    String heading,
    List<String> facts,
    @Nullable String refusal,
    @Nullable String reloadPath,
    @Nullable Execution execution,
    String back) {

  /**
   * 実行の送り方。
   *
   * @param label 「BA001 を停止する」のような、操作の名前
   * @param version 確かめた内容の版
   * @param fields 実行と一緒に送る、見えない値（本数や、送信の印）。名前と値
   */
  public record Execution(String path, String label, int version, Map<String, String> fields) {
    public Execution(String path, String label, int version) {
      this(path, label, version, Map.of());
    }
  }

  static Confirmation ask(String heading, List<String> facts, Execution execution, String back) {
    return new Confirmation(heading, facts, null, null, execution, back);
  }

  /** 進めないときは、理由だけを示し、実行のボタンを出さない。 */
  static Confirmation refuse(String heading, List<String> facts, String refusal, String back) {
    return new Confirmation(heading, facts, refusal, null, null, back);
  }

  /** 影響を読めないときは、確かめずに進ませない（F11）。 */
  static Confirmation retry(
      String heading, List<String> facts, String problem, String reloadPath, String back) {
    return new Confirmation(heading, facts, problem, reloadPath, null, back);
  }

  ModelAndView show(int status) {
    return Pages.show("staff/confirmation", status, Map.of("confirmation", this));
  }
}
