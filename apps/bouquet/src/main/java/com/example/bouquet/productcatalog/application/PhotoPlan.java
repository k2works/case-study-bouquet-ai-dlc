package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.BouquetPhoto;
import com.example.bouquet.productcatalog.domain.PhotoCheckResult;
import com.example.bouquet.productcatalog.domain.PhotoDescription;
import com.example.bouquet.shared.FieldError;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 写真の扱いから決めた、保存する写真（BR20.3、BR20.4）。
 *
 * @param photo 保存したあとの写真の、中身を除いた内容。写真がなくなるなら空
 * @param bytes 書く写真の中身。取り替えないなら空
 * @param errors 写真の欄の誤り
 */
record PhotoPlan(Optional<BouquetPhoto> photo, Optional<byte[]> bytes, List<FieldError> errors) {

  /** 並びを写して持つ。 */
  PhotoPlan {
    errors = List.copyOf(errors);
  }

  /**
   * 写真の扱いを、今の写真と、確かめた結果に当てはめる。
   *
   * @param input 届いた写真の扱い
   * @param current 今の写真。登録では空
   * @param checked 取り替える中身を確かめた結果。中身がなければ空
   */
  static PhotoPlan of(
      PhotoInput input, Optional<BouquetPhoto> current, Optional<PhotoCheckResult> checked) {
    if (input.change() == PhotoInput.Change.REMOVE) {
      return new PhotoPlan(Optional.empty(), Optional.empty(), List.of());
    }
    if (input.change() == PhotoInput.Change.KEEP) {
      return kept(input.description(), current);
    }
    return replaced(input, checked);
  }

  /** 今の写真を残す。説明が届いていれば、説明だけを直す。 */
  private static PhotoPlan kept(String description, Optional<BouquetPhoto> current) {
    if (current.isEmpty() || description == null) {
      return new PhotoPlan(current, Optional.empty(), List.of());
    }
    BouquetPhoto photo = current.get();
    return new PhotoPlan(
        Optional.of(
            new BouquetPhoto(
                photo.format(),
                photo.byteSize(),
                photo.width(),
                photo.height(),
                PhotoDescription.strip(description))),
        Optional.empty(),
        PhotoDescription.validate(description, true));
  }

  /** 新しい写真に取り替える。中身がなければ写真の欄を required にする（BR20.5）。 */
  private static PhotoPlan replaced(PhotoInput input, Optional<PhotoCheckResult> checked) {
    List<FieldError> errors = new ArrayList<>();
    Optional<BouquetPhoto> photo = Optional.empty();
    if (checked.isEmpty()) {
      errors.add(FieldError.required(FieldError.PHOTO));
    } else if (checked.get() instanceof PhotoCheckResult.Ok ok) {
      photo =
          Optional.of(
              new BouquetPhoto(
                  ok.format(),
                  input.bytes().length,
                  ok.width(),
                  ok.height(),
                  PhotoDescription.strip(input.description())));
    } else {
      errors.addAll(((PhotoCheckResult.Invalid) checked.get()).errors());
    }
    errors.addAll(PhotoDescription.validate(input.description(), true));
    return new PhotoPlan(photo, photo.map(_ -> input.bytes()), errors);
  }
}
