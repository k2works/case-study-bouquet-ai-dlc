package com.bouquet.catalog.screen;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.List;

/** 商品の画面用の入口です。使える人は、rules.md の許可の表によります。 */
public interface CatalogScreen {

  /** 販売中の花束を、登録した順に読みます。誰でも使えます（BR3.3）。 */
  Result<List<BouquetSnapshot>> onSaleBouquets();

  /** 単品の一覧を、登録した順に読みます。どの役割のスタッフも使えます。 */
  Result<List<ItemView>> items(SessionToken token);

  /** 単品を登録します。仕入スタッフだけが使えます（BR3.1）。 */
  Result<ItemView> registerItem(SessionToken token, ItemRegistration registration);

  /** 花束を、販売中として登録します。フローリストだけが使えます（BR3.2）。 */
  Result<BouquetSnapshot> registerBouquet(SessionToken token, BouquetRegistration registration);
}
