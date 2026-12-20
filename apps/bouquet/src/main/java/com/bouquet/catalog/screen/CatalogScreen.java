package com.bouquet.catalog.screen;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.List;

/** 商品の画面用の入口です。使える人は、rules.md の許可の表によります。 */
public interface CatalogScreen {

  /** 販売中の花束を、登録した順に読みます。誰でも使えます（BR3.3）。 */
  Result<List<BouquetSnapshot>> onSaleBouquets();

  /** 単品の一覧を、登録した順に読みます。どの役割のスタッフも使えます。 */
  Result<List<ItemView>> items(SessionToken token);

  /** 直す単品の、今の内容を読みます。仕入スタッフだけが使えます（BR13.3）。 */
  Result<ProductToChange<ItemView>> itemToChange(SessionToken token, String itemId);

  /** 単品を登録します。仕入スタッフだけが使えます（BR3.1）。 */
  Result<ItemView> registerItem(SessionToken token, ItemRegistration registration);

  /**
   * 単品を直します。仕入スタッフだけが使えます（BR13.3）。
   *
   * @param itemId 送られた文字のままの番号。ない番号も形の違う番号も、NOT_FOUND で断る
   * @param revision 修正の画面を開いたときの更新の回数。今と違えば、ALREADY_UPDATED で断る（BR16.1）
   */
  Result<ItemView> changeItem(
      SessionToken token, String itemId, String revision, ItemRegistration registration);

  /** 花束の一覧を、販売停止も含めて、登録した順に読みます。フローリストだけが使えます（BR15.1）。 */
  Result<List<BouquetSnapshot>> bouquets(SessionToken token);

  /** 直す花束の、今の内容を読みます。フローリストだけが使えます（BR14.5）。 */
  Result<ProductToChange<BouquetSnapshot>> bouquetToChange(SessionToken token, String bouquetId);

  /** 花束を登録します。フローリストだけが使えます（BR3.2）。 */
  Result<BouquetSnapshot> registerBouquet(SessionToken token, BouquetRegistration registration);

  /** 花束を直します。フローリストだけが使えます（BR14.5）。番号と更新の回数の扱いは {@link #changeItem} と同じです。 */
  Result<BouquetSnapshot> changeBouquet(
      SessionToken token, String bouquetId, String revision, BouquetRegistration registration);

  /**
   * 花束の販売状態を切り替え、切り替えた後の状態を返します。フローリストだけが使えます（BR15.1）。
   *
   * <p>すでに同じ状態なら、何も変えずに成功します。
   */
  Result<SaleStatus> changeSaleStatus(SessionToken token, String bouquetId, String saleStatus);
}
