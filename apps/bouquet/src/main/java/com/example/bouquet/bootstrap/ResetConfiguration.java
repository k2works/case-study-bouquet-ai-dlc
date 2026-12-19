package com.example.bouquet.bootstrap;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/**
 * 作り直しのコマンドで使うものだけの組み立て。アプリの組み立てに混ざらないように、印を付けない。
 *
 * <p>形の違うデータも作り直せるように、表の形は確かめない。途中で止まったことは形の番号で分かるので、ひとまとまりの保存の仕組みも入れない（RD6）。
 */
@Import(StorageConfiguration.class)
@ComponentScan({
  "com.example.bouquet.productcatalog",
  "com.example.bouquet.inventory",
  "com.example.bouquet.ordering"
})
class ResetConfiguration {}
