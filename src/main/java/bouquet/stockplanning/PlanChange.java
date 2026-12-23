package bouquet.stockplanning;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * もし変えたら、の内容（K6）。保存しない。
 *
 * @param addUses 足す使用予定
 * @param removeUsesOfOrder 除く受注の番号。ない受注なら何も除かない
 * @param putArrivals 置き換える入荷予定。同じ発注番号があれば置き換え、なければ足す
 * @param removeArrivals 除く入荷予定の発注番号
 */
public record PlanChange(
    List<PlannedUse> addUses,
    @Nullable String removeUsesOfOrder,
    List<PlannedArrival> putArrivals,
    List<String> removeArrivals) {

  /** 何も変えない。 */
  public static PlanChange none() {
    return new PlanChange(List.of(), null, List.of(), List.of());
  }
}
