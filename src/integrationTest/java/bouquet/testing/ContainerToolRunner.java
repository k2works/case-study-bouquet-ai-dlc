package bouquet.testing;

import bouquet.privacy.backup.ProcessToolRunner;
import bouquet.privacy.backup.ToolCall;
import bouquet.privacy.backup.ToolResult;
import bouquet.privacy.backup.ToolRunner;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * 試験で、保存場所の入れ物の中の pg_dump と pg_restore を使う {@link ToolRunner}。この PC の pg_dump は zstd を持たないため。
 *
 * <p>docker exec -i で動かし、標準入出力はこの PC のファイルにつなぐ。つなぎ先は入れ物の中の localhost:5432 に替える。パスワードは環境の値だけで渡す。
 * 呼ばれた命令を記録し、失敗や遅れを差し込める。
 */
public final class ContainerToolRunner implements ToolRunner {
  private final String containerId;
  private final ProcessToolRunner delegate = new ProcessToolRunner();
  private final List<ToolCall> calls = new CopyOnWriteArrayList<>();

  private volatile @Nullable Consumer<ToolCall> before;
  private volatile @Nullable String failTool;
  private volatile String failStderr = "";
  private volatile @Nullable String timeoutTool;
  private volatile Duration delay = Duration.ZERO;
  private volatile @Nullable String delayTool;

  public ContainerToolRunner(String containerId) {
    this.containerId = containerId;
  }

  /** 命令の前に呼ぶ処理（時点の印の確かめのため、保存場所を書き換える）。 */
  public ContainerToolRunner before(Consumer<ToolCall> action) {
    this.before = action;
    return this;
  }

  /** 指定の道具（pg_dump、pg_restore）を、終了番号 1 で失敗させる。 */
  public ContainerToolRunner failing(String tool, String stderr) {
    this.failTool = tool;
    this.failStderr = stderr;
    return this;
  }

  /** 指定の道具が、上限を超えて止められた結果を返させる。 */
  public ContainerToolRunner timingOut(String tool) {
    this.timeoutTool = tool;
    return this;
  }

  /** 指定の道具の終わりを遅らせる。 */
  public ContainerToolRunner delaying(String tool, Duration time) {
    this.delayTool = tool;
    this.delay = time;
    return this;
  }

  public List<ToolCall> calls() {
    return List.copyOf(calls);
  }

  public static String toolOf(ToolCall call) {
    return call.command().stream()
        .filter(part -> part.equals("pg_dump") || part.equals("pg_restore"))
        .findFirst()
        .orElse(call.command().getFirst());
  }

  @Override
  public ToolResult run(ToolCall call) throws IOException, InterruptedException {
    calls.add(call);
    var action = before;
    if (action != null) {
      action.accept(call);
    }
    var tool = toolOf(call);
    if (tool.equals(delayTool)) {
      Thread.sleep(delay);
    }
    if (tool.equals(failTool)) {
      return new ToolResult(1, failStderr, false);
    }
    if (tool.equals(timeoutTool)) {
      return new ToolResult(-1, "", true);
    }
    var command = new ArrayList<String>(List.of("docker", "exec", "-i"));
    var environment = new HashMap<String, String>();
    for (Map.Entry<String, String> entry : call.environment().entrySet()) {
      switch (entry.getKey()) {
        case "PGHOST" -> command.addAll(List.of("-e", "PGHOST=localhost"));
        case "PGPORT" -> command.addAll(List.of("-e", "PGPORT=5432"));
        default -> {
          command.addAll(List.of("-e", entry.getKey()));
          environment.put(entry.getKey(), entry.getValue());
        }
      }
    }
    command.add(containerId);
    var tail = new ArrayList<String>(call.command());
    var stdin = call.stdinFrom();
    // 入れ物の中からはこの PC のパスが見えない。控えのパスは標準入力につなぎ、並べる数（-j）は外す。
    for (var part : List.copyOf(tail)) {
      if (tool.equals("pg_restore")
          && part.endsWith(".dump")
          && java.nio.file.Files.isRegularFile(java.nio.file.Path.of(part))) {
        stdin = java.nio.file.Path.of(part);
        tail.remove(part);
        var jobs = tail.indexOf("-j");
        if (jobs >= 0) {
          tail.remove(jobs);
          tail.remove(jobs);
        }
      }
    }
    command.addAll(tail);
    return delegate.run(new ToolCall(command, environment, call.timeout(), call.stdoutTo(), stdin));
  }
}
