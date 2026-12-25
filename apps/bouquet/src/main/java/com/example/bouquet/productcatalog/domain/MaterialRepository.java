package com.example.bouquet.productcatalog.domain;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** 花材の保存先。 */
public interface MaterialRepository {

  /** すべての花材を、登録した順に返す（BR1.3）。 */
  List<Material> findAll();

  /** 花材を 1 つ読む。なければ空。 */
  Optional<Material> find(String materialId);

  /** 花材を、いちばん後ろに足す。同じ名前の花材がすでにあれば、足さずに偽を返す（RD26）。 */
  boolean add(Material material);

  /**
   * 花材の行を押さえて読む。消えていれば空。呼んだ側のひとまとまりの中でだけ使う（RD23、RD24）。
   *
   * @param wait 待つ時間。空なら保存先の決まった時間まで待つ。過ぎたら待ちきれない誤りになる
   */
  Optional<Material> lock(String materialId, Optional<Duration> wait);

  /** 押さえた花材を書き換える。ほかの花材と同じ名前になるなら、書き換えずに偽を返す（RD26）。 */
  boolean update(Material material);

  /** 押さえた花材の行を消す。 */
  void remove(String materialId);

  /** ほかの花材に、同じ名前があるか（BR18.2）。 */
  boolean nameTaken(String name, String exceptMaterialId);
}
