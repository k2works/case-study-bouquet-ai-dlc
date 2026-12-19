package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.shared.Result;
import bouquet.shared.Secret;

/** 操作する担当者の確かめ（K2 の identifyStaff）。U8 の休止の断りを、先に試せるように分けておく。 */
@FunctionalInterface
public interface StaffIdentifier {
  Result<StaffIdentity> identify(Secret sessionToken);
}
