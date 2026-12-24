package bouquet.web;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** 登録された入口の一覧。 */
@Component
public class Routes {
  private static final String UNKNOWN = "(登録のない入口)";

  private final ObjectProvider<RequestMappingHandlerMapping> mappings;
  private volatile @Nullable List<Route> routes;

  private record Route(PathPattern pattern, boolean isScreen) {}

  Routes(ObjectProvider<RequestMappingHandlerMapping> mappings) {
    this.mappings = mappings;
  }

  /** 入口の決まった名前（例 /items/{itemCode}/forecast）。頼まれた場所の文字は返さない。 */
  public String nameOf(String path) {
    if (path.startsWith(Paths.ASSETS)) {
      return Paths.ASSETS + "**";
    }
    var container = PathContainer.parsePath(path);
    return routes().stream()
        .map(Route::pattern)
        .filter(pattern -> pattern.matches(container))
        .findFirst()
        .map(PathPattern::getPatternString)
        .orElse(UNKNOWN);
  }

  /** 登録された画面（社内の Screen か、得意先の CustomerScreen）か。 */
  public boolean isScreen(String path) {
    var container = PathContainer.parsePath(path);
    return routes().stream()
        .anyMatch(route -> route.isScreen() && route.pattern().matches(container));
  }

  /** 登録されたすべての入口の経路。取り違えの確かめに使う。 */
  public List<String> patterns() {
    return routes().stream().map(route -> route.pattern().getPatternString()).toList();
  }

  private List<Route> routes() {
    var known = routes;
    if (known == null) {
      var parser = new PathPatternParser();
      known =
          mappings.getObject().getHandlerMethods().entrySet().stream()
              .flatMap(entry -> {
                var isScreen =
                    AnnotatedElementUtils.hasAnnotation(
                        entry.getValue().getMethod(), ScreenMark.class);
                return entry.getKey().getPatternValues().stream()
                    .map(pattern -> new Route(parser.parse(pattern), isScreen));
              })
              .sorted((one, other) -> one.pattern().compareTo(other.pattern()))
              .toList();
      routes = known;
    }
    return known;
  }
}
