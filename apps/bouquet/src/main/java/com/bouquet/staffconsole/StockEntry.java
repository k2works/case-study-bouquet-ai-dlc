package com.bouquet.staffconsole;

import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.Limits;
import com.bouquet.web.DisplayText;
import com.bouquet.web.FormInput;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * 在庫と入荷予定の画面に入っている内容です。入れられた文字のまま持ちます。
 *
 * @param version 画面を開いたときの版の番号
 * @param focus キーボードの位置を移す行（lot-2、arrival-0 など）。移さないときは空の文字
 */
public record StockEntry(
    String version, String countedOn, List<Lot> lots, List<Arrival> arrivals, String focus) {

  private static final DisplayText DATES = new DisplayText();
  private static final String ADD_LOT = "add-lot";
  private static final String ADD_ARRIVAL = "add-arrival";
  private static final String REMOVE_LOT = "remove-lot-";
  private static final String REMOVE_ARRIVAL = "remove-arrival-";

  public StockEntry {
    lots = List.copyOf(lots);
    arrivals = List.copyOf(arrivals);
  }

  /**
   * 入荷日ごとの在庫の行です。
   *
   * @param usableUntil 使える最後の日の文章。保存してあるときだけ入る
   */
  public record Lot(String arrivedOn, String quantity, String usableUntil) {}

  /**
   * 直せる入荷予定の行です。
   *
   * @param id すでにある件の番号。新しい行は空の文字
   * @param delete 「削除する」を選んだか
   */
  public record Arrival(String id, String date, String quantity, boolean delete) {}

  /** 保存してある内容から作ります。直せる入荷予定だけを入れます。 */
  static StockEntry of(StockForm stock) {
    return new StockEntry(
        String.valueOf(stock.version()),
        stock.countedOn() == null ? stock.today().toString() : stock.countedOn().toString(),
        stock.lots().stream()
            .map(lot ->
                new Lot(
                    lot.arrivedOn().toString(),
                    String.valueOf(lot.quantity()),
                    DATES.staffDate(lot.usableUntil())))
            .toList(),
        stock.arrivals().stream()
            .filter(StockForm.Arrival::editable)
            .map(arrival ->
                new Arrival(
                    String.valueOf(arrival.arrivalId()),
                    arrival.arrivesOn().toString(),
                    String.valueOf(arrival.quantity()),
                    false))
            .toList(),
        "");
  }

  /** 送られた入力から作ります。 */
  static StockEntry in(FormInput form) {
    List<String> arrivedOn = form.all("lotArrivedOn");
    List<String> lotQuantity = form.all("lotQuantity");
    List<String> ids = form.all("arrivalId");
    List<String> dates = form.all("arrivalDate");
    List<String> arrivalQuantity = form.all("arrivalQuantity");
    Set<String> deleted = Set.copyOf(form.all("deleteArrival"));
    return new StockEntry(
        form.get("version"),
        form.get("countedOn"),
        IntStream.range(0, Math.max(arrivedOn.size(), lotQuantity.size()))
            .mapToObj(row -> new Lot(at(arrivedOn, row), at(lotQuantity, row), ""))
            .toList(),
        IntStream.range(
                0, IntStream.of(ids.size(), dates.size(), arrivalQuantity.size()).max().orElse(0))
            .mapToObj(row ->
                new Arrival(
                    at(ids, row),
                    at(dates, row),
                    at(arrivalQuantity, row),
                    !at(ids, row).isEmpty() && deleted.contains(at(ids, row))))
            .toList(),
        "");
  }

  /** 保存の入口へ渡す入力です。 */
  StockInput input() {
    return new StockInput(
        version,
        countedOn,
        lots.stream().map(lot -> new StockInput.Lot(lot.arrivedOn(), lot.quantity())).toList(),
        arrivals.stream()
            .map(a -> new StockInput.Arrival(a.id(), a.date(), a.quantity(), a.delete()))
            .toList());
  }

  /**
   * 行を足すか、外します。何も保存しません。
   *
   * @param change add-lot、add-arrival、remove-lot-番号、remove-arrival-番号（番号は 0 から）。ほかの値なら変えない
   */
  StockEntry changed(String change) {
    List<Lot> nextLots = new ArrayList<>(lots);
    List<Arrival> nextArrivals = new ArrayList<>(arrivals);
    String next = "";
    if (ADD_LOT.equals(change) && nextLots.size() < Limits.STOCK_LOT_ROWS) {
      nextLots.add(new Lot("", "", ""));
      next = "lot-" + (nextLots.size() - 1);
    } else if (ADD_ARRIVAL.equals(change) && nextArrivals.size() < Limits.EXPECTED_ARRIVALS) {
      nextArrivals.add(new Arrival("", "", "", false));
      next = "arrival-" + (nextArrivals.size() - 1);
    } else if (indexOf(change, REMOVE_LOT, nextLots.size()) >= 0) {
      int row = indexOf(change, REMOVE_LOT, nextLots.size());
      nextLots.remove(row);
      next = "lot-" + Math.max(row - 1, 0);
    } else if (indexOf(change, REMOVE_ARRIVAL, nextArrivals.size()) >= 0) {
      int row = indexOf(change, REMOVE_ARRIVAL, nextArrivals.size());
      nextArrivals.remove(row);
      next = "arrival-" + Math.max(row - 1, 0);
    }
    return new StockEntry(version, countedOn, nextLots, nextArrivals, next);
  }

  /** 「最新の内容を見る」の後に、直せない参考として出す文章です。入れた内容そのままを短く並べます。 */
  String reference() {
    String stock =
        lots.isEmpty()
            ? "なし"
            : String.join(
                "、",
                lots.stream()
                    .map(lot -> shown(lot.arrivedOn()) + " 入荷 " + lot.quantity() + " 本")
                    .toList());
    String expected =
        arrivals.stream().filter(a -> !a.delete()).toList().isEmpty()
            ? "なし"
            : String.join(
                "、",
                arrivals.stream()
                    .filter(a -> !a.delete())
                    .map(a -> shown(a.date()) + " " + a.quantity() + " 本")
                    .toList());
    return "数えた日 " + shown(countedOn) + "　在庫：" + stock + "　入荷予定：" + expected;
  }

  private static String shown(String date) {
    try {
      return DATES.staffDate(LocalDate.parse(date));
    } catch (DateTimeParseException e) {
      return date;
    }
  }

  private static int indexOf(String change, String prefix, int size) {
    if (change == null || !change.startsWith(prefix)) {
      return -1;
    }
    try {
      int row = Integer.parseInt(change.substring(prefix.length()));
      return row >= 0 && row < size ? row : -1;
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private static String at(List<String> values, int row) {
    return row < values.size() ? values.get(row) : "";
  }
}
