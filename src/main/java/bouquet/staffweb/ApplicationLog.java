package bouquet.staffweb;

import bouquet.shared.BusinessCalendar;
import bouquet.shared.logging.LogRetention;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** 起動と停止の記録。 */
@Component
class ApplicationLog implements SmartLifecycle {
  private static final Logger LOG = LoggerFactory.getLogger(ApplicationLog.class);

  private final BuildProperties build;
  private final BusinessCalendar calendar;
  private final Environment environment;
  private final LogRetention retention;
  private final String address;
  private volatile long stoppingSince;
  private volatile boolean isRunning;

  ApplicationLog(
      BuildProperties build,
      BusinessCalendar calendar,
      Environment environment,
      LogRetention retention,
      @Value("${server.address}") String address) {
    this.retention = retention;
    this.build = build;
    this.calendar = calendar;
    this.environment = environment;
    this.address = address;
  }

  @EventListener(ApplicationReadyEvent.class)
  void logStart() {
    LOG.atInfo()
        .addKeyValue("event", "app.started")
        .addKeyValue("version", build.getVersion())
        .addKeyValue("businessDate", calendar.isSpecified() ? calendar.today().toString() : "本当の日付")
        .addKeyValue("address", address + ":" + environment.getProperty("local.server.port"))
        .log("起動しました。");
    retention.deleteOldFiles();
  }

  @EventListener(ContextClosedEvent.class)
  void beginStop() {
    stoppingSince = System.nanoTime();
  }

  @Override
  public void start() {
    isRunning = true;
  }

  /** 待ち受けをやめ、途中の要求を待った後に呼ばれる。 */
  @Override
  public void stop() {
    isRunning = false;
    LOG.atInfo()
        .addKeyValue("event", "app.stopped")
        .addKeyValue(
            "durationMillis", Duration.ofNanos(System.nanoTime() - stoppingSince).toMillis())
        .log("停止しました。");
  }

  @Override
  public boolean isRunning() {
    return isRunning;
  }

  /** 記録の部品だけを後に残して、最後に止まる。 */
  @Override
  public int getPhase() {
    return Integer.MIN_VALUE + 100;
  }
}
