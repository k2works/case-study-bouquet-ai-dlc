package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/** まとまりの境目（logical-components.md）に反する依存と、依存の輪がないことを確かめます。 */
@Tag("u1")
class ModuleBoundaryTest {

  private final ApplicationModules modules = ApplicationModules.of(BouquetApplication.class);

  @Test
  void まとまりは_11_個である() {
    assertThat(modules.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
        .containsExactlyInAnyOrder(
            "shared",
            "accounts",
            "catalog",
            "ordering",
            "inventory",
            "projection",
            "storefront",
            "staffconsole",
            "web",
            "tool",
            "demo");
  }

  @Test
  void 使ってよい相手だけに依存し_輪がない() {
    assertThat(modules.detectViolations().getMessages()).isEmpty();
  }
}
