package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockView;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.util.MultiValueMap;

/**
 * S4 の「現在の在庫」の枠（RD12）。
 *
 * @param version 覚えた版の番号。届いた文字のまま
 * @param lots 今の入力
 * @param opened 画面を開いたときの行。見せ方だけに使う（SD9）
 * @param conflicted 先の変更を知らせている途中か
 */
record StockPane(String version, List<LotInput> lots, List<LotInput> opened, boolean conflicted) {

  /** 未入力の花材で示す、空の行。 */
  static final LotInput EMPTY_LOT = new LotInput("", "");

  /** 保存済みの内容を入れた枠。未入力なら、空の行を 1 つ入れる（W5）。 */
  static StockPane of(Optional<StockView> stock) {
    List<LotInput> lots =
        stock
            .map(entered ->
                entered.lots().stream()
                    .map(lot ->
                        new LotInput(lot.arrivedOn().toString(), String.valueOf(lot.quantity())))
                    .toList())
            .orElse(List.of(EMPTY_LOT));
    return new StockPane(versionOf(stock), lots, lots, false);
  }

  /** 画面から送られた枠。版の番号がなければ、保存するときに先の変更として断られる。 */
  static StockPane read(MultiValueMap<String, String> sent) {
    return new StockPane(
        Objects.requireNonNullElse(sent.getFirst("version"), ""),
        SentRows.read(sent, "arrivedOn", "quantity", LotInput::new),
        SentRows.read(sent, "openedArrivedOn", "openedQuantity", LotInput::new),
        "true".equals(sent.getFirst("stockConflicted")));
  }

  /** 先の変更を知らせる枠にする。入力は残す。 */
  StockPane afterConflict() {
    return new StockPane(version, lots, opened, true);
  }

  /** 先の変更を知らせている間は、版の番号を、並べて示す今の内容のものにそろえる。 */
  StockPane alignedTo(Optional<StockView> current) {
    return conflicted ? new StockPane(versionOf(current), lots, opened, true) : this;
  }

  private static String versionOf(Optional<StockView> stock) {
    return String.valueOf(stock.map(StockView::version).orElse(0));
  }
}
