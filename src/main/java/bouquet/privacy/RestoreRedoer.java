package bouquet.privacy;

/**
 * 控えから戻した後の、受けた求めの消し直し（手順 26 と同じ入口）。起動のとき、印が「消し直している途中」なら、旗を立ててから呼ぶ。
 *
 * <p>実装は、戻す手順を作る手順（BR49.4）で足す。まだ足していない間は、旗を立てたまま休止を続ける。
 */
@FunctionalInterface
interface RestoreRedoer {
  void redo();
}
