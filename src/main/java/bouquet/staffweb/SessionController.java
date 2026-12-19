package bouquet.staffweb;

import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 切れる前の知らせが使う、残り時間と「続ける」（BR3.8）。 */
@RestController
class SessionController {

  /** ログインが切れるまでの秒数。 */
  @GetMapping(path = StaffGateFilter.REMAINING, produces = MediaType.TEXT_PLAIN_VALUE)
  String remaining(@RequestAttribute(StaffGateFilter.REMAINING_TIME) Duration remaining) {
    return String.valueOf(remaining.toSeconds());
  }

  /** 関門を通ったときに、期限が延びている。 */
  @PostMapping(StaffGateFilter.EXTEND)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void extend() {}
}
