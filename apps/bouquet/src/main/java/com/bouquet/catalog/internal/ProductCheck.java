package com.bouquet.catalog.internal;

import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.Result;
import com.bouquet.shared.ViolatedConstraint;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** 単品と花束の欄と行の検査です。登録と修正が同じものを使います（BR13.1、BR13.2、BR14.1〜BR14.4、NFR11.9）。 */
@Component
class ProductCheck {

  /** まだ番号のない、これから登録する商品です。 */
  static final long NEW = InputCheck.NO_ID;

  private static final String NAME = "name";
  private static final String ITEM_ID = "itemId";
  private static final String QUANTITY = "quantity";
  private static final String COMPOSITION = "composition";
  private static final String SALE_STATUS = "saleStatus";
  private static final Set<String> NAME_CONSTRAINTS = Set.of("item_name_key", "bouquet_name_key");

  private final ItemRepository items;
  private final BouquetRepository bouquets;

  ProductCheck(ItemRepository items, BouquetRepository bouquets) {
    this.items = items;
    this.bouquets = bouquets;
  }

  /**
   * 単品の 5 つの欄を調べます。
   *
   * @param ownId 直す単品の番号。同じ名前の相手から除く。登録では {@link #NEW}
   */
  Result<Item> item(ItemRegistration input, long ownId) {
    InputCheck check = new InputCheck();
    String name = productName(check, input.name(), ownId, items::findIdByName);
    int shelfLifeDays = check.integer("shelfLifeDays", input.shelfLifeDays(), 1, Limits.DAYS);
    int purchaseUnit = check.integer("purchaseUnit", input.purchaseUnit(), 1, Limits.QUANTITY);
    int leadTimeDays = check.integer("leadTimeDays", input.leadTimeDays(), 0, Limits.DAYS);
    String supplierName = text(check, "supplierName", input.supplierName());
    return check.resultOf(
        () -> Item.unsaved(name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierName));
  }

  /**
   * 花束の欄と、使う単品の行を調べます。
   *
   * @param ownId 直す花束の番号。同じ名前の相手から除く。登録では {@link #NEW}
   */
  Result<CheckedBouquet> bouquet(BouquetRegistration input, long ownId) {
    InputCheck check = new InputCheck();
    String name = productName(check, input.name(), ownId, bouquets::findIdByName);
    int price = check.integer("price", input.price(), 1, Limits.PRICE);
    Optional<SaleStatus> saleStatus = checkedSaleStatus(check, input.saleStatus());
    List<Row> rows = filledRows(check, input.composition());
    Map<Long, Item> usedItems = usedItems(check, rows);
    return check.resultOf(() ->
        new CheckedBouquet(
            Bouquet.unsaved(
                name, price, saleStatus.orElseThrow(), rows.stream().map(Row::component).toList()),
            usedItems));
  }

  /** 切り替えで送られた販売状態を調べます。 */
  static Result<SaleStatus> saleStatus(String value) {
    InputCheck check = new InputCheck();
    Optional<SaleStatus> saleStatus = checkedSaleStatus(check, value);
    return check.resultOf(saleStatus::orElseThrow);
  }

  /** 名前を調べた後に同じ名前が先に保存され、表の決まりに当たったときだけ、断りに変えます（NFR8.17）。 */
  static <T> Optional<Result<T>> refusalOfSameName(RuntimeException failure) {
    return ViolatedConstraint.nameIn(failure)
        .filter(NAME_CONSTRAINTS::contains)
        .map(_ -> Result.invalid(List.of(new FieldError(NAME, FieldReason.DUPLICATE))));
  }

  private static String productName(
      InputCheck check, String value, long ownId, Function<String, Optional<Long>> findIdByName) {
    String name = text(check, NAME, value);
    if (check.errors().isEmpty()
        && findIdByName.apply(name).filter(id -> id != ownId).isPresent()) {
      check.reject(NAME, FieldReason.DUPLICATE);
    }
    return name;
  }

  /** 空、長さ、使えない文字の順に調べ、最初に当てはまった誤りだけを集めます。 */
  private static String text(InputCheck check, String field, String value) {
    String text = InputCheck.strip(value);
    int length = InputCheck.lengthOf(text);
    if (text.isEmpty()) {
      check.reject(field, FieldReason.EMPTY);
    } else if (length > Limits.NAME_LENGTH) {
      check.reject(field, FieldReason.TOO_LONG, String.valueOf(length));
    } else if (InputCheck.hasBrokenCharacter(text)) {
      check.reject(field, FieldReason.FORMAT);
    }
    return text;
  }

  private static Optional<SaleStatus> checkedSaleStatus(InputCheck check, String value) {
    Optional<SaleStatus> found =
        Stream.of(SaleStatus.values()).filter(status -> status.name().equals(value)).findFirst();
    if (found.isEmpty()) {
      check.reject(SALE_STATUS, FieldReason.FORMAT);
    }
    return found;
  }

  /** 空の行を除いて、行の数と、行の中の欄を調べます。行の番号は、画面で見える番号のままです。 */
  private static List<Row> filledRows(InputCheck check, List<BouquetRegistration.Line> lines) {
    List<Integer> filled =
        IntStream.range(0, lines.size()).filter(row -> isFilled(lines.get(row))).boxed().toList();
    if (filled.isEmpty()) {
      check.reject(COMPOSITION, FieldReason.EMPTY);
    }
    if (filled.size() > Limits.COMPOSITION_ROWS) {
      check.reject(COMPOSITION, FieldReason.TOO_LONG, String.valueOf(filled.size()));
      return List.of();
    }
    return filled.stream().map(row -> rowOf(check.inRow(row), row, lines.get(row))).toList();
  }

  private static boolean isFilled(BouquetRegistration.Line line) {
    return !InputCheck.strip(line.itemId()).isEmpty()
        || !InputCheck.strip(line.quantity()).isEmpty();
  }

  private static Row rowOf(InputCheck check, int number, BouquetRegistration.Line line) {
    return new Row(
        number,
        new BouquetComponent(
            check.id(ITEM_ID, line.itemId()),
            check.integer(QUANTITY, line.quantity(), 1, Limits.QUANTITY)));
  }

  /** 使う単品をまとめて 1 回で読み、ない単品を指した行と、前の行と同じ単品の行を誤りにします。 */
  private Map<Long, Item> usedItems(InputCheck check, List<Row> rows) {
    Map<Long, Item> found =
        items.findAllByItemIdIn(rows.stream().map(Row::itemId).collect(Collectors.toSet())).stream()
            .collect(Collectors.toMap(Item::itemId, Function.identity()));
    Set<Long> seen = new HashSet<>();
    rows.stream()
        .filter(row -> row.itemId() != InputCheck.NO_ID)
        .forEach(row -> {
          Item item = found.get(row.itemId());
          if (item == null) {
            check.inRow(row.number()).reject(ITEM_ID, FieldReason.FORMAT);
          } else if (!seen.add(item.itemId())) {
            check.inRow(row.number()).reject(ITEM_ID, FieldReason.DUPLICATE, item.name());
          }
        });
    return found;
  }

  /** 検査を通った花束と、使う単品です。 */
  record CheckedBouquet(Bouquet bouquet, Map<Long, Item> usedItems) {}

  private record Row(int number, BouquetComponent component) {

    long itemId() {
      return component.itemId();
    }
  }
}
