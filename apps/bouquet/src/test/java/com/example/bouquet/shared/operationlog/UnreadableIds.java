package com.example.bouquet.shared.operationlog;

import java.util.List;

/** 花束と花材の番号の決まった形（UUID の正規の形）に合わない値。確定、スタッフ、花材の記録の試験が使う（SD28、OD18）。 */
final class UnreadableIds {

  static final List<String> ALL =
      List.of(
          "",
          "0f1e2d3c-4b5a-4968-8776-655443322110\nop=fake kind=done",
          "a".repeat(200),
          "000-0000-0000",
          "見本 花子",
          "0F1E2D3C-4B5A-4968-8776-655443322110",
          "0f1e2d3c4b5a49688776655443322110",
          " 0f1e2d3c-4b5a-4968-8776-655443322110",
          "b-1");

  private UnreadableIds() {}
}
