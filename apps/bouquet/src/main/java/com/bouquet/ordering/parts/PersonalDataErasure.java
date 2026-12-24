package com.bouquet.ordering.parts;

import com.bouquet.shared.Result;
import java.util.List;

/**
 * 個人情報を消す、受注側の入口です（BR33.2、BR33.3、BR35.1）。手順書の道具だけが使います。画面からは呼べません。
 *
 * <p>どの操作も、1 つの取引で行い、途中で失敗すれば、何も消えていない状態に戻ります。結果にも例外にも、個人情報の値は入れません。
 */
public interface PersonalDataErasure {

  /**
   * 会員の個人情報を消します。その会員の全受注（取り消した受注を含む）の個人情報もあわせて消します。
   *
   * <p>出荷日が今日以降の受注済の受注が 1 件でもあれば、何も消さずに OPEN_ORDER_EXISTS で断ります。detail には、その注文番号をコンマで区切って入れます。
   * 会員がいない、またはすでに消した会員なら、NOT_FOUND で断ります。
   */
  Result<ErasedCustomer> eraseCustomer(String email);

  /**
   * 受注 1 件の個人情報を、target に応じて消します。会員の注文（WEB）の注文者は消せません（INVALID_INPUT）。
   *
   * <p>出荷日が今日以降の受注済なら、OPEN_ORDER_EXISTS で断ります。注文番号がなければ NOT_FOUND です。
   */
  Result<Long> eraseOrder(long orderNumber, ErasureTarget target);

  /**
   * 消した後も残っている、場所と項目の名前を返します（BR35.1）。値は返しません。
   *
   * @param orderNumbers 確かめる受注。なければ、その旨を返します
   * @param customerId 会員も確かめるなら、その番号。会員と、その全受注を、BOTH として確かめます
   * @param target customerId がなければ必須
   * @return 残りがなければ空
   */
  Result<List<String>> remaining(List<Long> orderNumbers, Long customerId, ErasureTarget target);
}
