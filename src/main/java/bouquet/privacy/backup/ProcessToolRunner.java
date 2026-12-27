package bouquet.privacy.backup;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** 外の命令を、引数の並びで起動する（シェルを通さない）。標準エラーは 4 KB だけ残し、残りは読み捨てる。 */
@Component
public class ProcessToolRunner implements ToolRunner {
  static final int STDERR_LIMIT = 4096;

  @Override
  public ToolResult run(ToolCall call) throws IOException, InterruptedException {
    var builder = new ProcessBuilder(call.command());
    builder.environment().putAll(call.environment());
    builder.redirectInput(
        ProcessBuilder.Redirect.from(
            call.stdinFrom() == null ? Path.of("/dev/null").toFile() : call.stdinFrom().toFile()));
    builder.redirectOutput(
        call.stdoutTo() == null
            ? ProcessBuilder.Redirect.DISCARD
            : ProcessBuilder.Redirect.to(call.stdoutTo().toFile()));
    var process = builder.start();
    var captured = new ByteArrayOutputStream();
    var reader = Thread.ofVirtual().start(() -> drain(process.getErrorStream(), captured));
    var finished = process.waitFor(call.timeout().toMillis(), TimeUnit.MILLISECONDS);
    if (!finished) {
      process.destroyForcibly();
      process.waitFor(5, TimeUnit.SECONDS);
    }
    reader.join(2_000);
    var text = captured.toString(StandardCharsets.UTF_8);
    return finished
        ? new ToolResult(process.exitValue(), text, false)
        : new ToolResult(-1, text, true);
  }

  private static void drain(InputStream input, ByteArrayOutputStream captured) {
    var buffer = new byte[1024];
    try (input) {
      int read;
      while ((read = input.read(buffer)) >= 0) {
        synchronized (captured) {
          var room = STDERR_LIMIT - captured.size();
          if (room > 0) {
            captured.write(buffer, 0, Math.min(room, read));
          }
        }
      }
    } catch (IOException e) {
      // 読めなくなったら、そこまでを使う。
    }
  }
}
