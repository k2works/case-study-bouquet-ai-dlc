package bouquet.accounts;

import bouquet.shared.Actor;

/** 操作する担当者（K2 の identifyStaff）。 */
public record StaffIdentity(Actor actor, boolean mustChangePassword) {}
