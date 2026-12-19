package bouquet.accounts;

import bouquet.shared.Secret;
import java.time.Instant;

/** 出した仮のパスワード。この 1 回だけ返し、どこにも残さない。 */
public record TemporaryPassword(String staffId, Secret password, Instant expiresAt) {}
