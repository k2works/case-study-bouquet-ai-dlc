package bouquet.customerweb;

/** 得意先の画面と操作の経路（すべて /shop の下）。 */
final class CustomerPaths {
  static final String ROOT = "/shop";
  static final String LOGIN = "/shop/login";
  static final String REGISTER = "/shop/register";
  static final String LOGOUT = "/shop/logout";
  static final String PASSWORD = "/shop/password";
  static final String REMAINING = "/shop/session/remaining";
  static final String EXTEND = "/shop/session/extend";
  static final String PRODUCTS = "/shop/products";
  static final String PHOTOS = "/shop/photos";
  static final String ORDER = "/shop/order";
  static final String ORDERS = "/shop/orders";

  private CustomerPaths() {}
}
