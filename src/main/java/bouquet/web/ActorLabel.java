package bouquet.web;

/**
 * 要求の記録に出す、操作する人の名札。
 *
 * @param key 記録の項目名。社内は staffId、得意先は customerId
 * @param id 担当者の ID か、得意先の番号。個人を特定する値は入れない
 */
public record ActorLabel(String key, String id) {}
