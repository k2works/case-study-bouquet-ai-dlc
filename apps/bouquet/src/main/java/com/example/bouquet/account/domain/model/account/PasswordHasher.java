package com.example.bouquet.account.domain.model.account;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Service;

/**
 * パスワード・リカバリコードのハッシュ化
 *
 * <p>ドメインが定義するポート。適応型のハッシュ（bcrypt）の実装はアダプターが持つ（NFR-S-04）。
 */
@Service
@SecondaryPort
public interface PasswordHasher {

    String hash(String raw);

    boolean matches(String raw, String hash);
}
