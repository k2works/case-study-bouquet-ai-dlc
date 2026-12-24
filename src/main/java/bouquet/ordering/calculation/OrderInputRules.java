package bouquet.ordering.calculation;

import java.util.ArrayList;
import java.util.List;

/**
 * 注文の入力の確かめ（BR31.1）。保存を知らない。Java の標準だけに頼る。
 *
 * <p>前後の空白を除いてから、文字の数（文字の番号）で数える。電話番号は、ハイフンを許し、数字だけを数える。
 */
public final class OrderInputRules {
  public static final int NAME_MAX = 50;
  public static final int ADDRESS_MAX = 100;
  public static final int MESSAGE_MAX = 100;
  public static final int PHONE_MIN_DIGITS = 10;
  public static final int PHONE_MAX_DIGITS = 11;

  private OrderInputRules() {}

  /** 直す点。項目の名前と、項目のそばに示す文言。 */
  public record Problem(String field, String message) {}

  /** 確かめた後の入力。電話番号は数字だけにそろえる。メッセージは空でもよい。 */
  public record Checked(
      String recipientName,
      String recipientAddress,
      String recipientPhone,
      String senderName,
      String message) {}

  /** 確かめる結果。問題がなければ checked が入る。 */
  public record Outcome(List<Problem> problems, Checked checked) {
    public boolean isValid() {
      return problems.isEmpty();
    }
  }

  /** 入力をそろえて確かめる。すべての項目の問題をまとめて返す。 */
  public static Outcome check(
      String recipientName,
      String recipientAddress,
      String recipientPhone,
      String senderName,
      String message) {
    var problems = new ArrayList<Problem>();
    var name = recipientName.strip();
    var address = recipientAddress.strip();
    var phone = recipientPhone.strip();
    var sender = senderName.strip();
    var note = message.strip();
    text(problems, "recipientName", name, NAME_MAX, "お届け先のお名前");
    text(problems, "recipientAddress", address, ADDRESS_MAX, "お届け先の住所");
    text(problems, "senderName", sender, NAME_MAX, "贈り主のお名前");
    var digits = phone.replace("-", "");
    if (digits.isEmpty()
        || !digits.chars().allMatch(c -> c >= '0' && c <= '9')
        || digits.length() < PHONE_MIN_DIGITS
        || digits.length() > PHONE_MAX_DIGITS) {
      problems.add(new Problem("recipientPhone", "お電話番号は数字 10 桁か 11 桁で入れてください。"));
    }
    if (lengthOf(note) > MESSAGE_MAX) {
      problems.add(new Problem("message", "メッセージは " + MESSAGE_MAX + " 文字までです。"));
    } else if (hasControl(note, true)) {
      problems.add(new Problem("message", "使えない文字が入っています。"));
    }
    return new Outcome(List.copyOf(problems), new Checked(name, address, digits, sender, note));
  }

  private static void text(
      List<Problem> problems, String field, String value, int max, String label) {
    if (value.isEmpty()) {
      problems.add(new Problem(field, label + "を入れてください。"));
    } else if (lengthOf(value) > max) {
      problems.add(new Problem(field, label + "は " + max + " 文字までです。"));
    } else if (hasControl(value, false)) {
      problems.add(new Problem(field, label + "に使えない文字が入っています。"));
    }
  }

  private static boolean hasControl(String value, boolean allowsNewline) {
    return value
        .codePoints()
        .anyMatch(c -> Character.isISOControl(c) && !(allowsNewline && c == '\n'));
  }

  private static int lengthOf(String value) {
    return value.codePointCount(0, value.length());
  }
}
