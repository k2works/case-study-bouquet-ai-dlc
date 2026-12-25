package com.example.bouquet.ordering.application;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 受注 1 件の内容（CT5 の getOrder の ok）。価格、花束名、本数は注文時の値、花材の名前は今の名前（ADR-006）。
 * 個人情報を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
 *
 * @param summary 一覧の受注の形
 * @param recipient 届け先。住所の改行は残す
 * @param message お届けメッセージ。なければ空の文字
 * @param customer 注文者。メールアドレスは、なければ空の文字
 * @param price 注文時の価格
 * @param requiredMaterials 必要な花材。今の名前の文字の順、同じなら花材の番号の順（BR31.3）
 * @param cancelledAt 取り消した日時。受け付けた受注では空
 * @param cancellation 渡した日時で、取り消せるか（BR45.1）
 */
public record OrderDetail(
    OrderSummary summary,
    Person recipient,
    String message,
    Orderer customer,
    int price,
    List<Material> requiredMaterials,
    Optional<OffsetDateTime> cancelledAt,
    OrderCancellation cancellation) {

  @Override
  public String toString() {
    return "OrderDetail[" + summary.orderNumber() + "]";
  }

  /**
   * 届け先。
   *
   * @param name 名前
   * @param address 住所
   * @param phone 電話番号
   */
  public record Person(String name, String address, String phone) {

    @Override
    public String toString() {
      return "Person[]";
    }
  }

  /**
   * 注文者。
   *
   * @param name 名前
   * @param phone 電話番号
   * @param email メールアドレス。なければ空の文字
   */
  public record Orderer(String name, String phone, String email) {

    @Override
    public String toString() {
      return "Orderer[]";
    }
  }

  /**
   * 必要な花材 1 つ。
   *
   * @param materialId 花材の番号
   * @param materialName 花材の今の名前
   * @param quantity 注文時の本数
   */
  public record Material(String materialId, String materialName, int quantity) {}
}
