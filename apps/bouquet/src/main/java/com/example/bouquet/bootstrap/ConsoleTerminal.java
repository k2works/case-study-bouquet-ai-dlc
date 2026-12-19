package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.SecretText;
import java.io.Console;

/** コマンドを動かした人の端末。 */
final class ConsoleTerminal implements Terminal {

  private final Console console = System.console();

  @Override
  public boolean isInteractive() {
    return console != null && console.isTerminal();
  }

  @Override
  public String ask(String question) {
    String answer = console.readLine("%s", question);
    return answer == null ? "" : answer;
  }

  @Override
  public SecretText askHidden(String question) {
    char[] answer = console.readPassword("%s", question);
    return SecretText.of(answer == null ? "" : new String(answer));
  }

  @Override
  public void show(String line) {
    System.out.println(line);
  }
}
