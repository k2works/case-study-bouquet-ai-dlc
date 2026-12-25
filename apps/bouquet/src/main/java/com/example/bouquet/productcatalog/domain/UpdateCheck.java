package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.util.OptionalInt;

/** 花材と花束を直すときの、確かめの結果（BR18.6、BR19.5、RD27）。 */
public enum UpdateCheck {
  /** もうない。 */
  NOT_FOUND,
  /** 入力に誤りがある。 */
  INVALID_INPUT,
  /** 開いたあとに、先の変更があった。 */
  CONFLICT,
  /** 保存してよい。 */
  SAVE;

  /**
   * 決まりの順に確かめる。notFound、invalidInput、conflict の順。ただし、写真を中身なしで取り替える送り直しで版が違うときは、
   * 取り替える写真がもう手元にないため、conflict を先に返す（RD27）。
   */
  public static UpdateCheck decide(
      boolean exists, boolean hasErrors, boolean versionMatches, boolean replaceWithoutBytes) {
    if (!exists) {
      return NOT_FOUND;
    }
    if (replaceWithoutBytes && !versionMatches) {
      return CONFLICT;
    }
    if (hasErrors) {
      return INVALID_INPUT;
    }
    return versionMatches ? SAVE : CONFLICT;
  }

  /** 文字で届いた版の番号を読む。0 以上の整数でなければ空にし、どの版とも合わないとする（SD19）。 */
  public static OptionalInt version(String text) {
    return WholeNumber.parse(InputText.strip(text));
  }
}
