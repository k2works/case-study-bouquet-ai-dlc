package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.transaction.PlatformTransactionManager;

/** 試験のときだけ使う、壊せる商品の窓口（RD36、Q7）。ふつうに起動したアプリには入らない。花束の一覧を読む操作と、花束を 1 つ読む操作を、別々に壊せる。 */
public class BreakableCatalog extends ProductCatalog {

  /** 立てている間は、「出す」の花束の一覧を読むと故障する。 */
  public static final AtomicBoolean LIST_BROKEN = new AtomicBoolean();

  /** 立てている間は、花束を 1 つ読むと故障する。 */
  public static final AtomicBoolean GET_BROKEN = new AtomicBoolean();

  /** 本物の窓口と同じ部品で作る。 */
  public BreakableCatalog(
      MaterialRepository materials,
      BouquetRepository bouquets,
      PhotoSeats seats,
      PlatformTransactionManager transactionManager) {
    super(materials, bouquets, seats, transactionManager);
  }

  @Override
  public List<ListedBouquetView> listListedBouquets() {
    if (LIST_BROKEN.get()) {
      throw new IllegalStateException("試験で起こした故障");
    }
    return super.listListedBouquets();
  }

  /** 立てている間は、花材の一覧を読むと故障する（RD43。受注の内容の花材の名前）。 */
  public static final AtomicBoolean MATERIALS_BROKEN = new AtomicBoolean();

  @Override
  public List<MaterialView> listMaterials() {
    if (MATERIALS_BROKEN.get()) {
      throw new IllegalStateException("試験で起こした故障");
    }
    return super.listMaterials();
  }

  @Override
  public Optional<BouquetView> getBouquet(String bouquetId) {
    if (GET_BROKEN.get()) {
      throw new IllegalStateException("試験で起こした故障");
    }
    return super.getBouquet(bouquetId);
  }
}
