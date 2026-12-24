package com.bouquet.tool;

import java.util.List;

/**
 * 道具の操作 1 つです。名前は Gradle のタスクの名前と同じです。
 *
 * <p>引数と標準入力を確かめて、{@code parts} の入口を呼び、結果を返します。業務の決まりと取引は、{@code parts} の側が持ちます。
 */
interface ToolOperation {

  /** 操作の名前（Gradle のタスクの名前）。 */
  String name();

  /** 引数（-P の値）の名前を、渡される順に並べたもの。 */
  List<String> parameters();

  /** 操作を行います。想定外の故障は例外で返します。 */
  Outcome execute(ToolArguments arguments, ToolInput input);
}
