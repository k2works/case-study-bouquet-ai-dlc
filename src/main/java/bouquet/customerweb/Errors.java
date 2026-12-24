package bouquet.customerweb;

import bouquet.shared.FieldError;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** フォームに示す、直すところ。欄の id は、項目の名前と同じにする。 */
public record Errors(List<FieldError> all) {
  static final Errors NONE = new Errors(List.of());

  private static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry("name", "お名前"),
          Map.entry("email", "メールアドレス"),
          Map.entry("password", "パスワード"),
          Map.entry("newPassword", "新しいパスワード"),
          Map.entry("newPasswordAgain", "もう一度"),
          Map.entry("productCode", "花束"),
          Map.entry("deliveryDate", "お届け日"),
          Map.entry("recipientName", "お届け先のお名前"),
          Map.entry("recipientAddress", "お届け先の住所"),
          Map.entry("recipientPhone", "お電話番号"),
          Map.entry("senderName", "贈り主のお名前"),
          Map.entry("message", "メッセージ"),
          Map.entry("submissionKey", "確定の画面"));

  /** その項目の直し方。誤りがなければ null。 */
  public @Nullable String of(String field) {
    return all.stream()
        .filter(error -> error.field().equals(field))
        .map(FieldError::message)
        .findFirst()
        .orElse(null);
  }

  /** まとめに並べる文。 */
  public String inSummary(FieldError error) {
    var label = LABELS.getOrDefault(error.field(), "");
    return label.isEmpty() || error.message().contains(label)
        ? error.message()
        : label + ": " + error.message();
  }

  /** まとめの見出し。 */
  public String title() {
    return all.size() + "か所を直してください";
  }
}
