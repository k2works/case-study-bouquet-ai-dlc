package bouquet.privacy;

import org.springframework.stereotype.Component;

/**
 * 消す手順の、止められる点（P1 から P6）。製品では何もしない。
 *
 * <p>テストの側が、この部品を置き換え、その点で処理を途中で捨てる（強制終了の代わり）。
 */
@Component
class ErasureProbe {
  /** 手順の中で止められる点。 */
  enum Point {
    /** 求めを記録した直後。 */
    P1_REQUEST_RECORDED,
    /** 得意先を使えなくした直後。 */
    P2_CUSTOMER_SUSPENDED,
    /** 実行するを書いた直後。 */
    P3_EXECUTING_WRITTEN,
    /** 消す取引の中（全部の変更を行った後、確定の前）。 */
    P4_IN_TRANSACTION,
    /** 取引の確定後、完了を書く前。 */
    P5_COMMITTED,
    /** 行わなかったを書いた直後（得意先を戻す前）。 */
    P6_DECLINED_WRITTEN
  }

  void reached(Point point) {
    // 製品では何もしない。
  }
}
