package com.bouquet.accounts.internal;

import java.util.Optional;
import org.springframework.data.repository.Repository;

/** スタッフの読み書きです。 */
interface StaffMemberRepository extends Repository<StaffMember, Long> {

  StaffMember save(StaffMember staffMember);

  Optional<StaffMember> findByEmail(String email);
}
