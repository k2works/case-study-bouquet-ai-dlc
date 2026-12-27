package bouquet.privacy.backup;

import java.io.IOException;

/** 外の命令を 1 つ動かす部品。本番は {@link ProcessToolRunner}。試験は入れ物の中の道具を使う実装に替えられる。 */
public interface ToolRunner {
  /** 命令を動かし、終わるか上限に達するまで待つ。 */
  ToolResult run(ToolCall call) throws IOException, InterruptedException;
}
