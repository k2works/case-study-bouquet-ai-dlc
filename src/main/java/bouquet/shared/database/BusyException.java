package bouquet.shared.database;

/** 同時に動かせる数を超え、待っても空きが出なかった。何も変わっていない。 */
public class BusyException extends RuntimeException {

  public BusyException(String message) {
    super(message);
  }
}
