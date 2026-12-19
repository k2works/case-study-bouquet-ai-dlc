package com.bouquet.staffconsole;

import com.bouquet.shared.Role;
import java.util.Set;

/**
 * メニューの 1 行です（契約 C1、BR6.1）。後のユニットは、行を 1 つ Bean として足すだけで、メニューに画面を加えられます。
 *
 * @param title メニューに出す名前
 * @param screen 画面の番号
 * @param address 画面のアドレス
 * @param roles 使える役割。どれか 1 つを持っていれば使える
 * @param order 並びの順。ログインの直後に開く画面も、この順に探す（BR6.2）
 */
public record MenuItem(String title, String screen, String address, Set<Role> roles, int order) {

  public MenuItem {
    roles = Set.copyOf(roles);
  }

  boolean allows(Set<Role> owned) {
    return owned.stream().anyMatch(roles::contains);
  }
}
