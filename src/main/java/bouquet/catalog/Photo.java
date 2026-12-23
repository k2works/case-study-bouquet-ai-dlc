package bouquet.catalog;

/** 機器に渡す写真。 */
public record Photo(String contentType, PhotoFile file) {}
