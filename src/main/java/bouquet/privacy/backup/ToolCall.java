package bouquet.privacy.backup;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 外の命令の起動の指定。引数は並びで持ち、シェルを通さない。パスワードは環境の値だけで渡す。
 *
 * @param command 命令と引数の並び
 * @param environment 環境の値（PGPASSWORD など）。引数には入れない
 * @param timeout 上限
 * @param stdoutTo 標準出力の書き先（なければ読み捨て）
 * @param stdinFrom 標準入力の読み元
 */
public record ToolCall(
    List<String> command,
    Map<String, String> environment,
    Duration timeout,
    @Nullable Path stdoutTo,
    @Nullable Path stdinFrom) {
  public ToolCall {
    command = List.copyOf(command);
    environment = Map.copyOf(environment);
  }

  /** 値を含めない文字（記録用）。 */
  @Override
  public String toString() {
    return "ToolCall[" + command.getFirst() + "]";
  }
}
