package bouquet.staffweb;

import bouquet.catalog.SupplierInput;
import bouquet.catalog.SupplierRecord;
import bouquet.shared.InputNormalizer;
import org.jspecify.annotations.Nullable;

/** 仕入先のフォームに入れた文字。 */
public record SupplierForm(@Nullable String name, @Nullable String contact) {
  static final SupplierForm EMPTY = new SupplierForm("", "");

  static SupplierForm of(SupplierRecord supplier) {
    return new SupplierForm(supplier.name(), supplier.contact());
  }

  SupplierInput toInput() {
    return new SupplierInput(InputNormalizer.text(name), InputNormalizer.text(contact));
  }
}
