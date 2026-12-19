package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.SecretText;

/** 管理用のコマンドが使う端末。 */
interface Terminal {

  /** 人の端末につながっていて、尋ねることと、打った文字を隠すことができるか。 */
  boolean isInteractive();

  /** 尋ねて、1 行の答えを受け取る。 */
  String ask(String question);

  /** 尋ねて、打った文字を見せずに答えを受け取る。 */
  SecretText askHidden(String question);

  /** 1 行示す。 */
  void show(String line);
}
