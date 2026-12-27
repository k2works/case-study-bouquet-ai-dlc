package bouquet.privacy.backup;

/** 勧告ロックを持っていることの証拠。控えの作成は、これを受けて初めて行う（NFR7.48）。 */
public interface LockProof {
  /** ロックの接続が生きているか。 */
  boolean isHeld();
}
