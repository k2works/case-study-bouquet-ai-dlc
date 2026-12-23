package bouquet.accounts;

/** 操作の記録を探すときに選ぶ担当者（S11）。管理者でない人も見るため、ほかの情報は含めない。 */
public record StaffChoice(String staffId, String name, boolean isActive) {}
