package bouquet.ordering;

/**
 * 履歴と受注のずれ（確認用の命令が数える）。
 *
 * @param kind {@link #MISMATCH} か {@link #CHAIN_BROKEN}
 */
public record DeliveryChangeGap(String orderNumber, String kind) {
  /** 最新の履歴の新しい届け日が、受注の届け日と違う。 */
  public static final String MISMATCH = "history-mismatch";

  /** 通し番号の欠け、または前の日が前回の新しい日と違う。 */
  public static final String CHAIN_BROKEN = "history-chain-broken";
}
