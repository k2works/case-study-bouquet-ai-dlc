package com.example.bouquet;

import com.sun.tools.attach.AgentInitializationException;
import com.sun.tools.attach.AgentLoadException;
import com.sun.tools.attach.AttachNotSupportedException;
import com.sun.tools.attach.VirtualMachine;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** 組み立てた jar を、別のプログラムとして動かす。使う番号とフォルダーは、試験ごとに分ける。 */
public final class RunningApp implements AutoCloseable {

  private static final Duration LIMIT = Duration.ofSeconds(30);

  private final Process process;
  private final Path varDir;
  private final Path output;
  private final int port;

  private RunningApp(Process process, Path varDir, Path output, int port) {
    this.process = process;
    this.varDir = varDir;
    this.output = output;
    this.port = port;
  }

  /** 画面のアプリを起動し、受け付けを始めるまで待つ。 */
  public static RunningApp start(Path varDir, int port) {
    return start(varDir, port, Map.of());
  }

  /** 環境変数を足して起動し、受け付けを始めるまで待つ。 */
  public static RunningApp start(Path varDir, int port, Map<String, String> environment) {
    RunningApp app = launch(varDir, port, environment);
    long limit = System.nanoTime() + LIMIT.toNanos();
    while (!app.output().contains("開くアドレス")) {
      if (!app.process.isAlive() || System.nanoTime() > limit) {
        app.close();
        throw new AssertionError("アプリが起動しませんでした:\n" + app.output());
      }
      pause(100);
    }
    return app;
  }

  /** 起動だけして、待たずに返す。 */
  public static RunningApp launch(
      Path varDir, int port, Map<String, String> environment, String... arguments) {
    try {
      Path target = Path.of("target").toAbsolutePath();
      Path output = Files.createTempFile(target, "app-", ".log");
      List<String> command =
          new ArrayList<>(
              List.of(
                  Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                  "-Djdk.net.unixdomain.tmpdir=" + target,
                  // ファイルへ出すとき、Java は PC の文字の決まりを使う。英語の Windows（GitHub の CI）では日本語が化けるので、UTF-8 にそろえる
                  "-Dstdout.encoding=UTF-8",
                  "-Dstderr.encoding=UTF-8",
                  // 穏やかに止める道具（StopAgent）を、動いているアプリに警告なしで読み込ませる（Q35）
                  "-XX:+EnableDynamicAgentLoading",
                  "-jar",
                  System.getProperty("bouquet.test.jar")));
      command.addAll(List.of(arguments));
      ProcessBuilder builder =
          new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile());
      builder.environment().putAll(environment);
      builder.environment().put("BOUQUET_PORT", String.valueOf(port));
      builder.environment().put("BOUQUET_VAR_DIR", varDir.toString());
      Process process = builder.start();
      process.getOutputStream().close();
      return new RunningApp(process, varDir, output, port);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** 空いている番号を 1 つ選ぶ。 */
  public static int freePort() {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** このプログラムの番号（PID）。 */
  public long pid() {
    return process.pid();
  }

  /** 画面のアドレス。 */
  public String url(String address) {
    return "http://127.0.0.1:" + port + address;
  }

  /** 終わるのを待ち、終わり方の番号を返す。 */
  public int waitForExit() {
    try {
      if (!process.waitFor(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
        close();
        throw new AssertionError("終わりませんでした:\n" + output());
      }
      return process.exitValue();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  /**
   * 強制で止める前に、アプリを普通に終わらせる（Q35）。終わりの手順でデータのファイルが閉じるので、止めたあとすぐに開き直せる。
   * 終わるのを待ち、使っていたファイルが手放されてから、終わり方の番号を返す。
   */
  public int stop() {
    try {
      VirtualMachine machine = VirtualMachine.attach(String.valueOf(process.pid()));
      try {
        machine.loadAgent(StopAgent.jar().toString());
      } finally {
        machine.detach();
      }
    } catch (IOException e) {
      // アプリが終わり始めると、読み込みの答えを返す前につながりが切れることがある。終わり方の番号で確かめる
      if (!process.isAlive() && process.exitValue() != 0) {
        throw new AssertionError("穏やかに止められませんでした:\n" + output(), e);
      }
    } catch (AttachNotSupportedException | AgentLoadException | AgentInitializationException e) {
      close();
      throw new AssertionError("穏やかに止められませんでした:\n" + output(), e);
    }
    int exitValue = waitForExit();
    close();
    return exitValue;
  }

  /** 端末に出した文。 */
  public String output() {
    try {
      return new String(Files.readAllBytes(output), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * 自分が起動したプログラムだけを止め、使っていたファイルが手放されるまで待つ。
   *
   * <p>Windows では、プログラムが終わったと分かってから数ミリ秒の間、開いていたファイルを消せないことがある。
   */
  @Override
  public void close() {
    process.destroyForcibly().onExit().join();
    long limit = System.nanoTime() + LIMIT.toNanos();
    while (!filesAreReleased()) {
      if (System.nanoTime() > limit) {
        throw new AssertionError("終わったあとも、ファイルが開かれたままです: " + varDir);
      }
      pause(10);
    }
  }

  /** 開かれているファイルは名前を変えられないので、変えて戻せるかで見分ける。戻せなかったものは、次の回で戻す。 */
  private boolean filesAreReleased() {
    String mark = ".released";
    try (Stream<Path> paths = Files.walk(varDir)) {
      for (Path file : paths.filter(Files::isRegularFile).toList()) {
        String name = file.getFileName().toString();
        Path original = file.resolveSibling(name.replace(mark, ""));
        Path renamed = original.resolveSibling(original.getFileName() + mark);
        if (file.equals(original)) {
          Files.move(original, renamed);
        }
        Files.move(renamed, original);
      }
      return true;
    } catch (FileSystemException e) {
      return false;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void pause(int millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }
}
