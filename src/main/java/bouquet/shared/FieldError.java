package bouquet.shared;

/**
 * 1 つの項目の誤り。
 *
 * @param field 項目の名前。構成の行は recipe[0].quantity の形にする
 * @param message 直し方
 */
public record FieldError(String field, String message) {}
