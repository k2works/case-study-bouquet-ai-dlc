package com.example.bouquet.bootstrap;

/** 起動を続けられない理由。文は、起動した人の端末にそのまま示す。 */
public class StartupProblem extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** 示す文だけを持つ。 */
  public StartupProblem(String message) {
    super(message);
  }

  /** 示す文と、もとの原因を持つ。 */
  public StartupProblem(String message, Throwable cause) {
    super(message, cause);
  }
}
