package com.example.bouquet.staffui;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.FieldError.Kind;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * S5 と S6 の誤りの文（mockups の S5 と S6、BR22.1、BR22.2、BR22.7）。欄の id と文の組を、届いた順に並べる。
 *
 * <p>文に入れる名前は、画面が th:text で示すので、ここでは文字のまま足す（SD20）。
 */
final class CatalogMessages {

  /** 写真の欄の id。 */
  static final String PHOTO = "photo";

  /** 写真の説明の欄の id。 */
  static final String PHOTO_DESCRIPTION = "photoDescription";

  private static final String GUIDE = "JPEG、PNG、WebP のどれかで、5 MB までの写真を選べます";
  private static final String POSITIVE = "は 1 以上の整数で入力してください";
  private static final String FORMATS = "JPEG、PNG、WebP のどれかを選べます";
  private static final int BYTE_LIMIT = 5_000_000;
  private static final int PROGRESSIVE_JPEG_PIXEL_LIMIT = 12_000_000;

  private CatalogMessages() {}

  /** 花材の誤り。name は、入力した花材名。 */
  static Map<String, String> material(List<FieldError> errors, String name) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      messages.put(
          error.field(),
          error.field().equals("name") ? name("花材名", error, name) : "品質維持日数" + POSITIVE);
    }
    return messages;
  }

  /**
   * 花束の誤り。
   *
   * @param name 入力した花束名
   * @param materialName 構成の行の番号から、選んだ花材の名前を返すもの
   * @param fileName 預かった写真のファイルの名前
   */
  static Map<String, String> bouquet(
      List<FieldError> errors, String name, IntFunction<String> materialName, String fileName) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      if (error.row().isPresent()) {
        int row = error.row().getAsInt();
        messages.put(
            error.field() + "-" + row,
            "構成の " + (row + 1) + " 行目：" + row(error, materialName.apply(row)));
      } else {
        messages.put(idOf(error), bouquetField(error, name, fileName));
      }
    }
    return messages;
  }

  /** 写真の誤り。理由に、いつも使える形式と大きさを続ける（BR22.7）。預かりがないときは BR22.2 の文。 */
  static String photo(FieldError error, String fileName) {
    return switch (error.kind()) {
      case PHOTO_FORMAT ->
          "「" + fileName + "」は写真として使えません。JPEG、PNG、WebP のどれかを選んでください。5 MB までの写真を選べます";
      case PHOTO_TOO_LARGE -> tooLarge(error.limit().orElse(BYTE_LIMIT));
      case PHOTO_UNREADABLE -> "この写真は読み込めません。別の写真を選んでください。" + GUIDE;
      default -> "写真の預かりが切れました。写真をもう一度選んでください";
    };
  }

  /** 大きさか画素数の上限を超えたときの文。上限の値で見分ける（BR20.1、BR22.7）。 */
  private static String tooLarge(int limit) {
    if (limit == PROGRESSIVE_JPEG_PIXEL_LIMIT) {
      return "写真の画素数が多すぎます。プログレッシブの JPEG は、1,200 万画素までの写真を選んでください。" + FORMATS;
    }
    return limit > BYTE_LIMIT
        ? "写真の画素数が多すぎます。5,000 万画素までの写真を選んでください。" + FORMATS
        : "写真は 5 MB までです。" + FORMATS;
  }

  private static String idOf(FieldError error) {
    return error.field().equals(FieldError.PHOTO + ".description")
        ? PHOTO_DESCRIPTION
        : error.field();
  }

  private static String bouquetField(FieldError error, String name, String fileName) {
    return switch (error.field()) {
      case "name" -> name("花束名", error, name);
      case "price" -> "価格" + POSITIVE;
      case "recipe" -> "花材を 1 つ以上入れてください";
      case FieldError.PHOTO -> photo(error, fileName);
      default ->
          error.kind() == Kind.TOO_LONG
              ? "写真の説明は " + error.limit().orElse(0) + " 文字までです"
              : "写真の説明を入力してください";
    };
  }

  private static String row(FieldError error, String materialName) {
    if (error.field().equals("quantity")) {
      return "本数" + POSITIVE;
    }
    return switch (error.kind()) {
      case DUPLICATE_MATERIAL -> "「" + materialName + "」が 2 回入っています。1 つにまとめてください";
      case UNKNOWN_MATERIAL -> "この花材は、ほかの人が消しました。別の花材を選んでください";
      default -> "花材を選んでください";
    };
  }

  private static String name(String label, FieldError error, String name) {
    return switch (error.kind()) {
      case TOO_LONG -> label + "は " + error.limit().orElse(0) + " 文字までです";
      case DUPLICATE_NAME -> "「" + name + "」は、もう登録されています";
      default -> label + "を入力してください";
    };
  }
}
