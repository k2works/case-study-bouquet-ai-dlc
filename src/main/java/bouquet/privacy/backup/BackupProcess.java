package bouquet.privacy.backup;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * pg_dump と pg_restore の起動を、この 1 か所にまとめる（引数の並びで渡し、シェルを通さない。NFR4.16）。
 *
 * <p>書き出しは標準出力を控えのファイルにつなぎ、目次は標準入力から読む。パスワードは環境の値だけで渡す。
 */
final class BackupProcess {
  private final ToolRunner runner;

  BackupProcess(ToolRunner runner) {
    this.runner = runner;
  }

  /** 時点の印を指定して書き出す。優先度を下げる。 */
  ToolResult dump(Endpoint endpoint, String snapshot, Path partial, Duration timeout)
      throws IOException, InterruptedException {
    return runner.run(
        new ToolCall(
            List.of(
                "nice",
                "-n",
                "10",
                "pg_dump",
                "--format=custom",
                "--compress=zstd:1",
                "--snapshot=" + snapshot),
            endpoint.environment(),
            timeout,
            partial,
            null));
  }

  /** 控えの目次を、リストのファイルに書き出す。 */
  ToolResult list(Path dump, Path listing, Duration timeout)
      throws IOException, InterruptedException {
    return runner.run(
        new ToolCall(List.of("pg_restore", "--list"), Map.of(), timeout, listing, dump));
  }
}
