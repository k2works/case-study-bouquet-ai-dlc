package bouquet.staffweb;

import bouquet.shared.ServiceFlag;
import bouquet.shared.database.HealthProbe;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 動いているかの確かめ（NFR10.3）。UP か DOWN だけを返す。休止の間は、保存場所に触れず「UP suspended」を返す。 */
@RestController
class HealthController {
  private final HealthProbe probe;
  private final ServiceFlag flag;

  HealthController(HealthProbe probe, ServiceFlag flag) {
    this.probe = probe;
    this.flag = flag;
  }

  @GetMapping(path = StaffGateFilter.LIVE, produces = MediaType.TEXT_PLAIN_VALUE)
  String live() {
    return "UP";
  }

  @GetMapping(path = StaffGateFilter.READY, produces = MediaType.TEXT_PLAIN_VALUE)
  ResponseEntity<String> ready() {
    if (flag.isSuspended()) {
      return ResponseEntity.ok("UP suspended");
    }
    return probe.isReady() ? ResponseEntity.ok("UP") : ResponseEntity.status(503).body("DOWN");
  }
}
