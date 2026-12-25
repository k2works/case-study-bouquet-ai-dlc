package com.example.bouquet.inventoryprojection.application;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/** 在庫推移を、アプリの組み立てによらずに作る。読み取り役は外から見えないので、ここで組み立てる。 */
public final class Projections {

  private Projections() {}

  /** ひとまとまりを使わずに読む在庫推移。 */
  public static InventoryProjection over(
      ProductCatalog catalog, Inventory inventory, Ordering ordering) {
    return new InventoryProjection(new ProjectionReader(catalog, inventory, ordering));
  }

  /** 読み取りのひとまとまりを、本物に書いてある決め方で動かす在庫推移。 */
  public static InventoryProjection transactional(
      ProductCatalog catalog,
      Inventory inventory,
      Ordering ordering,
      TransactionManager transactions) {
    ProxyFactory factory = new ProxyFactory(new ProjectionReader(catalog, inventory, ordering));
    factory.addAdvice(
        new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
    return new InventoryProjection((ProjectionReader) factory.getProxy());
  }
}
