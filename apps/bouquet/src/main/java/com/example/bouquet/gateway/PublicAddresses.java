package com.example.bouquet.gateway;

import com.example.bouquet.staffui.StaffAddresses;
import com.example.bouquet.storefrontui.StorefrontAddresses;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/** ログインなしで開けるアドレス。ここにないアドレスは、すべて断る（SD1）。 */
public final class PublicAddresses {

  /** ログインなしで開けるアドレスの一覧。足すのは、ここだけにする。 */
  public static final List<String> ALL =
      Stream.concat(
              StorefrontAddresses.ALL.stream(),
              Stream.of(StaffAddresses.LOGIN, ErrorScreenController.ADDRESS, "/assets/**"))
          .toList();

  private final List<RequestMatcher> matchers;

  /** 開けるアドレスの形を受け取る。 */
  public PublicAddresses(List<String> patterns) {
    matchers =
        patterns.stream()
            .<RequestMatcher>map(PathPatternRequestMatcher.withDefaults()::matcher)
            .toList();
  }

  boolean contains(HttpServletRequest request) {
    return matchers.stream().anyMatch(matcher -> matcher.matches(request));
  }
}
