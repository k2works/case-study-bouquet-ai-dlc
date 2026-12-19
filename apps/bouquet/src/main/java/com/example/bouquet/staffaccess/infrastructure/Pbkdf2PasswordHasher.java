package com.example.bouquet.staffaccess.infrastructure;

import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.domain.PasswordHasher;
import java.util.Map;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm;
import org.springframework.stereotype.Component;

/** PBKDF2 でパスワードを変換する（SD2）。あとで回数を増やしても前の値と照らし合わせられるように、種類と回数の印を前に付ける。 */
@Component
public class Pbkdf2PasswordHasher implements PasswordHasher {

  private static final int ITERATIONS = 600_000;
  private static final int SALT_BYTES = 16;
  private static final String MARK = "pbkdf2-sha256-" + ITERATIONS;

  private final PasswordEncoder encoder =
      new DelegatingPasswordEncoder(
          MARK,
          Map.of(
              MARK,
              new Pbkdf2PasswordEncoder(
                  "", SALT_BYTES, ITERATIONS, SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256)));

  @Override
  public String hash(SecretText password) {
    return encoder.encode(password.reveal());
  }

  @Override
  public boolean matches(SecretText password, String passwordHash) {
    return encoder.matches(password.reveal(), passwordHash);
  }
}
