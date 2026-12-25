package com.example.bouquet.productcatalog.domain;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.IIOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** 標準の部品（ImageIO）で JPEG と PNG の全体を読み解く。警告が出ても読めないとする（SD19、SC8）。 */
final class StandardImageDecoder implements ImageDecoder {

  static {
    // 読み解きの途中のものを、一時のファイルに書かない（NFR12.10）
    ImageIO.setUseCache(false);
  }

  @Override
  public void decode(byte[] bytes, PhotoDimensions dimensions) throws IOException {
    try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) {
        throw new IIOException("読み解く部品がありません");
      }
      read(readers.next(), input, dimensions);
    }
  }

  private static void read(ImageReader reader, ImageInputStream input, PhotoDimensions dimensions)
      throws IOException {
    AtomicBoolean warned = new AtomicBoolean();
    try {
      reader.addIIOReadWarningListener((source, warning) -> warned.set(true));
      reader.setInput(input, true, true);
      ImageReadParam param = reader.getDefaultReadParam();
      int step = ImageDecoder.subsampling(dimensions);
      param.setSourceSubsampling(step, step, 0, 0);
      reader.read(0, param);
    } finally {
      reader.dispose();
    }
    if (warned.get()) {
      throw new IIOException("読み解きで警告が出ました");
    }
  }
}
