package com.example.bouquet.productcatalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfPhotos;
import com.example.bouquet.PerfReport;
import com.example.bouquet.TestPhotos;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 写真 1 枚の確かめで増えるメモリー（SC8、NFR2.9）。ふだんの検査には入れず、bouquet:perf で動かす。 */
@DisplayName("写真の確かめで使うメモリー")
class PhotoMemoryPerf {

  private static final long LIMIT_BYTES = 64L * 1024 * 1024;
  private static final int ROUNDS = 3;
  private static final double MEGABYTE = 1024.0 * 1024;

  @TempDir Path workDir;

  private final PerfReport report = new PerfReport();

  @Test
  @DisplayName("アプリと同じ -Xmx512m の別の処理で、形式ごとに 3 回確かめ、1 枚で増えるワーキングセットが 64 MB 以下になる")
  void staysWithinSixtyFourMegabytes() throws IOException {
    // 値は、確かめの結果として受け付けるか。上限を超える写真は、読み解かずに断ることも測る
    Map<String, Supplier<byte[]>> accepted = new LinkedHashMap<>();
    accepted.put("JPEG 5,000 万画素", PerfPhotos::largeJpeg);
    accepted.put("プログレッシブの JPEG 1,000 万画素（上限）", PerfPhotos::largeProgressiveJpeg);
    accepted.put("PNG 5,000 万画素", PerfPhotos::largePng);
    accepted.put("WebP（組み立て）", () -> TestPhotos.webpLossless(7_000, 7_000));
    Map<String, Supplier<byte[]>> refused = new LinkedHashMap<>();
    refused.put(
        "断る写真：プログレッシブの JPEG 5,000 万画素",
        () -> PerfPhotos.progressiveJpeg(PerfPhotos.LARGE_WIDTH, PerfPhotos.LARGE_HEIGHT));
    List<String> over = new ArrayList<>();
    measureAll(accepted, true, over);
    measureAll(refused, false, over);
    report.note("別の処理は -Xmx512m で起こし、ワーキングセットを 10 ミリ秒ごとに読んだ。上限は 64 MB");
    report.write("photo-memory.md", "写真の確かめで使うメモリー（SC8、NFR2.9）");
    assertThat(over).isEmpty();
  }

  private int photoNumber;

  /** 写真ごとに 3 回測り、結果を残す。64 MB を超えた写真の名前を over に足す。 */
  private void measureAll(Map<String, Supplier<byte[]>> photos, boolean expected, List<String> over)
      throws IOException {
    for (Map.Entry<String, Supplier<byte[]>> photo : photos.entrySet()) {
      Path file = workDir.resolve("photo-" + photoNumber++);
      byte[] bytes = photo.getValue().get();
      Files.write(file, bytes);
      long largest = 0;
      long heap = 0;
      boolean startupPeak = false;
      for (int round = 0; round < ROUNDS; round++) {
        Measured measured = measure(file);
        largest = Math.max(largest, measured.growth());
        heap = Math.max(heap, measured.heapPeak());
        startupPeak |= measured.startupPeak();
        assertThat(measured.accepted()).as(photo.getKey()).isEqualTo(expected);
      }
      report.note(
          "%s（%,d バイト）：1 枚で増えた最大 %.1f MB、Java の中のメモリーの最大 %.1f MB%s"
              .formatted(
                  photo.getKey(),
                  bytes.length,
                  largest / MEGABYTE,
                  heap / MEGABYTE,
                  startupPeak ? "（起動のときのピークの方が高い回があった）" : ""));
      if (largest > LIMIT_BYTES) {
        over.add(photo.getKey());
      }
    }
  }

  private record Measured(long growth, long heapPeak, boolean startupPeak, boolean accepted) {}

  /** SC8 の 1 から 6 の手順で、1 回測る。 */
  private Measured measure(Path file) throws IOException {
    Process probe =
        new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx512m",
                "-cp",
                System.getProperty("java.class.path"),
                PhotoMemoryProbe.class.getName(),
                file.toString())
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start();
    Sampler sampler = Sampler.start(probe.pid());
    try (BufferedReader output =
            new BufferedReader(
                new InputStreamReader(probe.getInputStream(), StandardCharsets.UTF_8));
        Writer input =
            new java.io.OutputStreamWriter(probe.getOutputStream(), StandardCharsets.UTF_8)) {
      assertThat(output.readLine()).isEqualTo("READY");
      long[] before = sampler.next();
      sampler.watch();
      input.write("go\n");
      input.flush();
      String[] done = output.readLine().split(" ");
      long largest = sampler.largest();
      long[] after = sampler.next();
      input.write("exit\n");
      input.flush();
      long growth = Math.max(largest, after[1]) - before[0];
      return new Measured(
          growth, Long.parseLong(done[1]), before[1] == after[1], Boolean.parseBoolean(done[2]));
    } finally {
      probe.destroy();
      try {
        probe.waitFor(10, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      sampler.stop();
    }
  }

  /** PowerShell で、別の処理の今のワーキングセットとピークを、10 ミリ秒ごとに読む。 */
  private static final class Sampler {

    private final Process powershell;
    private final AtomicReference<long[]> latest = new AtomicReference<>();
    private volatile long largest;
    private volatile boolean watching;
    private final Thread reader;

    private Sampler(Process powershell) {
      this.powershell = powershell;
      reader = Thread.ofPlatform().daemon().start(this::read);
    }

    static Sampler start(long pid) {
      String script =
          "$p=[System.Diagnostics.Process]::GetProcessById("
              + pid
              + ");"
              + "while(-not $p.HasExited){$p.Refresh();"
              + "[Console]::Out.WriteLine(\"$($p.WorkingSet64) $($p.PeakWorkingSet64)\");"
              + "[Console]::Out.Flush();Start-Sleep -Milliseconds 10}";
      try {
        return new Sampler(
            // 引用符を含む文を、Windows の引数の決まりに左右されずに渡すため、符号にして渡す
            new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-EncodedCommand",
                    Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE)))
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start());
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }

    private void read() {
      try (BufferedReader lines =
          new BufferedReader(
              new InputStreamReader(powershell.getInputStream(), StandardCharsets.US_ASCII))) {
        for (String line = lines.readLine(); line != null; line = lines.readLine()) {
          String[] values = line.trim().split(" ");
          long[] sample = {Long.parseLong(values[0]), Long.parseLong(values[1])};
          latest.set(sample);
          if (watching) {
            largest = Math.max(largest, sample[0]);
          }
        }
      } catch (IOException | NumberFormatException e) {
        // 処理が終わると、読む元もなくなる
      }
    }

    /** 今より後に読んだ値を待って返す。 */
    long[] next() {
      long[] seen = latest.get();
      long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
      while (latest.get() == seen || latest.get() == null) {
        if (System.nanoTime() > limit) {
          throw new AssertionError("ワーキングセットを読めませんでした");
        }
        Thread.onSpinWait();
      }
      return latest.get();
    }

    void watch() {
      largest = 0;
      watching = true;
    }

    long largest() {
      watching = false;
      return largest;
    }

    void stop() {
      powershell.destroy();
      try {
        reader.join(TimeUnit.SECONDS.toMillis(10));
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
