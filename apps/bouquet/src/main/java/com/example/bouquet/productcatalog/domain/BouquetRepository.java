package com.example.bouquet.productcatalog.domain;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** 花束の保存先。写真の中身は、写真を返すときだけ読む（PD13）。 */
public interface BouquetRepository {

  /** すべての花束を、登録した順に返す（BR1.3）。写真の中身は読まない。 */
  List<Bouquet> findAll();

  /** 花束を 1 つ読む。なければ空。 */
  Optional<Bouquet> find(String bouquetId);

  /**
   * 花束と構成と写真を、いちばん後ろに足す。同じ送り直しの印の花束がすでにあれば、足さずに偽を返す（RD27）。
   *
   * @param photoBytes 写真の中身。写真がなければ空
   * @param submissionKey 送り直しの印。なければ空の文字
   */
  boolean add(Bouquet bouquet, Optional<byte[]> photoBytes, String submissionKey);

  /** 送り直しの印で、花束を探す（RD27）。 */
  Optional<Bouquet> findBySubmissionKey(String submissionKey);

  /** 花束の行を押さえて読む。消えていれば空。呼んだ側のひとまとまりの中でだけ使う（RD23）。 */
  Optional<Bouquet> lock(String bouquetId, Optional<Duration> wait);

  /** 押さえた花束を書き換える。構成は入れ替える。写真は、中身があれば取り替え、bouquet の写真がなければ除き、どちらでもなければ説明だけを書き換える。 */
  void update(Bouquet bouquet, Optional<byte[]> photoBytes);

  /** 押さえた花束を、構成と写真と一緒に消す。 */
  void remove(String bouquetId);

  /** 写真の中身を読む。花束か写真がなければ空。 */
  Optional<byte[]> photoBytes(String bouquetId);

  /** 花材を構成に入れている花束の名前を、登録した順に返す。 */
  List<String> namesUsing(String materialId);
}
