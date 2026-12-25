package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 組み立てた jar の中身（RD61、NFR7.39、Q8）。試験のために故障させる部品と、試験のひな型が、本番の jar に入らない。 */
@Tag("u8")
@DisplayName("組み立てた jar の中身")
class PackagedJarIT {

  @Test
  @DisplayName(
      "jar の中に、Breakable と Probe を含む名前と、templates/probe/ がない。読めていることを、2 つの受け付けの部品があることで確かめる")
  void leavesTestPartsOut() throws IOException {
    List<String> names;
    try (JarFile jar = new JarFile(Path.of(System.getProperty("bouquet.test.jar")).toFile())) {
      names = jar.stream().map(ZipEntry::getName).toList();
    }

    assertThat(names)
        .anyMatch(name -> name.endsWith("storefrontui/OrderPlacementController.class"))
        .anyMatch(name -> name.endsWith("staffui/PhoneOrderController.class"));
    assertThat(names)
        .noneMatch(name -> name.contains("Breakable"))
        .noneMatch(name -> name.contains("Probe"))
        .noneMatch(name -> name.contains("templates/probe/"));
  }
}
