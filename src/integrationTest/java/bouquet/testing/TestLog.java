package bouquet.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 動作の記録のファイルを読んだもの。1 行が 1 件の JSON。 */
public record TestLog(String text) {
  private static final JsonMapper JSON = new JsonMapper();

  /** その場所にある、すべての記録を読む。 */
  public static TestLog read(Path directory) throws IOException {
    var text = new StringBuilder();
    try (var files = Files.list(directory)) {
      for (var file : files.sorted().toList()) {
        text.append(Files.readString(file));
      }
    }
    return new TestLog(text.toString().strip());
  }

  /** 出来事の名前が prefix で始まる行。 */
  public List<JsonNode> events(String prefix) {
    var found = new ArrayList<JsonNode>();
    for (var line : text.lines().toList()) {
      var json = JSON.readTree(line);
      var event = json.get("event");
      if (event != null && event.asString().startsWith(prefix)) {
        found.add(json);
      }
    }
    return found;
  }

  public JsonNode last(String prefix) {
    return events(prefix).getLast();
  }
}
