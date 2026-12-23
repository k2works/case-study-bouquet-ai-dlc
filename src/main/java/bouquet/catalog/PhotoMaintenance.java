package bouquet.catalog;

import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 写真の置き場所の世話。画面を動かすときだけ働き、この PC の命令では働かない。 */
@Component
@ConditionalOnWebApplication
@EnableScheduling
class PhotoMaintenance {
  private static final Logger LOG = LoggerFactory.getLogger(PhotoMaintenance.class);

  private final PhotoDirectory directory;
  private final PhotoCleanup cleanup;

  PhotoMaintenance(PhotoDirectory directory, PhotoCleanup cleanup) {
    this.directory = directory;
    this.cleanup = cleanup;
  }

  /** 書けなくても起動は続ける。写真のほかの仕事は続けられるためである（NFR9.6）。 */
  @EventListener(ApplicationReadyEvent.class)
  void prepareDirectory() {
    try {
      directory.prepare();
    } catch (IOException e) {
      LOG.atWarn()
          .addKeyValue("event", "photo.storage-unavailable")
          .setCause(e)
          .log("写真の置き場所に書けません。");
    }
  }

  @Scheduled(initialDelayString = "PT1M", fixedRateString = "PT24H")
  void cleanUp() {
    cleanup.run();
  }
}
