package com.example.bouquet.account.domain.model.account;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.util.List;
import java.util.Optional;

/**
 * アカウントリポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface AccountRepository {

    /** 新しいアカウントを保存し、採番された ID を持つアカウントを返す。ログイン ID が使われていれば重複を示す。 */
    Account save(Account account);

    /** アカウントの変更（失敗の回数、ロック、OTP、リカバリコード）を保存する。バージョンで楽観ロックの確認もする。 */
    void update(Account account);

    Optional<Account> findById(AccountId id);

    /** 行をロックして読む。失敗の回数や OTP の更新を直列にする。 */
    Optional<Account> findByIdForUpdate(AccountId id);

    /** 行をロックして読む。認証の確認の前に使い、失敗の回数の更新を直列にする。 */
    Optional<Account> findByLoginIdForUpdate(LoginId loginId);

    Optional<Account> findByLoginId(LoginId loginId);

    /** ログイン ID の昇順。 */
    List<Account> findAll();

    boolean existsByLoginId(LoginId loginId);
}
