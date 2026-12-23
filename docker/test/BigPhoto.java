import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.metadata.IIOMetadataNode;

/**
 * 受け付ける上限の 5,000 万画素の写真を作る。bouquet-test.sh だけが使う。
 *
 * <p>読むときに最もメモリを使う形にするため、JPEG は、少しずつ鮮明になる形で、色も間引かない。
 *
 * <p>使い方: java BigPhoto.java jpeg|png 置く場所
 */
public final class BigPhoto {
  private static final int WIDTH = 8_000;
  private static final int HEIGHT = 6_250;
  private static final long MAX_BYTES = 5 * 1024 * 1024;

  private BigPhoto() {}

  public static void main(String[] arguments) throws IOException {
    var format = arguments[0];
    var file = Path.of(arguments[1]);
    var writer = ImageIO.getImageWritersByFormatName(format).next();
    var image = smoothImage();
    var parameters = writer.getDefaultWriteParam();
    var type = ImageTypeSpecifier.createFromRenderedImage(image);
    var information = writer.getDefaultImageMetadata(type, parameters);
    if (format.equals("jpeg")) {
      parameters.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
      var name = information.getNativeMetadataFormatName();
      var tree = (IIOMetadataNode) information.getAsTree(name);
      var components = tree.getElementsByTagName("componentSpec");
      for (var i = 0; i < components.getLength(); i++) {
        var component = (IIOMetadataNode) components.item(i);
        component.setAttribute("HsamplingFactor", "1");
        component.setAttribute("VsamplingFactor", "1");
      }
      information.setFromTree(name, tree);
    } else {
      // PNG は、0 が最も小さくなる。
      parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      parameters.setCompressionQuality(0);
    }
    Files.deleteIfExists(file);
    try (var output = ImageIO.createImageOutputStream(file.toFile())) {
      writer.setOutput(output);
      writer.write(null, new IIOImage(image, null, information), parameters);
    } finally {
      writer.dispose();
    }
    check(format, Files.readAllBytes(file));
  }

  /** 5 MB に収まるように、なめらかに色が変わるだけの模様にする。 */
  private static BufferedImage smoothImage() {
    var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_3BYTE_BGR);
    var pixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
    var at = 0;
    for (var y = 0; y < HEIGHT; y++) {
      for (var x = 0; x < WIDTH; x++) {
        pixels[at++] = (byte) (x / 32);
        pixels[at++] = (byte) (y / 25);
        pixels[at++] = (byte) ((x + y) / 64);
      }
    }
    return image;
  }

  /** 作った写真が、確かめたい形になっていなければ、テストを始めない。 */
  private static void check(String format, byte[] bytes) {
    if (bytes.length > MAX_BYTES) {
      throw new IllegalStateException("5 MB を超えました: " + bytes.length);
    }
    if (!format.equals("jpeg")) {
      return;
    }
    for (var i = 2; i < bytes.length; ) {
      var marker = bytes[i + 1] & 0xFF;
      if (marker >= 0xC0 && marker <= 0xC2) {
        var isNotThinned = bytes[i + 11] == 0x11 && bytes[i + 14] == 0x11 && bytes[i + 17] == 0x11;
        if (marker != 0xC2 || !isNotThinned) {
          throw new IllegalStateException("少しずつ鮮明になる、間引かない形になっていません。");
        }
        return;
      }
      i += 2 + ((bytes[i + 2] & 0xFF) << 8 | bytes[i + 3] & 0xFF);
    }
    throw new IllegalStateException("縦と横が見つかりません。");
  }
}
