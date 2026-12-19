package com.bouquet.ordering.screen;

/** 確定用の番号です（BR4.3）。ログに出ないように、文字にしても中身を見せません（BR1.4）。 */
public record SubmissionKey(String value) {

  @Override
  public String toString() {
    return "SubmissionKey[***]";
  }
}
