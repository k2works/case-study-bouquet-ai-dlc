package bouquet.catalog;

import java.time.Instant;

/** 店の連絡先。1 つだけで、消せない（BR10.2）。 */
public record ShopContact(
    String phoneNumber, String receptionHours, int version, String updatedBy, Instant updatedAt)
    implements Versioned {

  boolean hasSameValues(ShopContactInput input) {
    return phoneNumber.equals(input.phoneNumber()) && receptionHours.equals(input.receptionHours());
  }
}
