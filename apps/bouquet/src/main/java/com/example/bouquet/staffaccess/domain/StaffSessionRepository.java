package com.example.bouquet.staffaccess.domain;

import java.time.OffsetDateTime;
import java.util.Optional;

/** ログイン中の状態の保存先。 */
public interface StaffSessionRepository {

  /** 変換した印で、ログイン中の状態を探す。 */
  Optional<StaffSession> find(String sessionHash);

  /** ログイン中の状態を足す。 */
  void add(StaffSession session);

  /** 最後に操作した日時を進める。 */
  void updateLastOperatedAt(String sessionHash, OffsetDateTime lastOperatedAt);

  /** ログイン中の状態を消す。なければ何もしない。 */
  void delete(String sessionHash);

  /** 全員のログイン中の状態を消す。 */
  void deleteAll();

  /** 最後に操作した日時が threshold 以前の状態を、すべて消す。消した数を返す。 */
  int deleteOlderThan(OffsetDateTime threshold);

  /** そのスタッフのログイン中の状態を、すべて消す。消した数を返す。 */
  int deleteByLoginName(String loginName);
}
