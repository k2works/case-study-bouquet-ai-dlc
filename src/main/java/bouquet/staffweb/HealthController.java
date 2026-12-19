package bouquet.staffweb;

import bouquet.shared.database.HealthProbe;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 動いているかの確かめ（NFR10.3）。UP か DOWN だけを返す。 */
@RestController
class HealthController {
  private final HealthProbe probe;

  HealthController(HealthProbe probe) {
    this.probe = probe;
  }

  @GetMapping(path = StaffGateFilter.LIVE, produces = MediaType.TEXT_PLAIN_VALUE)
  String live() {
    return "UP";
  }

  @GetMapping(path = StaffGateFilter.READY, produces = MediaType.TEXT_PLAIN_VALUE)
  ResponseEntity<String> ready() {
    return probe.isReady() ? ResponseEntity.ok("UP") : ResponseEntity.status(503).body("DOWN");
  }
}
