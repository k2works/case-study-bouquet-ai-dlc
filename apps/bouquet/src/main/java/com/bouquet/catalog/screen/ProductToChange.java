package com.bouquet.catalog.screen;

/**
 * 修正の画面に出す、今の内容です。スタッフ向けの画面だけが使います（NFR5.19）。
 *
 * @param revision 更新の回数。画面を開いた後にほかの人が保存したかどうかを、保存のときに確かめるために使う（BR16.1）
 */
public record ProductToChange<T>(T content, int revision) {}
