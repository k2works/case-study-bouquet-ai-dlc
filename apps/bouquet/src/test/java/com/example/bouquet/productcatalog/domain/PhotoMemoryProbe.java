package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.TestPhotos;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 写真の確かめだけを行う、試験用の別の Java の処理（SC8、Q3）。
 *
 * <p>準備を終えたら「READY」と出し、1 行を受け取ったら写真を 1 枚確かめ、「DONE」と Java の中のメモリーの最大を出す。 もう 1 行を受け取ったら終わる。
 */
public final class PhotoMemoryProbe {

  private PhotoMemoryProbe() {}

  /**
   * 確かめる写真のファイルを 1 つ受け取る。
   *
   * @param arguments 写真のファイルの場所
   * @throws IOException 読めないとき
   */
  public static void main(String[] arguments) throws IOException {
    byte[] photo = Files.readAllBytes(Path.of(arguments[0]));
    PhotoCheck check = new PhotoCheck();
    // 読み解く部品を先に読み込み、確かめの準備を終える
    check.check(TestPhotos.jpeg(64, 48), false);
    check.check(TestPhotos.png(64, 48), false);
    check.check(TestPhotos.webpLossless(64, 48), false);
    System.gc();
    ManagementFactory.getMemoryPoolMXBeans().forEach(MemoryPoolMXBean::resetPeakUsage);
    BufferedReader input =
        new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    System.out.println("READY");
    System.out.flush();
    input.readLine();
    PhotoCheckResult result = check.check(photo, false);
    long heapPeak =
        ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(pool -> pool.getType() == MemoryType.HEAP)
            .mapToLong(pool -> pool.getPeakUsage().getUsed())
            .sum();
    System.out.println("DONE " + heapPeak + " " + (result instanceof PhotoCheckResult.Ok));
    System.out.flush();
    input.readLine();
  }
}
