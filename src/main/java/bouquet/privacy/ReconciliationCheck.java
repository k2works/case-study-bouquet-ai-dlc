package bouquet.privacy;

import bouquet.shared.Result;

/** 受注と使用予定のずれの確かめ（check-orders）。戻した後の確かめ (c) が使う。ずれがあれば拒み、ずれの文を返す。 */
public interface ReconciliationCheck {
  Result<String> run();
}
