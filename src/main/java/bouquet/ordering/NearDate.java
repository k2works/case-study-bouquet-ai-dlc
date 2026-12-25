package bouquet.ordering;

import java.time.LocalDate;

/** 変えられない日の代わりに示す、変更できる届け日（BR36.3）。 */
public record NearDate(LocalDate deliveryDate) {}
