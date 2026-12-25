package com.example.bouquet.inventory.domain;

import java.util.List;
import java.util.Optional;

/** 入荷予定の保存先。 */
public interface ArrivalPlanRepository {

  /** 花材の入荷予定を探す。一度も保存していなければ空。 */
  Optional<ArrivalPlan> find(String materialId);

  /** 保存してあるすべての入荷予定を読む。 */
  List<ArrivalPlan> findAll();

  /** 花材の入荷予定を押さえてから読む。ひとまとまりが終わるまで、ほかの人は変えられない（RD10）。 */
  Optional<ArrivalPlan> findForUpdate(String materialId);

  /**
   * 1 つ前の版と置き換える。版の番号が 1 なら、初めての記録として足す（RD10）。
   *
   * <p>保存済みの番号の行は、入れ直さずに直す。同じ日の行の順番が変わらないようにするため。
   *
   * @return 置き換えたら true。先に変更があれば、何も変えずに false
   */
  boolean replace(ArrivalPlan next);

  /** 花材の入荷予定を、予定の行と一緒に消す。花材を消すときだけ使う（BR21.5）。 */
  void remove(String materialId);
}
