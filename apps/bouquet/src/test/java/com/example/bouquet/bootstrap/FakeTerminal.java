package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.SecretText;
import java.util.ArrayList;
import java.util.List;

/** 決めた答えを順に返し、尋ねたことと示したことを覚える端末。 */
final class FakeTerminal implements Terminal {

  final List<String> questions = new ArrayList<>();
  final List<String> shown = new ArrayList<>();

  private final boolean interactive;
  private final List<String> answers;

  FakeTerminal(boolean interactive, String... answers) {
    this.interactive = interactive;
    this.answers = new ArrayList<>(List.of(answers));
  }

  @Override
  public boolean isInteractive() {
    return interactive;
  }

  @Override
  public String ask(String question) {
    questions.add(question);
    return answers.removeFirst();
  }

  @Override
  public SecretText askHidden(String question) {
    return SecretText.of(ask("（隠す）" + question));
  }

  @Override
  public void show(String line) {
    shown.add(line);
  }
}
