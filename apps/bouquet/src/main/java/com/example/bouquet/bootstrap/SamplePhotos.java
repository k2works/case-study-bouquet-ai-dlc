package com.example.bouquet.bootstrap;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;

/** 作り直しのデータの写真。実在の写真を使わず、色と図形からコードで作る（SD22、NFR8.6）。 */
final class SamplePhotos {

  private static final int WIDTH = 640;
  private static final int HEIGHT = 480;
  private static final int FLOWER = 90;

  private SamplePhotos() {}

  /** 赤い円をいくつか並べた、バラの花束に見立てた写真（JPEG）。 */
  static byte[] roses() {
    return draw(
        new Color(0xF4, 0xEC, 0xE6), new Color(0xC0, 0x22, 0x3A), new Color(0x3F, 0x7A, 0x3A));
  }

  /** 黄色の円をいくつか並べた、チューリップの花束に見立てた写真（JPEG）。 */
  static byte[] tulips() {
    return draw(
        new Color(0xE8, 0xF0, 0xF4), new Color(0xE8, 0xB0, 0x20), new Color(0x3F, 0x7A, 0x3A));
  }

  private static byte[] draw(Color background, Color flower, Color leaf) {
    BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setColor(background);
      graphics.fillRect(0, 0, WIDTH, HEIGHT);
      graphics.setColor(leaf);
      graphics.fillPolygon(
          new int[] {WIDTH / 2 - 60, WIDTH / 2 + 60, WIDTH / 2}, new int[] {300, 300, 460}, 3);
      graphics.setColor(flower);
      int[][] centers = {{240, 180}, {320, 150}, {400, 180}, {280, 250}, {360, 250}};
      for (int[] center : centers) {
        graphics.fillOval(center[0] - FLOWER / 2, center[1] - FLOWER / 2, FLOWER, FLOWER);
      }
    } finally {
      graphics.dispose();
    }
    return jpeg(image);
  }

  private static byte[] jpeg(BufferedImage image) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try {
      if (!ImageIO.write(image, "jpeg", bytes)) {
        throw new IllegalStateException("JPEG を書く部品がありません");
      }
    } catch (IOException failed) {
      throw new UncheckedIOException(failed);
    }
    return bytes.toByteArray();
  }
}
