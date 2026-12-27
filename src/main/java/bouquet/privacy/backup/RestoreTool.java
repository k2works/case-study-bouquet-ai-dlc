package bouquet.privacy.backup;

import bouquet.shared.database.DatabaseSettings;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * pg_restore
 * の起動（引数の並びで渡し、シェルを通さない。パスワードは環境の値だけ。NFR4.16）。取り込みの接続だけに、取り込みを速くする設定を渡す（reliability-design.md の
 * 8.4）。
 */
@Component
public class RestoreTool {
  /** 取り込みの上限（NFR1.55 の 15 分の倍）。 */
  static final Duration LIMIT = Duration.ofMinutes(30);

  private static final String OPTIONS = "-c maintenance_work_mem=128MB -c synchronous_commit=off";

  private final ToolRunner runner;

  public RestoreTool(ToolRunner runner) {
    this.runner = runner;
  }

  /**
   * 控えを今の保存場所に取り込む。同じ名前の物は入れ替える。失敗の標準エラーは返すだけで、記録には出さない。
   *
   * @param jobs 並べて取り込む数
   */
  public ToolResult restore(DatabaseSettings owner, Path dump, int jobs, Duration timeout)
      throws IOException, InterruptedException {
    var environment = new java.util.LinkedHashMap<String, String>(Endpoint.of(owner).environment());
    environment.put("PGOPTIONS", OPTIONS);
    return runner.run(
        new ToolCall(
            List.of(
                "pg_restore",
                "--clean",
                "--if-exists",
                "--exit-on-error",
                "--no-owner",
                "-j",
                Integer.toString(jobs),
                "--dbname=" + Endpoint.of(owner).database(),
                dump.toString()),
            Map.copyOf(environment),
            timeout,
            null,
            null));
  }
}
