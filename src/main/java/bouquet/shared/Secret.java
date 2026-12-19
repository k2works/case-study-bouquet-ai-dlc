package bouquet.shared;

/** 秘密の値。パスワード、ログインの値などを運ぶ。文字にすると伏せ字になる（NFR4.2）。 */
public final class Secret {
  private final String value;

  public Secret(String value) {
    this.value = value;
  }

  /** 中身を取り出す。確かめるときと、渡す相手に 1 回だけ示すときのほかは使わない。 */
  public String reveal() {
    return value;
  }

  @Override
  public String toString() {
    return "****";
  }
}
