package com.example.bouquet;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/**
 * 試験で動かしたアプリを、普通に終わらせるための道具（Q35）。
 *
 * <p>{@link RunningApp#stop()} が、動いているアプリにこの道具を読み込ませる。読み込まれると、アプリの中で {@code System.exit(0)}
 * を呼び、終わりの手順（Spring の後片付けと、データのファイルを閉じること）を動かす。本番の jar には入らない。
 */
public final class StopAgent {

  private static final String CLASS_FILE = "com/example/bouquet/StopAgent.class";

  private StopAgent() {}

  /**
   * 読み込まれたときに、アプリを番号 0 で終わらせる。読み込ませた側への答えを先に返せるよう、別の流れで終わらせる。
   *
   * @param arguments 使わない
   */
  public static void agentmain(String arguments) {
    Thread stopping = new Thread(() -> System.exit(0), "bouquet-test-stop");
    stopping.start();
  }

  /** この道具だけを入れた jar を、試験の作業の場所に作り、その場所を返す。 */
  static Path jar() {
    Path jar = Path.of("target", "stop-agent.jar").toAbsolutePath();
    Manifest manifest = new Manifest();
    manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
    manifest.getMainAttributes().putValue("Agent-Class", StopAgent.class.getName());
    try (OutputStream file = Files.newOutputStream(jar);
        JarOutputStream out = new JarOutputStream(file, manifest);
        InputStream classFile = StopAgent.class.getClassLoader().getResourceAsStream(CLASS_FILE)) {
      if (classFile == null) {
        throw new IllegalStateException("道具のクラスが見つかりません: " + CLASS_FILE);
      }
      out.putNextEntry(new JarEntry(CLASS_FILE));
      classFile.transferTo(out);
      out.closeEntry();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return jar;
  }
}
