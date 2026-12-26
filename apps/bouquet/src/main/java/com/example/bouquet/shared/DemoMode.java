package com.example.bouquet.shared;

import java.security.SecureRandom;
import java.util.Optional;

/**
 * デモ起動のときだけ立てる印。ログイン画面に入れておく架空のスタッフと、外に開くかどうかを持つ。
 *
 * <p>環境変数や設定のファイルでは立てられない。デモ起動のコマンドだけが、この JVM の中で立てる（NFR6.1）。
 */
public final class DemoMode {

  /** デモの架空のスタッフのログイン名。 */
  public static final String LOGIN_NAME = "demo";

  /** デモの架空のスタッフの表示名。 */
  public static final String DISPLAY_NAME = "デモ担当（架空）";

  private static final String LETTERS = "abcdefghijkmnpqrstuvwxyz23456789";
  private static final int LENGTH = 16;
  private static final SecureRandom RANDOM = new SecureRandom();

  /** ログイン画面に入れておく値。 */
  public record Login(String name, String secret) {}

  private static volatile boolean started;
  private static volatile boolean open;
  private static volatile String loginSecret = "";

  private DemoMode() {}

  /** デモ起動にする。外に開くときは true。デモのスタッフのパスワードは、ソースに書かず、起動のたびに作る。 */
  public static void start(boolean opened) {
    StringBuilder made = new StringBuilder();
    for (int i = 0; i < LENGTH; i++) {
      made.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
    }
    loginSecret = made.toString();
    started = true;
    open = opened;
  }

  /** デモ起動をやめる。 */
  public static void end() {
    started = false;
    open = false;
    loginSecret = "";
  }

  /** デモ起動のとき、ログイン画面に入れておく値。 */
  public static Optional<Login> login() {
    return started ? Optional.of(new Login(LOGIN_NAME, loginSecret)) : Optional.empty();
  }

  /** どこからでも受け付けるか。 */
  public static boolean isOpen() {
    return started && open;
  }
}
