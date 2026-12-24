package bouquet.ordering;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 受注（K8）。商品の名前、価格、構成は、注文したときの写し。
 *
 * <p>個人情報の 5 つ（recipient*、senderName、message）は、消した後は null になる。
 */
public record Order(
    String orderNumber,
    String customerId,
    String submissionKey,
    String productCode,
    String productName,
    int price,
    List<OrderMaterial> materials,
    LocalDate deliveryDate,
    LocalDate shipDate,
    @Nullable String recipientName,
    @Nullable String recipientAddress,
    @Nullable String recipientPhone,
    @Nullable String senderName,
    @Nullable String message,
    String status,
    Instant orderedAt,
    @Nullable LocalDate shippedOn,
    @Nullable LocalDate couldNotShipOn,
    @Nullable Instant anonymizedAt,
    int version) {}
