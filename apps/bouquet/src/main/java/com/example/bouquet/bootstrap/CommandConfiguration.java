package com.example.bouquet.bootstrap;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/** 管理用のコマンドで使うものだけの組み立て。画面と入り口は入れない。アプリの組み立てに混ざらないように、印を付けない。 */
@Import(CommonConfiguration.class)
@ComponentScan("com.example.bouquet.staffaccess")
class CommandConfiguration {}
