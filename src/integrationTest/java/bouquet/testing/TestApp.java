package bouquet.testing;

import bouquet.BouquetApplication;
import bouquet.shared.database.DatabaseSettings;
import bouquet.shared.database.ObservedDataSource;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

/** テストから仕組みを起動する。本番と同じ組み立てを使い、時計だけを置き換える。 */
public final class TestApp implements AutoCloseable {
  private final ConfigurableApplicationContext context;

  private TestApp(ConfigurableApplicationContext context) {
    this.context = context;
  }

  /** 画面を除いた部品だけを起動する。 */
  public static TestApp withoutWeb(DatabaseSettings settings, Clock clock, String... properties) {
    return start(WebApplicationType.NONE, settings, clock, any -> {}, List.of(properties));
  }

  /** 画面を除いた部品だけを起動し、部品を置き換える。 */
  public static TestApp withoutWeb(
      DatabaseSettings settings,
      Clock clock,
      Consumer<GenericApplicationContext> replacement,
      String... properties) {
    return start(WebApplicationType.NONE, settings, clock, replacement, List.of(properties));
  }

  /** 画面を除いた部品だけを起動し、問い合わせの名前を queries に書き留める。 */
  public static TestApp recordingQueries(
      DatabaseSettings settings, Clock clock, List<String> queries, String... properties) {
    Consumer<GenericApplicationContext> replacement =
        target ->
            target.registerBean(
                "queryRecorder", BeanPostProcessor.class, () -> new QueryRecorder(queries));
    return start(WebApplicationType.NONE, settings, clock, replacement, List.of(properties));
  }

  /** 画面も含めて起動し、問い合わせの名前を queries に書き留める。 */
  public static TestApp webRecordingQueries(
      DatabaseSettings settings, Clock clock, List<String> queries, String... properties) {
    Consumer<GenericApplicationContext> replacement =
        target ->
            target.registerBean(
                "queryRecorder", BeanPostProcessor.class, () -> new QueryRecorder(queries));
    return start(WebApplicationType.SERVLET, settings, clock, replacement, List.of(properties));
  }

  /** 画面も含めて、空いている番号で起動する。 */
  public static TestApp web(DatabaseSettings settings, Clock clock, String... properties) {
    return web(settings, clock, any -> {}, properties);
  }

  /** 画面も含めて起動し、部品を置き換える。 */
  public static TestApp web(
      DatabaseSettings settings,
      Clock clock,
      Consumer<GenericApplicationContext> replacement,
      String... properties) {
    return start(WebApplicationType.SERVLET, settings, clock, replacement, List.of(properties));
  }

  private static TestApp start(
      WebApplicationType type,
      DatabaseSettings settings,
      Clock clock,
      Consumer<GenericApplicationContext> replacement,
      List<String> properties) {
    var isOwner = settings.username().equals(DatabaseSettings.OWNER);
    var arguments = new ArrayList<String>();
    arguments.add("--server.port=0");
    arguments.add("--bouquet.database.url=" + settings.url());
    arguments.add("--bouquet.database.user=" + (isOwner ? "owner" : "app"));
    arguments.add(
        (isOwner ? "--bouquet.database.owner-password=" : "--bouquet.database.app-password=")
            + settings.password());
    // この PC で使っている logs/ と photos/ には触らない。
    addUnlessGiven(arguments, properties, "bouquet.log-directory", "build/test-logs");
    addUnlessGiven(arguments, properties, "bouquet.photo-directory", "build/test-photos");
    // この PC の ledger/ にも触れない。
    addUnlessGiven(arguments, properties, "bouquet.ledger.directory", "build/test-ledger");
    properties.forEach(property -> arguments.add("--" + property));
    var context =
        new SpringApplicationBuilder(BouquetApplication.class)
            .web(type)
            .initializers((GenericApplicationContext target) -> {
              target.registerBean(
                  "testClock", Clock.class, () -> clock, definition -> definition.setPrimary(true));
              replacement.accept(target);
            })
            .run(arguments.toArray(String[]::new));
    return new TestApp(context);
  }

  private static void addUnlessGiven(
      List<String> arguments, List<String> properties, String name, String value) {
    if (properties.stream().noneMatch(property -> property.startsWith(name + "="))) {
      arguments.add("--" + name + "=" + value);
    }
  }

  public <T> T get(Class<T> type) {
    return context.getBean(type);
  }

  public ConfigurableApplicationContext context() {
    return context;
  }

  public int port() {
    return Integer.parseInt(context.getEnvironment().getRequiredProperty("local.server.port"));
  }

  @Override
  public void close() {
    context.close();
  }

  /** 仕組みが使うつなぎの外側で、問い合わせの名前を書き留める。 */
  private record QueryRecorder(List<String> queries) implements BeanPostProcessor {
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
      return bean instanceof ObservedDataSource source
          ? new ObservedDataSource(source, (name, time) -> queries.add(name))
          : bean;
    }
  }
}
