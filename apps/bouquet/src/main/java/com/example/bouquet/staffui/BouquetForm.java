package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.PhotoInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.util.MultiValueMap;

/**
 * S6 の入力の枠に入っている文字（W22、W23）。
 *
 * @param bouquetId 直す花束の番号。足すときは空
 * @param version 開いたときの版の番号
 * @param submissionKey 送り直しの印。足すときだけ使う（RD27）
 * @param name 花束名
 * @param price 価格
 * @param recipe 構成の行
 * @param listed 商品一覧に出すか
 * @param photoChange 写真の扱い。keep、replace、remove のどれか（BR20.4）
 * @param pendingPhotoId 預かりの番号
 * @param photoDescription 写真の説明
 * @param opened 開いたときの値。画面の欄と同じ順に並べる（W26）
 * @param conflicted 先の変更を知らせている途中か
 */
record BouquetForm(
    String bouquetId,
    String version,
    String submissionKey,
    String name,
    String price,
    List<BouquetInput.Line> recipe,
    boolean listed,
    String photoChange,
    String pendingPhotoId,
    String photoDescription,
    List<String> opened,
    boolean conflicted) {

  static final BouquetInput.Line EMPTY_LINE = new BouquetInput.Line("", "");

  private static final String KEEP = "keep";
  private static final String REPLACE = "replace";
  private static final String REMOVE = "remove";

  /** 並びを写して持つ。 */
  BouquetForm {
    recipe = List.copyOf(recipe);
    opened = List.copyOf(opened);
  }

  /** 新しい花束の枠。開くたびに、新しい送り直しの印を作る。 */
  static BouquetForm empty() {
    return opening("", "", UUID.randomUUID().toString(), "", "", List.of(EMPTY_LINE), true, "");
  }

  /** 今の内容を入れた枠。 */
  static BouquetForm of(BouquetView bouquet) {
    return opening(
        bouquet.bouquetId(),
        String.valueOf(bouquet.version()),
        "",
        bouquet.name(),
        String.valueOf(bouquet.price()),
        bouquet.recipe().stream()
            .map(line -> new BouquetInput.Line(line.materialId(), String.valueOf(line.quantity())))
            .toList(),
        bouquet.listed(),
        bouquet.photo().map(BouquetView.Photo::description).orElse(""));
  }

  /** 送られた枠。 */
  static BouquetForm of(MultiValueMap<String, String> sent) {
    String change = SentRows.last(sent, "photoChange");
    return new BouquetForm(
        SentRows.last(sent, "bouquetId"),
        SentRows.last(sent, "version"),
        SentRows.last(sent, "submissionKey"),
        SentRows.last(sent, "name"),
        SentRows.last(sent, "price"),
        SentRows.read(sent, "materialId", "quantity", BouquetInput.Line::new),
        SentRows.last(sent, "listed").equals("true"),
        List.of(REPLACE, REMOVE).contains(change) ? change : KEEP,
        SentRows.last(sent, "pendingPhotoId"),
        SentRows.last(sent, "photoDescription"),
        sent.getOrDefault("opened", List.of()),
        false);
  }

  private static BouquetForm opening(
      String bouquetId,
      String version,
      String submissionKey,
      String name,
      String price,
      List<BouquetInput.Line> recipe,
      boolean listed,
      String description) {
    List<String> opened = new ArrayList<>(List.of(name, price, description));
    recipe.forEach(line -> {
      opened.add(line.materialId());
      opened.add(line.quantity());
    });
    return new BouquetForm(
        bouquetId,
        version,
        submissionKey,
        name,
        price,
        recipe,
        listed,
        KEEP,
        "",
        description,
        opened,
        false);
  }

  public boolean isNew() {
    return bouquetId.isEmpty();
  }

  /** 写真を取り替える扱いか。 */
  boolean replacesPhoto() {
    return photoChange.equals(REPLACE);
  }

  /** 構成の行が 1 つもなければ、空の行を 1 つ示す。 */
  public List<BouquetInput.Line> shownRecipe() {
    return recipe.isEmpty() ? List.of(EMPTY_LINE) : recipe;
  }

  /**
   * ProductCatalog に渡す申し込み（CT3 の PhotoInput）。
   *
   * @param held 預かった写真。番号の写真がなければ空で、中身なしの取り替えにする（BR20.5）
   */
  BouquetInput toInput(Optional<PendingPhotos.Held> held) {
    return new BouquetInput(name, price, recipe, listed, photoInput(held), submissionKey);
  }

  private PhotoInput photoInput(Optional<PendingPhotos.Held> held) {
    return switch (photoChange) {
      case REPLACE ->
          held.map(found -> found.content())
              .map(content ->
                  PhotoInput.replace(content.bytes(), photoDescription, content.screenUnreadable()))
              .orElseGet(() -> PhotoInput.replace(null, photoDescription, false));
      case REMOVE -> PhotoInput.remove();
      default -> isNew() ? PhotoInput.keep() : PhotoInput.keep(photoDescription);
    };
  }

  /** 先の変更を知らせる。保存し直すときは、示した今の内容の版の番号を使う（BR22.3）。 */
  BouquetForm conflicted(int currentVersion) {
    return new BouquetForm(
        bouquetId,
        String.valueOf(currentVersion),
        submissionKey,
        name,
        price,
        recipe,
        listed,
        photoChange,
        pendingPhotoId,
        photoDescription,
        opened,
        true);
  }
}
